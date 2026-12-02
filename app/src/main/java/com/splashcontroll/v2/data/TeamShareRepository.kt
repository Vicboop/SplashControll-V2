package com.splashcontroll.v2.data

import com.splashcontroll.v2.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object TeamShareRepository {
    private val origin get() = BuildConfig.TEAM_SHARE_BASE_URL.trimEnd('/')
    data class State(val enabled: Boolean = false, val url: String = "", val title: String = "", val updatedAt: Long = 0, val athleteId: String? = null, val groupId: String? = null)
    private val mutex = Mutex()

    fun requestSync(changedAthleteIds: Set<String>? = null) {
        val coach = AuthRepository.currentUser ?: return
        if (coach.accountType != AuthRepository.ACCOUNT_TYPE_COACH) return
        // Scheduling a portal update must never turn a saved time into a failure.
        runCatching { TeamShareSyncWorker.enqueue(coach.id, changedAthleteIds) }
            .onFailure { android.util.Log.w("TeamShareSync", "Não foi possível agendar a sincronização.") }
    }

    suspend fun state(): State = mutex.withLock { parse(request("GET")) }
    suspend fun configure(title: String, password: String, athleteId: String? = null, groupId: String? = null): State = mutex.withLock {
        require(password.length in 10..128) { "Usa uma palavra-passe entre 10 e 128 caracteres." }
        require((athleteId != null) != (groupId != null)) { "Escolhe um grupo ou um atleta para partilhar." }
        val uid = currentCoachId()
        val group = groupId?.let { id -> AuthRepository.getMyGroups(requireFresh = true).firstOrNull { it.id == id } }
        val payload = JSONObject().put("title", title.trim()).put("password", password)
            .put("athleteId", athleteId ?: JSONObject.NULL).put("groupId", groupId ?: JSONObject.NULL)
            .put("snapshot", snapshot(uid, athleteId, groupId, group, requireMatch = true))
        parse(request("POST", payload, uid))
    }
    suspend fun disable(): State = mutex.withLock { parse(request("DELETE")) }
    suspend fun sync(changedAthleteIds: Set<String>? = null, expectedCoachId: String? = null): State = mutex.withLock {
        val uid = currentCoachId()
        check(expectedCoachId == null || uid == expectedCoachId) { "A sessão mudou. Tenta novamente." }
        val current = parse(request("GET", expectedUid = uid))
        if (!current.enabled) return@withLock current
        val group = current.groupId?.let { id -> AuthRepository.getMyGroups(requireFresh = true).firstOrNull { it.id == id } }
        val relevant = if (current.groupId != null) shouldSyncGroupShare(current.enabled, group?.athleteIds.orEmpty().toSet(), changedAthleteIds)
            else shouldSyncTeamShare(current.enabled, current.athleteId, changedAthleteIds)
        if (!relevant) return@withLock current
        parse(request("PUT", JSONObject().put("snapshot", snapshot(uid, current.athleteId, current.groupId, group)), uid))
    }
    private fun currentCoachId(): String {
        val coach = AuthRepository.currentUser ?: error("Inicia sessão como treinador.")
        check(coach.accountType == AuthRepository.ACCOUNT_TYPE_COACH) { "Apenas o treinador pode gerir a partilha." }
        return coach.id
    }
    private suspend fun snapshot(uid: String, athleteId: String?, groupId: String?, group: AuthRepository.TrainingGroup?, requireMatch: Boolean = false): JSONObject {
        val athletes = AuthRepository.getMyAthletes(requireFresh = true)
        check(currentCoachId() == uid) { "A sessão mudou. Tenta novamente." }
        val array = JSONArray()
        if (requireMatch && athleteId != null) check(athletes.any { it.id == athleteId }) { "Escolhe um atleta válido da tua equipa." }
        if (requireMatch && groupId != null) check(group?.id == groupId) { "Escolhe um grupo válido." }
        val members = if (groupId != null) group?.athleteIds.orEmpty().toSet() else null
        sharedAthletes(athletes, athleteId, members).forEach { athlete ->
            val times = JSONArray()
            athlete.times.forEach { t -> times.put(JSONObject().put("kind", t.kind).put("style", t.style).put("distance", t.distance)
                .put("time", t.time).put("date", t.date).put("title", t.title).put("comment", t.comment)) }
            array.put(JSONObject().put("id", athlete.id).put("name", athlete.name).put("times", times))
        }
        return JSONObject().put("athletes", array).apply {
            if (group != null) put("group", JSONObject().put("id", group.id).put("name", group.name).put("athleteIds", JSONArray(group.athleteIds)))
        }
    }
    private fun parse(json: JSONObject) = State(json.optBoolean("enabled"), json.optString("url"), json.optString("title"), json.optLong("updatedAt"), if (json.isNull("athleteId")) null else json.optString("athleteId").takeIf { it.isNotBlank() }, if (json.isNull("groupId")) null else json.optString("groupId").takeIf { it.isNotBlank() })
    private suspend fun request(method: String, body: JSONObject? = null, expectedUid: String = currentCoachId()): JSONObject {
        val user = FirebaseAuth.getInstance().currentUser ?: error("Inicia sessão na app.")
        check(user.uid == expectedUid) { "A sessão mudou. Tenta novamente." }
        val token = user.getIdToken(false).await().token ?: error("Sessão inválida.")
        return withContext(Dispatchers.IO) {
            check(FirebaseAuth.getInstance().currentUser?.uid == expectedUid) { "A sessão mudou. Tenta novamente." }
            val connection = URL("$origin/api/manage").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val success = status in 200..299
                val stream = if (success) connection.inputStream else connection.errorStream
                val content = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                teamShareResponseProblem(status, connection.contentType, content, connection.getHeaderField("Location"))?.let { error(it) }
                val result = runCatching { JSONObject(content) }.getOrElse { error("O serviço de partilha devolveu uma resposta inválida (HTTP $status).") }
                check(success) { result.optString("error", "Não foi possível atualizar a partilha (HTTP $status).") }
                result
            } finally { connection.disconnect() }
        }
    }
}

