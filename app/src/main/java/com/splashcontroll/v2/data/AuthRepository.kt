package com.splashcontroll.v2.data

import com.splashcontroll.v2.FirebaseInitializer
import com.splashcontroll.v2.BuildConfig
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

object AuthRepository {

    data class User(
        val id: String,
        val email: String,
        val name: String,
        val accountType: String = ACCOUNT_TYPE_COACH,
        val coachId: String? = null,
        val isEmailVerified: Boolean = false,
        val isMfaEnabled: Boolean = false,
        val mfaSecret: String? = null,
        val photoBase64: String = ""
    )

    sealed class LoginResult {
        data class Success(val user: User) : LoginResult()
        data class NeedsEmailVerification(val email: String) : LoginResult()
        data class NeedsMfa(val email: String) : LoginResult()
        data class Error(val message: String) : LoginResult()
    }

    sealed class AuthResult {
        object Success : AuthResult()
        data class Error(val message: String) : AuthResult()
    }

    data class RegisterResult(
        val email: String = "",
        val error: String? = null
    ) {
        val isSuccess get() = error == null

        companion object {
            fun success(email: String) = RegisterResult(email)
            fun error(msg: String) = RegisterResult(error = msg)
        }
    }

    data class PasswordResetResult(
        val email: String = "",
        val error: String? = null
    ) {
        val isSuccess get() = error == null

        companion object {
            fun success(email: String) = PasswordResetResult(email)
            fun error(msg: String) = PasswordResetResult(error = msg)
        }
    }

    data class CreateAthleteResult(
        val email: String = "",
        val temporaryPassword: String = "",
        val error: String? = null
    ) {
        val isSuccess get() = error == null

        companion object {
            fun success(email: String, password: String) = CreateAthleteResult(email, password)
            fun error(msg: String) = CreateAthleteResult(error = msg)
        }
    }

    data class PerformanceEntry(
        val distance: String = "",
        val time: String = "",
        val lactate: String = "",
        val bpmAvg: String = "",
        val bpmMax: String = "",
        val date: String = "",
        val title: String = "",
        val comment: String = ""
    )

    data class TrainingHistoryEntry(
        val date: String = "",
        val style: String = "",
        val distance: String = "",
        val time: String = "",
        val title: String = "",
        val comment: String = "",
        val laps: List<String> = emptyList()
    )

    data class TimerTrainingSession(
        val id: String = "",
        val date: String = "",
        val targetLabel: String = "",
        val targetType: String = "",
        val athleteIds: List<String> = emptyList(),
        val style: String = "",
        val distance: String = "",
        val time: String = "",
        val restTime: String = "",
        val laps: List<String> = emptyList(),
        val title: String = "",
        val comment: String = "",
        // Group that owns this result, so group times live on the group instead of only on each athlete.
        val groupId: String = ""
    )

    data class TrainingSubGroup(
        val id: String = "",
        val name: String = "",
        val skillLevel: String = "",
        val athleteIds: List<String> = emptyList()
    )

    data class ScheduleSlot(
        val day: String = "",
        val time: String = ""
    )

    data class TrainingGroup(
        val id: String = "",
        val name: String = "",
        val coachId: String = "",
        val athleteIds: List<String> = emptyList(),
        val schedule: List<ScheduleSlot> = emptyList(),
        val subGroups: List<TrainingSubGroup> = emptyList()
    )

    data class AthleteProfile(
        val id: String,
        val name: String,
        val email: String,
        val birthDate: String = "",
        val height: String = "",
        val weight: String = "",
        val bpm: String = "",
        val gender: String = "",
        val mainStyle: String = "",
        val goals: List<Map<String, String>> = emptyList(),
        val lastTrainingTime: String = "",
        val lastTrainingDate: String = "",
        val raceFreestyle: List<PerformanceEntry> = emptyList(),
        val trainingFreestyle: List<PerformanceEntry> = emptyList(),
        val raceBackstroke: List<PerformanceEntry> = emptyList(),
        val trainingBackstroke: List<PerformanceEntry> = emptyList(),
        val raceBreaststroke: List<PerformanceEntry> = emptyList(),
        val trainingBreaststroke: List<PerformanceEntry> = emptyList(),
        val raceButterfly: List<PerformanceEntry> = emptyList(),
        val trainingButterfly: List<PerformanceEntry> = emptyList(),
        val raceMedley: List<PerformanceEntry> = emptyList(),
        val trainingMedley: List<PerformanceEntry> = emptyList(),
        val recordDate: String = "",
        val competitionDate: String = "",
        val competitionResult: String = "",
        val coachId: String = "",
        val photoBase64: String = "",
        val trainingHistory: List<TrainingHistoryEntry> = emptyList(),
        val raceOpenWater: List<PerformanceEntry> = emptyList()
    ) {
        val bestTimeLabel: String
            get() = listOf(
                "Freestyle" to raceFreestyle,
                "Backstroke" to raceBackstroke,
                "Breaststroke" to raceBreaststroke,
                "Butterfly" to raceButterfly,
                "Medley" to raceMedley
            ).firstOrNull { it.second.isNotEmpty() }?.let { (style, entries) ->
                val e = entries.first()
                "${e.time} ($style · ${e.distance})"
            } ?: "No time yet"
    }

    private val auth: FirebaseAuth?
        get() = if (FirebaseInitializer.isConfigured) FirebaseAuth.getInstance() else null

    private val db: FirebaseFirestore?
        get() = if (FirebaseInitializer.isConfigured) FirebaseFirestore.getInstance() else null

    private var cachedUser: User? = auth?.currentUser?.let {
        User(
            id = it.uid,
            email = it.email.orEmpty(),
            name = it.displayName ?: it.email.orEmpty().substringBefore("@"),
            accountType = ACCOUNT_TYPE_COACH,
            isEmailVerified = it.isEmailVerified
        )
    }
    private var pendingMfaUser: User? = null
    private var lastFirebaseError: String? = null

    val currentUser: User?
        get() = cachedUser

    suspend fun register(name: String, email: String, password: String): RegisterResult = runFirebase {
        val cleanEmail = email.lowercase().trim()
        val authResult = requireAuth().createUserWithEmailAndPassword(cleanEmail, password).await()
        val firebaseUser = authResult.user ?: return@runFirebase RegisterResult.error("Account created, but no active user was returned.")

        firebaseUser.updateProfile(
            UserProfileChangeRequest.Builder()
                .setDisplayName(name.trim())
                .build()
        ).await()
        firebaseUser.sendEmailVerification().await()

        requireDb().collection("users").document(firebaseUser.uid).set(
            mapOf(
                "email" to cleanEmail,
                "name" to name.trim(),
                "accountType" to ACCOUNT_TYPE_COACH,
                "coachId" to null,
                "isMfaEnabled" to false,
                "mfaSecret" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        cachedUser = null
        RegisterResult.success(cleanEmail)
    } ?: RegisterResult.error(firebaseErrorMessage())

    suspend fun verifyEmail(email: String): AuthResult = runFirebase {
        val firebaseUser = requireAuth().currentUser
            ?: return@runFirebase AuthResult.Error("Sign in to confirm your email verification.")

        firebaseUser.reload().await()
        val refreshed = requireAuth().currentUser
        if (refreshed?.isEmailVerified == true) {
            cachedUser = profileFor(refreshed.uid)
            requireAuth().signOut()
            cachedUser = null
            AuthResult.Success
        } else {
            AuthResult.Error("We have not received the verification yet. Open the link sent to $email and try again.")
        }
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun resendEmailVerification(): AuthResult = runFirebase {
        val firebaseUser = requireAuth().currentUser
            ?: return@runFirebase AuthResult.Error("Sign in to resend the verification email.")
        firebaseUser.sendEmailVerification().await()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun login(email: String, password: String): LoginResult = runFirebase {
        val cleanEmail = email.lowercase().trim()
        val authResult = requireAuth().signInWithEmailAndPassword(cleanEmail, password).await()
        val firebaseUser = authResult.user ?: return@runFirebase LoginResult.Error("Incorrect email or password.")
        firebaseUser.reload().await()

        val profile = profileFor(firebaseUser.uid)
        if (profile.accountType == ACCOUNT_TYPE_COACH && !requireAuth().currentUser!!.isEmailVerified) {
            requireAuth().currentUser!!.sendEmailVerification().await()
            return@runFirebase LoginResult.NeedsEmailVerification(cleanEmail)
        }
        if (profile.isMfaEnabled) {
            pendingMfaUser = profile
            cachedUser = null
            LoginResult.NeedsMfa(cleanEmail)
        } else {
            cachedUser = profile
            LoginResult.Success(profile)
        }
    } ?: LoginResult.Error(firebaseErrorMessage())

    suspend fun verifyMfaLogin(code: String): AuthResult = runFirebase {
        val user = pendingMfaUser ?: return@runFirebase AuthResult.Error("Session expired.")
        val secret = user.mfaSecret ?: return@runFirebase AuthResult.Error("2FA is not configured.")
        if (!Totp.verify(secret, code)) return@runFirebase AuthResult.Error("Invalid code.")
        cachedUser = user
        pendingMfaUser = null
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun requestPasswordReset(email: String): PasswordResetResult = runFirebase {
        val cleanEmail = email.lowercase().trim()
        requireAuth().sendPasswordResetEmail(cleanEmail).await()
        PasswordResetResult.success(cleanEmail)
    } ?: PasswordResetResult.error(firebaseErrorMessage())

    suspend fun changePassword(current: String, newPass: String): AuthResult = runFirebase {
        val firebaseUser = requireAuth().currentUser ?: return@runFirebase AuthResult.Error("Not authenticated.")
        val email = firebaseUser.email ?: return@runFirebase AuthResult.Error("User has no email.")
        firebaseUser.reauthenticate(EmailAuthProvider.getCredential(email, current)).await()
        firebaseUser.updatePassword(newPass).await()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun createAthlete(
        name: String,
        email: String,
        temporaryPassword: String,
        birthDate: String = "",
        height: String = "",
        weight: String = "",
        bpm: String = "",
        gender: String = "",
        goals: List<Map<String, String>> = emptyList(),
        raceFreestyle: List<PerformanceEntry> = emptyList(),
        trainingFreestyle: List<PerformanceEntry> = emptyList(),
        raceBackstroke: List<PerformanceEntry> = emptyList(),
        trainingBackstroke: List<PerformanceEntry> = emptyList(),
        raceBreaststroke: List<PerformanceEntry> = emptyList(),
        trainingBreaststroke: List<PerformanceEntry> = emptyList(),
        raceButterfly: List<PerformanceEntry> = emptyList(),
        trainingButterfly: List<PerformanceEntry> = emptyList(),
        raceMedley: List<PerformanceEntry> = emptyList(),
        trainingMedley: List<PerformanceEntry> = emptyList(),
        photoBase64: String = ""
    ): CreateAthleteResult = runFirebase {
        val coach = currentUser ?: return@runFirebase CreateAthleteResult.error("Only a signed-in coach can create athlete accounts.")
        if (coach.accountType != ACCOUNT_TYPE_COACH) {
            return@runFirebase CreateAthleteResult.error("Only coach accounts can create athlete accounts.")
        }
        if (gender.trim().isBlank()) return@runFirebase CreateAthleteResult.error("Gender is required.")

        val cleanEmail = email.lowercase().trim()
        val athleteDocRef = if (cleanEmail.isNotBlank()) {
            val uid = createFirebaseAuthUserWithRest(cleanEmail, temporaryPassword)
            requireDb().collection("users").document(uid)
        } else {
            requireDb().collection("users").document()
        }
        athleteDocRef.set(
            mapOf(
                "email" to cleanEmail,
                "name" to name.trim(),
                "accountType" to ACCOUNT_TYPE_ATHLETE,
                "coachId" to coach.id,
                "birthDate" to birthDate.trim(),
                "height" to height.trim(),
                "weight" to weight.trim(),
                "bpm" to bpm.trim(),
                "gender" to gender.trim(),
                "goals" to goals,
                "raceFreestyle" to raceFreestyle.map { performanceEntryToMap(it) },
                "trainingFreestyle" to trainingFreestyle.map { performanceEntryToMap(it) },
                "raceBackstroke" to raceBackstroke.map { performanceEntryToMap(it) },
                "trainingBackstroke" to trainingBackstroke.map { performanceEntryToMap(it) },
                "raceBreaststroke" to raceBreaststroke.map { performanceEntryToMap(it) },
                "trainingBreaststroke" to trainingBreaststroke.map { performanceEntryToMap(it) },
                "raceButterfly" to raceButterfly.map { performanceEntryToMap(it) },
                "trainingButterfly" to trainingButterfly.map { performanceEntryToMap(it) },
                "raceMedley" to raceMedley.map { performanceEntryToMap(it) },
                "trainingMedley" to trainingMedley.map { performanceEntryToMap(it) },
                "photoBase64" to photoBase64.trim(),
                "isMfaEnabled" to false,
                "mfaSecret" to null,
                "createdBy" to coach.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        TeamShareRepository.requestSync()
        CreateAthleteResult.success(cleanEmail, if (cleanEmail.isNotBlank()) temporaryPassword else "")
    } ?: CreateAthleteResult.error(firebaseErrorMessage())

    suspend fun getMyAthletes(requireFresh: Boolean = false): List<AthleteProfile> = runFirebase {
        val coach = currentUser ?: return@runFirebase emptyList()
        val snapshot = requireDb()
            .collection("users")
            .whereEqualTo("accountType", ACCOUNT_TYPE_ATHLETE)
            .whereEqualTo("coachId", coach.id)
            .get(if (requireFresh) com.google.firebase.firestore.Source.SERVER else com.google.firebase.firestore.Source.DEFAULT)
            .await()

        snapshot.documents.filter { it.getString("mergedIntoAthleteId").isNullOrBlank() && it.getBoolean("athleteArchived") != true }.map { doc ->
            AthleteProfile(
                id = doc.id,
                name = doc.getString("name").orEmpty(),
                email = doc.getString("email").orEmpty(),
                birthDate = doc.getString("birthDate").orEmpty(),
                height = doc.getString("height").orEmpty(),
                weight = doc.getString("weight").orEmpty(),
                bpm = doc.getString("bpm").orEmpty(),
                gender = doc.getString("gender").orEmpty(),
                mainStyle = doc.getString("mainStyle").orEmpty(),
                goals = (doc.get("goals") as? List<*>)
                    ?.filterIsInstance<Map<*, *>>()
                    ?.map { m -> m.entries.associate { (k, v) -> k.toString() to v.toString() } }
                    ?: emptyList(),
                lastTrainingTime = doc.getString("lastTrainingTime").orEmpty(),
                lastTrainingDate = doc.getString("lastTrainingDate").orEmpty(),
                raceFreestyle = parsePerformanceList(doc.get("raceFreestyle")),
                trainingFreestyle = parsePerformanceList(doc.get("trainingFreestyle")),
                raceBackstroke = parsePerformanceList(doc.get("raceBackstroke")),
                trainingBackstroke = parsePerformanceList(doc.get("trainingBackstroke")),
                raceBreaststroke = parsePerformanceList(doc.get("raceBreaststroke")),
                trainingBreaststroke = parsePerformanceList(doc.get("trainingBreaststroke")),
                raceButterfly = parsePerformanceList(doc.get("raceButterfly")),
                trainingButterfly = parsePerformanceList(doc.get("trainingButterfly")),
                raceMedley = parsePerformanceList(doc.get("raceMedley")),
                raceOpenWater = parsePerformanceList(doc.get("raceOpenWater")),
                trainingMedley = parsePerformanceList(doc.get("trainingMedley")),
                recordDate = doc.getString("recordDate").orEmpty(),
                competitionDate = doc.getString("competitionDate").orEmpty(),
                competitionResult = doc.getString("competitionResult").orEmpty(),
                coachId = doc.getString("coachId").orEmpty(),
                photoBase64 = doc.getString("photoBase64").orEmpty(),
                trainingHistory = parseTrainingHistory(doc.get("trainingHistory"))
            )
        }.sortedBy { it.name.lowercase() }
    } ?: if (requireFresh) error(firebaseErrorMessage()) else emptyList()

    suspend fun mergeAthleteTimes(sourceId: String, targetId: String): AuthResult = runFirebase {
        val coach = currentUser
        if (coach?.accountType != ACCOUNT_TYPE_COACH || sourceId.isBlank() || targetId.isBlank() || sourceId == targetId) {
            return@runFirebase AuthResult.Error("Seleciona dois atletas diferentes da tua equipa.")
        }

        val database = requireDb()
        val sourceRef = database.collection("users").document(sourceId)
        val targetRef = database.collection("users").document(targetId)
        val styles = listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley", "Open Water")
        val fields = styles.flatMap { style -> listOfNotNull(trainingFieldForStyle(style), raceFieldForStyle(style)) }
        val groupRefs = athleteGroupReferences(coach.id, sourceId)
        val result = database.runTransaction { transaction ->
            val source = transaction.get(sourceRef)
            val target = transaction.get(targetRef)
            if (listOf(source, target).any {
                    it.getString("coachId") != coach.id || it.getString("accountType") != ACCOUNT_TYPE_ATHLETE || it.getBoolean("athleteArchived") == true
                }) {
                return@runTransaction AuthResult.Error("Os dois atletas têm de pertencer à tua equipa.")
            }

            if (target.getBoolean("athleteArchived") == true || !target.getString("mergedIntoAthleteId").isNullOrBlank()) {
                return@runTransaction AuthResult.Error("O perfil de destino já foi unido a outro atleta.")
            }
            val mergedInto = source.getString("mergedIntoAthleteId")
            if (mergedInto == targetId) return@runTransaction AuthResult.Success
            if (!mergedInto.isNullOrBlank()) {
                return@runTransaction AuthResult.Error("O perfil duplicado já foi unido a outro atleta.")
            }

            val groups = groupRefs.map { transaction.get(it) }.filter { it.getString("coachId") == coach.id }
            val updates = mutableMapOf<String, Any>()
            for (field in fields) {
                val existing = parsePerformanceList(target.get(field))
                val added = parsePerformanceList(source.get(field)).distinct().filterNot { it in existing }
                if (added.isNotEmpty()) updates[field] = (existing + added).map(::performanceEntryToMap)
            }
            val history = parseTrainingHistory(target.get("trainingHistory"))
            val addedHistory = parseTrainingHistory(source.get("trainingHistory")).distinct().filterNot { it in history }
            if (addedHistory.isNotEmpty()) {
                updates["trainingHistory"] = (history + addedHistory).map(::trainingHistoryEntryToMap)
            }

            val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).apply { isLenient = false }
            val sourceDate = source.getString("lastTrainingDate").orEmpty()
            val sourceTime = source.getString("lastTrainingTime").orEmpty()
            val sourceDay = runCatching { dateFormat.parse(sourceDate) }.getOrNull()
            val targetDay = runCatching { dateFormat.parse(target.getString("lastTrainingDate").orEmpty()) }.getOrNull()
            if (sourceTime.isNotBlank() && sourceDay != null && (targetDay == null || sourceDay.after(targetDay))) {
                updates["lastTrainingDate"] = sourceDate
                updates["lastTrainingTime"] = sourceTime
            }

            if (updates.isNotEmpty()) {
                updates["updatedAt"] = FieldValue.serverTimestamp()
                transaction.update(targetRef, updates)
            }
            updateAthleteGroups(transaction, groups, sourceId, targetId)
            transaction.update(
                sourceRef,
                mapOf("mergedIntoAthleteId" to targetId, "updatedAt" to FieldValue.serverTimestamp())
            )
            AuthResult.Success
        }.await()
        if (result == AuthResult.Success) TeamShareRepository.requestSync()
        result
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun archiveAthlete(athleteId: String): AuthResult = runFirebase {
        val coach = currentUser
        if (coach?.accountType != ACCOUNT_TYPE_COACH || athleteId.isBlank()) {
            return@runFirebase AuthResult.Error("Seleciona um atleta da tua equipa.")
        }
        val database = requireDb()
        val ref = database.collection("users").document(athleteId)
        val groupRefs = athleteGroupReferences(coach.id, athleteId)
        val result = database.runTransaction { transaction ->
            val athlete = transaction.get(ref)
            if (athlete.getString("coachId") != coach.id || athlete.getString("accountType") != ACCOUNT_TYPE_ATHLETE) {
                return@runTransaction AuthResult.Error("O atleta não pertence à tua equipa.")
            }
            val groups = groupRefs.map { transaction.get(it) }.filter { it.getString("coachId") == coach.id }
            updateAthleteGroups(transaction, groups, athleteId)
            transaction.update(ref, mapOf("athleteArchived" to true, "updatedAt" to FieldValue.serverTimestamp()))
            AuthResult.Success
        }.await()
        if (result == AuthResult.Success) TeamShareRepository.requestSync()
        result
    } ?: AuthResult.Error(firebaseErrorMessage())

    private suspend fun athleteGroupReferences(coachId: String, athleteId: String): List<DocumentReference> =
        requireDb().collection("groups")
            .whereEqualTo("coachId", coachId)
            .get(com.google.firebase.firestore.Source.SERVER)
            .await().documents.filter { group ->
                athleteId in (group.get("athleteIds") as? List<*>).orEmpty() ||
                    (group.get("subGroups") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().any {
                        athleteId in (it["athleteIds"] as? List<*>).orEmpty()
                    }
            }.map { it.reference }

    private fun updateAthleteGroups(
        transaction: Transaction,
        groups: List<DocumentSnapshot>,
        athleteId: String,
        replacementId: String? = null
    ) {
        fun updateIds(ids: List<*>): List<*> =
            ids.mapNotNull { if (it == athleteId) replacementId else it }.distinct()

        for (group in groups) {
            val groupUpdates = mutableMapOf<String, Any>()
            val ids = (group.get("athleteIds") as? List<*>).orEmpty()
            if (athleteId in ids) groupUpdates["athleteIds"] = updateIds(ids)
            val subGroups = (group.get("subGroups") as? List<*>).orEmpty()
            val updatedSubGroups = subGroups.map { subGroup ->
                val data = subGroup as? Map<*, *> ?: return@map subGroup
                val members = (data["athleteIds"] as? List<*>).orEmpty()
                if (athleteId in members) data + ("athleteIds" to updateIds(members)) else data
            }
            if (updatedSubGroups != subGroups) groupUpdates["subGroups"] = updatedSubGroups
            if (groupUpdates.isNotEmpty()) transaction.update(group.reference, groupUpdates)
        }
    }

    suspend fun saveTrainingTime(
        athleteIds: List<String>,
        style: String,
        distance: String,
        time: String,
        date: String? = null,
        title: String = "",
        comment: String = "",
        laps: List<String> = emptyList(),
        onRecordsSaved: ((Set<String>) -> Unit)? = null
    ): AuthResult = runFirebase {
        val cleanStyle = style.trim()
        val cleanDistance = distance.trim()
        val cleanTime = time.trim()
        val field = trainingFieldForStyle(cleanStyle)
            ?: return@runFirebase AuthResult.Error("Choose a valid swim style.")
        if (athleteIds.isEmpty()) return@runFirebase AuthResult.Error("Choose an athlete or group.")
        if (cleanDistance.isBlank()) return@runFirebase AuthResult.Error("Set the distance.")
        if (parseSwimTimeMillis(cleanTime) == null) return@runFirebase AuthResult.Error("Invalid training time.")

        val trainingDate = date?.trim()?.takeIf { it.isNotBlank() }
            ?: SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val uniqueIds = athleteIds.distinct()
        val newHistoryEntry = TrainingHistoryEntry(
            date = trainingDate,
            style = cleanStyle,
            distance = cleanDistance,
            time = cleanTime,
            title = title.trim(),
            comment = comment.trim(),
            laps = laps
        )
        val perfCandidate = PerformanceEntry(
            distance = cleanDistance,
            time = cleanTime,
            date = trainingDate,
            title = title.trim(),
            comment = comment.trim()
        )
        val database = requireDb()
        val athleteRefs = uniqueIds.map { database.collection("users").document(it) }
        val raceField = raceFieldForStyle(cleanStyle)
        val meters = cleanDistance.lowercase().removeSuffix("m").trim().toIntOrNull()
        val savedMillis = parseSwimTimeMillis(cleanTime) ?: 0L
        val records = database.runTransaction { transaction ->
            val athletes = athleteRefs.map { transaction.get(it) }
            if (athletes.any {
                    !it.exists() || it.getBoolean("athleteArchived") == true ||
                        !it.getString("mergedIntoAthleteId").isNullOrBlank()
                }) return@runTransaction null

            val newRecords = mutableSetOf<String>()
            for (athlete in athletes) {
                val currentEntries = parsePerformanceList(athlete.get(field))
                if (onRecordsSaved != null && meters != null && savedMillis > 0) {
                    val races = parsePerformanceList(raceField?.let { athlete.get(it) })
                    val previousBest = bestSwimMillis(currentEntries + races, meters)
                    if (previousBest != null && savedMillis < previousBest) newRecords.add(athlete.id)
                }

                val currentHistory = parseTrainingHistory(athlete.get("trainingHistory"))
                transaction.update(
                    athlete.reference,
                    mapOf(
                        field to mergeBestTrainingEntry(currentEntries, perfCandidate).map(::performanceEntryToMap),
                        "trainingHistory" to (currentHistory + newHistoryEntry).map(::trainingHistoryEntryToMap),
                        "lastTrainingTime" to cleanTime,
                        "lastTrainingDate" to trainingDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            newRecords
        }.await() ?: return@runFirebase AuthResult.Error("Um dos atletas já não está disponível. Revê a seleção.")
        onRecordsSaved?.invoke(records)
        TeamShareRepository.requestSync(uniqueIds.toSet())
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun createTrainingGroup(group: TrainingGroup): AuthResult = runFirebase {
        val coach = currentUser ?: return@runFirebase AuthResult.Error("Only a signed-in coach can create training groups.")
        requireDb().collection("groups").add(
            mapOf(
                "name" to group.name,
                "coachId" to coach.id,
                "athleteIds" to group.athleteIds,
                "schedule" to group.schedule.map { slot ->
                    mapOf("day" to slot.day, "time" to slot.time)
                },
                "subGroups" to group.subGroups.map { sg ->
                    mapOf("id" to sg.id, "name" to sg.name, "skillLevel" to sg.skillLevel, "athleteIds" to sg.athleteIds)
                },
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun getMyGroups(requireFresh: Boolean = false): List<TrainingGroup> = runFirebase {
        val coach = currentUser ?: return@runFirebase emptyList()
        val snapshot = requireDb()
            .collection("groups")
            .whereEqualTo("coachId", coach.id)
            .get(if (requireFresh) com.google.firebase.firestore.Source.SERVER else com.google.firebase.firestore.Source.DEFAULT)
            .await()

        snapshot.documents.map { doc ->
            val scheduleRaw = (doc.get("schedule") as? List<*>)
                ?.filterIsInstance<Map<*, *>>()
                ?: emptyList()
            val subGroupsRaw = (doc.get("subGroups") as? List<*>)
                ?.filterIsInstance<Map<*, *>>()
                ?: emptyList()

            TrainingGroup(
                id = doc.id,
                name = doc.getString("name").orEmpty(),
                coachId = doc.getString("coachId").orEmpty(),
                athleteIds = (doc.get("athleteIds") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                schedule = scheduleRaw.map { slot ->
                    ScheduleSlot(
                        day = slot["day"]?.toString().orEmpty(),
                        time = slot["time"]?.toString().orEmpty()
                    )
                },
                subGroups = subGroupsRaw.map { sg ->
                    TrainingSubGroup(
                        id = sg["id"]?.toString().orEmpty(),
                        name = sg["name"]?.toString().orEmpty(),
                        skillLevel = sg["skillLevel"]?.toString().orEmpty(),
                        athleteIds = (sg["athleteIds"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                    )
                }
            )
        }.sortedBy { it.name.lowercase() }
    } ?: if (requireFresh) error(firebaseErrorMessage()) else emptyList()

    suspend fun deleteTrainingGroup(groupId: String): AuthResult = runFirebase {
        requireDb().collection("groups").document(groupId).delete().await()
        TeamShareRepository.requestSync()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun updateGroupAthletes(groupId: String, athleteIds: List<String>): AuthResult = runFirebase {
        requireDb().collection("groups").document(groupId)
            .update("athleteIds", athleteIds)
            .await()
        TeamShareRepository.requestSync()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun updateTrainingGroup(
        groupId: String,
        name: String,
        schedule: List<ScheduleSlot>,
        athleteIds: List<String>,
        subGroups: List<TrainingSubGroup>
    ): AuthResult = runFirebase {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@runFirebase AuthResult.Error("Indica o nome do grupo.")
        requireDb().collection("groups").document(groupId)
            .update(
                mapOf(
                    "name" to cleanName,
                    "schedule" to schedule.map { mapOf("day" to it.day, "time" to it.time) },
                    "athleteIds" to athleteIds.distinct(),
                    "subGroups" to subGroups.map { sg ->
                        mapOf(
                            "id" to sg.id,
                            "name" to sg.name,
                            "skillLevel" to sg.skillLevel,
                            "athleteIds" to sg.athleteIds.distinct()
                        )
                    }
                )
            )
            .await()
        TeamShareRepository.requestSync()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun updateAthleteInfo(
        athleteId: String,
        name: String,
        birthDate: String,
        height: String,
        weight: String,
        bpm: String,
        gender: String,
        mainStyle: String,
        photoBase64: String? = null
    ): AuthResult = runFirebase {
        if (gender.trim().isBlank()) return@runFirebase AuthResult.Error("Gender is required.")
        requireDb().collection("users").document(athleteId)
            .update(
                mapOf(
                    "name" to name.trim(),
                    "birthDate" to birthDate.trim(),
                    "height" to height.trim(),
                    "weight" to weight.trim(),
                    "bpm" to bpm.trim(),
                    "gender" to gender.trim(),
                    "mainStyle" to mainStyle.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ) + (photoBase64?.let { mapOf("photoBase64" to it.trim()) } ?: emptyMap())
            )
            .await()
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun saveRaceTime(
        athleteId: String,
        style: String,
        distance: String,
        time: String,
        title: String = "",
        comment: String = ""
    ): AuthResult = runFirebase {
        val field = raceFieldForStyle(style.trim()) ?: return@runFirebase AuthResult.Error("Choose a valid race style.")
        val cleanDistance = distance.trim()
        val cleanTime = time.trim()
        if (cleanDistance.isBlank()) return@runFirebase AuthResult.Error("Set the distance.")
        if (cleanTime.isBlank()) return@runFirebase AuthResult.Error("Set the time.")

        val ref = requireDb().collection("users").document(athleteId)
        val entry = PerformanceEntry(
            distance = cleanDistance,
            time = cleanTime,
            date = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date()),
            title = title.trim(),
            comment = comment.trim()
        )
        ref.update(field, FieldValue.arrayUnion(performanceEntryToMap(entry))).await()
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun deleteTrainingEntry(athleteId: String, style: String, distance: String): AuthResult = runFirebase {
        val field = trainingFieldForStyle(style.trim()) ?: return@runFirebase AuthResult.Error("Invalid style.")
        val ref = requireDb().collection("users").document(athleteId)
        val doc = ref.get().await()
        val updated = parsePerformanceList(doc.get(field)).filter { !it.distance.equals(distance.trim(), ignoreCase = true) }
        ref.update(field, updated.map { performanceEntryToMap(it) }).await()
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun editTrainingEntry(athleteId: String, style: String, distance: String, newTime: String, title: String? = null, comment: String? = null, race: Boolean = false, originalEntry: PerformanceEntry? = null): AuthResult = runFirebase {
        val field = (if (race) raceFieldForStyle(style.trim()) else trainingFieldForStyle(style.trim())) ?: return@runFirebase AuthResult.Error("Invalid style.")
        if (parseSwimTimeMillis(newTime) == null) return@runFirebase AuthResult.Error("Invalid time format.")
        val ref = requireDb().collection("users").document(athleteId)
        val updated = requireDb().runTransaction { transaction ->
            val current = parsePerformanceList(transaction.get(ref).get(field))
            val index = if (originalEntry != null) current.indexOf(originalEntry) else -1
            if (race && index < 0) return@runTransaction false
            val edited = current.mapIndexed { position, entry ->
                val matches = if (race) position == index else entry.distance.equals(distance.trim(), ignoreCase = true)
                if (matches) entry.copy(
                    time = newTime.trim(),
                    title = title?.trim() ?: entry.title,
                    comment = comment?.trim() ?: entry.comment
                ) else entry
            }
            transaction.update(ref, field, edited.map(::performanceEntryToMap))
            true
        }.await()
        if (!updated) return@runFirebase AuthResult.Error("O resultado já foi alterado. Volta a abrir a lista de provas.")
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun deleteHistoryEntry(athleteId: String, entry: TrainingHistoryEntry): AuthResult = runFirebase {
        val ref = requireDb().collection("users").document(athleteId)
        val doc = ref.get().await()
        val updated = parseTrainingHistory(doc.get("trainingHistory")).filter {
            it != entry
        }
        ref.update("trainingHistory", updated.map { trainingHistoryEntryToMap(it) }).await()
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun editHistoryEntry(athleteId: String, oldEntry: TrainingHistoryEntry, newTime: String, title: String? = null, comment: String? = null): AuthResult = runFirebase {
        if (parseSwimTimeMillis(newTime) == null) return@runFirebase AuthResult.Error("Invalid time format.")
        val ref = requireDb().collection("users").document(athleteId)
        val doc = ref.get().await()
        val updated = parseTrainingHistory(doc.get("trainingHistory")).map {
            if (it == oldEntry)
                it.copy(time = newTime.trim(), title = title?.trim() ?: it.title, comment = comment?.trim() ?: it.comment) else it
        }
        ref.update("trainingHistory", updated.map { trainingHistoryEntryToMap(it) }).await()
        TeamShareRepository.requestSync(setOf(athleteId))
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun addAthleteGoal(
        athleteId: String,
        style: String,
        distance: String,
        time: String
    ): AuthResult = runFirebase {
        val cleanGoal = mapOf(
            "style" to style.trim(),
            "distance" to distance.trim(),
            "time" to time.trim()
        )
        if (cleanGoal["style"].isNullOrBlank() || cleanGoal["distance"].isNullOrBlank() || cleanGoal["time"].isNullOrBlank()) {
            return@runFirebase AuthResult.Error("Fill style, distance and target time.")
        }

        val ref = requireDb().collection("users").document(athleteId)
        val doc = ref.get().await()
        val currentGoals = (doc.get("goals") as? List<*>)
            ?.filterIsInstance<Map<*, *>>()
            ?.map { it.mapKeys { entry -> entry.key.toString() }.mapValues { entry -> entry.value.toString() } }
            ?: emptyList()
        ref.update(
            mapOf(
                "goals" to currentGoals + cleanGoal,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun deleteAthleteGoal(
        athleteId: String,
        style: String,
        distance: String,
        time: String
    ): AuthResult = runFirebase {
        val ref = requireDb().collection("users").document(athleteId)
        val doc = ref.get().await()
        val currentGoals = (doc.get("goals") as? List<*>)
            ?.filterIsInstance<Map<*, *>>()
            ?.map { it.mapKeys { entry -> entry.key.toString() }.mapValues { entry -> entry.value.toString() } }
            ?: emptyList()
        val idx = currentGoals.indexOfFirst {
            it["style"].orEmpty().equals(style.trim(), ignoreCase = true) &&
                it["distance"].orEmpty().equals(distance.trim(), ignoreCase = true) &&
                it["time"].orEmpty().trim() == time.trim()
        }
        if (idx >= 0) {
            val updated = currentGoals.filterIndexed { i, _ -> i != idx }
            ref.update(
                mapOf(
                    "goals" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    /**
     * Saves a timer result.
     *
     * Stored directly inside `groups/{groupId}.timerSessions` when tied to a group, and inside
     * `users/{coachId}.timerSessions` for the global log — both collections are already permitted
     * by the deployed Firestore rules without needing a separate `trainingSessions` rule.
     */
    suspend fun saveTimerTrainingSession(session: TimerTrainingSession): AuthResult = runFirebase {
        val coach = currentUser ?: return@runFirebase AuthResult.Error("Only a signed-in coach can save training sessions.")
        val db = requireDb()
        val entry = session.copy(
            id = session.id.ifBlank { java.util.UUID.randomUUID().toString() },
            date = session.date.ifBlank { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()) },
            title = session.title.trim(),
            comment = session.comment.trim()
        )
        // 1. Group history lives on the group document itself (transactional to prevent race conditions)
        if (entry.groupId.isNotBlank()) {
            val groupRef = db.collection("groups").document(entry.groupId)
            db.runTransaction { tx ->
                val groupDoc = tx.get(groupRef)
                if (groupDoc.exists()) {
                    val current = parseTimerSessionList(groupDoc.get("timerSessions"))
                    tx.update(groupRef, "timerSessions", (listOf(entry) + current).take(100).map(::timerSessionToMap))
                }
            }.await()
        }
        // 2. Global timer log lives on the coach's own user document (transactional)
        val coachRef = db.collection("users").document(coach.id)
        db.runTransaction { tx ->
            val coachDoc = tx.get(coachRef)
            val currentLog = parseTimerSessionList(coachDoc.get("timerSessions"))
            tx.update(coachRef, "timerSessions", (listOf(entry) + currentLog).take(60).map(::timerSessionToMap))
        }.await()
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun getRecentTimerTrainingSessions(limit: Int = 30): List<TimerTrainingSession> = runFirebase {
        val coach = currentUser ?: return@runFirebase emptyList()
        val doc = requireDb().collection("users").document(coach.id).get().await()
        parseTimerSessionList(doc.get("timerSessions")).take(limit)
    } ?: emptyList()

    suspend fun getGroupTimerTrainingSessions(groupId: String): List<TimerTrainingSession> = runFirebase {
        val doc = requireDb().collection("groups").document(groupId).get().await()
        parseTimerSessionList(doc.get("timerSessions"))
    } ?: emptyList()

    /** Deletes a timer result from the log/group; if it had athletes, optionally removes it from their history too. */
    suspend fun deleteTimerTrainingSession(session: TimerTrainingSession, removeFromAthletes: Boolean): AuthResult = runFirebase {
        val coach = currentUser ?: return@runFirebase AuthResult.Error("Not signed in.")
        val db = requireDb()
        fun matches(other: TimerTrainingSession): Boolean =
            if (session.id.isNotBlank() && other.id.isNotBlank()) other.id == session.id
            else other.date == session.date && other.style == session.style && other.distance == session.distance && other.time == session.time && other.targetLabel == session.targetLabel

        if (removeFromAthletes && session.athleteIds.isNotEmpty()) {
            session.athleteIds.distinct().forEach { athleteId ->
                val ref = db.collection("users").document(athleteId)
                val doc = ref.get().await()
                if (!doc.exists()) return@forEach
                val history = parseTrainingHistory(doc.get("trainingHistory"))
                val updated = removeFirstMatchingHistory(history, session.date, session.style, session.distance, session.time)
                if (updated.size != history.size) {
                    ref.update("trainingHistory", updated.map { trainingHistoryEntryToMap(it) }).await()
                }
            }
            TeamShareRepository.requestSync(session.athleteIds.toSet())
        }
        if (session.groupId.isNotBlank()) {
            val groupRef = db.collection("groups").document(session.groupId)
            val groupDoc = groupRef.get().await()
            if (groupDoc.exists()) {
                val updated = parseTimerSessionList(groupDoc.get("timerSessions")).filterNot(::matches)
                groupRef.update("timerSessions", updated.map(::timerSessionToMap)).await()
            }
        }
        val coachRef = db.collection("users").document(coach.id)
        val coachDoc = coachRef.get().await()
        if (coachDoc.exists()) {
            val updated = parseTimerSessionList(coachDoc.get("timerSessions")).filterNot(::matches)
            coachRef.update("timerSessions", updated.map(::timerSessionToMap)).await()
        }
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    private fun timerSessionToMap(session: TimerTrainingSession): Map<String, Any> = mapOf(
        "id" to session.id,
        "date" to session.date,
        "targetLabel" to session.targetLabel,
        "targetType" to session.targetType,
        "athleteIds" to session.athleteIds,
        "style" to session.style,
        "distance" to session.distance,
        "time" to session.time,
        "restTime" to session.restTime,
        "laps" to session.laps,
        "title" to session.title,
        "comment" to session.comment,
        "groupId" to session.groupId
    )

    private fun parseTimerSessionList(raw: Any?): List<TimerTrainingSession> =
        (raw as? List<*>)?.filterIsInstance<Map<*, *>>()?.map { m ->
            TimerTrainingSession(
                id = m["id"]?.toString().orEmpty(),
                date = m["date"]?.toString().orEmpty(),
                targetLabel = m["targetLabel"]?.toString().orEmpty(),
                targetType = m["targetType"]?.toString().orEmpty(),
                athleteIds = (m["athleteIds"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                style = m["style"]?.toString().orEmpty(),
                distance = m["distance"]?.toString().orEmpty(),
                time = m["time"]?.toString().orEmpty(),
                restTime = m["restTime"]?.toString().orEmpty(),
                laps = (m["laps"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                title = m["title"]?.toString().orEmpty(),
                comment = m["comment"]?.toString().orEmpty(),
                groupId = m["groupId"]?.toString().orEmpty()
            )
        }.orEmpty()

    suspend fun updateCoachPhoto(photoBase64: String): AuthResult = runFirebase {
        val user = currentUser ?: return@runFirebase AuthResult.Error("Not signed in.")
        requireDb().collection("users").document(user.id)
            .update("photoBase64", photoBase64.trim()).await()
        cachedUser = cachedUser?.copy(photoBase64 = photoBase64.trim())
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    data class HtmlImportSummary(
        val matchedAthletes: Int = 0,
        val createdAthletes: Int = 0,
        val importedTimes: Int = 0,
        val skippedAthletes: List<String> = emptyList()
    )

    /**
     * Imports an HTML evolution sheet (e.g. "Calhaus Náuticos") and associates every time with its
     * athlete. When [createMissingAthletes] is true, athletes not yet in Firestore are created first.
     */
    suspend fun importHtmlTimes(
        html: String,
        asRaceTimes: Boolean = false,
        createMissingAthletes: Boolean = true
    ): Result<HtmlImportSummary> = runFirebase {
        val coach = currentUser ?: return@runFirebase Result.failure(IllegalStateException("Apenas treinadores autenticados podem importar."))
        val cards = withContext(Dispatchers.Default) { parseHtmlEvolutionSheet(html) }
        if (cards.isEmpty()) {
            return@runFirebase Result.failure(IllegalArgumentException("Não foram encontrados cartões de atletas neste ficheiro HTML."))
        }
        val db = requireDb()
        val existingAthletes = getMyAthletes(requireFresh = true).toMutableList()
        var matchedCount = 0
        var createdCount = 0
        var totalTimes = 0
        val skipped = mutableListOf<String>()
        val syncedAthleteIds = mutableSetOf<String>()

        cards.forEach { card ->
            val displayName = card.fullName.ifBlank { card.nickname }
            var athlete = matchAthleteProfile(card, existingAthletes)
            if (athlete == null) {
                if (!createMissingAthletes) {
                    skipped += displayName
                    return@forEach
                }
                val newRef = db.collection("users").document()
                val newId = newRef.id
                newRef.set(
                    mapOf(
                        "email" to "",
                        "name" to displayName,
                        "accountType" to ACCOUNT_TYPE_ATHLETE,
                        "coachId" to coach.id,
                        "birthDate" to "",
                        "height" to "",
                        "weight" to "",
                        "bpm" to "",
                        "gender" to "N/D",
                        "goals" to emptyList<Map<String, String>>(),
                        "raceFreestyle" to emptyList<Map<String, String>>(),
                        "trainingFreestyle" to emptyList<Map<String, String>>(),
                        "raceBackstroke" to emptyList<Map<String, String>>(),
                        "trainingBackstroke" to emptyList<Map<String, String>>(),
                        "raceBreaststroke" to emptyList<Map<String, String>>(),
                        "trainingBreaststroke" to emptyList<Map<String, String>>(),
                        "raceButterfly" to emptyList<Map<String, String>>(),
                        "trainingButterfly" to emptyList<Map<String, String>>(),
                        "raceMedley" to emptyList<Map<String, String>>(),
                        "trainingMedley" to emptyList<Map<String, String>>(),
                        "raceOpenWater" to emptyList<Map<String, String>>(),
                        "trainingHistory" to emptyList<Map<String, Any>>(),
                        "photoBase64" to "",
                        "isMfaEnabled" to false,
                        "mfaSecret" to null,
                        "createdBy" to coach.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                athlete = AthleteProfile(id = newId, name = displayName, email = "", coachId = coach.id)
                existingAthletes += athlete
                createdCount++
            } else {
                matchedCount++
            }

            if (card.times.isEmpty()) return@forEach

            val ref = db.collection("users").document(athlete.id)
            val doc = ref.get().await()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            val currentHistory = parseTrainingHistory(doc.get("trainingHistory")).toMutableList()
            var latestTime = doc.getString("lastTrainingTime").orEmpty()
            var latestDate = doc.getString("lastTrainingDate").orEmpty()

            // Group times by destination Firestore field so we merge all seasons for each style cleanly
            val byField = card.times.groupBy { t ->
                if (t.openWater || asRaceTimes) raceFieldForStyle(t.style) else trainingFieldForStyle(t.style)
            }
            byField.forEach { (field, timesForField) ->
                if (field == null) return@forEach
                var entries = parsePerformanceList(doc.get(field))
                val raceEntries = mutableListOf<Map<String, String>>()
                timesForField.forEach { t ->
                    val date = seasonToHistoryDate(t.season)
                    val title = t.season.ifBlank { "Importado" }
                    val entry = PerformanceEntry(
                        distance = t.distance,
                        time = t.time,
                        date = date,
                        title = title,
                        comment = card.coachNote
                    )
                    if (t.openWater || asRaceTimes) raceEntries += performanceEntryToMap(entry)
                    else entries = mergeBestTrainingEntry(entries, entry)
                    if (!t.openWater && !asRaceTimes) {
                        val historyEntry = TrainingHistoryEntry(
                            date = date,
                            style = t.style,
                            distance = t.distance,
                            time = t.time,
                            title = title,
                            comment = ""
                        )
                        if (currentHistory.none { it.date == historyEntry.date && it.style.equals(historyEntry.style, true) && it.distance.equals(historyEntry.distance, true) && it.time == historyEntry.time }) {
                            currentHistory += historyEntry
                        }
                        latestTime = t.time
                        latestDate = date
                    }
                    totalTimes++
                }
                updates[field] = if (raceEntries.isNotEmpty()) FieldValue.arrayUnion(*raceEntries.toTypedArray())
                else entries.map(::performanceEntryToMap)
            }

            if (!asRaceTimes) {
                updates["trainingHistory"] = currentHistory.map(::trainingHistoryEntryToMap)
                if (latestTime.isNotBlank()) updates["lastTrainingTime"] = latestTime
                if (latestDate.isNotBlank()) updates["lastTrainingDate"] = latestDate
            }
            ref.update(updates).await()
            syncedAthleteIds += athlete.id
        }

        if (syncedAthleteIds.isNotEmpty()) {
            TeamShareRepository.requestSync(syncedAthleteIds)
        }
        Result.success(
            HtmlImportSummary(
                matchedAthletes = matchedCount,
                createdAthletes = createdCount,
                importedTimes = totalTimes,
                skippedAthletes = skipped
            )
        )
    } ?: Result.failure(IllegalStateException(firebaseErrorMessage()))

    suspend fun initMfaSetup(): String = runFirebase {
        val firebaseUser = requireAuth().currentUser ?: return@runFirebase ""
        val secret = Totp.newSecret()
        requireDb().collection("users").document(firebaseUser.uid).update(
            mapOf(
                "mfaSecret" to secret,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        cachedUser = profileFor(firebaseUser.uid)
        secret
    } ?: ""

    suspend fun enableMfa(code: String): AuthResult = runFirebase {
        val firebaseUser = requireAuth().currentUser ?: return@runFirebase AuthResult.Error("Not authenticated.")
        val profile = profileFor(firebaseUser.uid)
        val secret = profile.mfaSecret ?: return@runFirebase AuthResult.Error("Generate a 2FA key first.")
        if (!Totp.verify(secret, code)) return@runFirebase AuthResult.Error("Invalid code.")
        requireDb().collection("users").document(firebaseUser.uid).update(
            mapOf(
                "isMfaEnabled" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        cachedUser = profileFor(firebaseUser.uid)
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun disableMfa(): AuthResult = runFirebase {
        val firebaseUser = requireAuth().currentUser ?: return@runFirebase AuthResult.Error("Not authenticated.")
        requireDb().collection("users").document(firebaseUser.uid).update(
            mapOf(
                "isMfaEnabled" to false,
                "mfaSecret" to null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        cachedUser = profileFor(firebaseUser.uid)
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    suspend fun deactivateAccount(): AuthResult = runFirebase {
        val user = currentUser ?: return@runFirebase AuthResult.Error("Não autenticado.")
        requireDb().collection("users").document(user.id)
            .update(
                mapOf(
                    "isDeactivated" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        requireAuth().signOut()
        cachedUser = null
        AuthResult.Success
    } ?: AuthResult.Error(firebaseErrorMessage())

    fun logout() {
        auth?.signOut()
        cachedUser = null
        pendingMfaUser = null
    }

    private suspend fun profileFor(uid: String): User {
        val firebaseUser = requireAuth().currentUser
        val doc = requireDb().collection("users").document(uid).get().await()
        val email = doc.getString("email") ?: firebaseUser?.email.orEmpty()
        val name = doc.getString("name") ?: firebaseUser?.displayName ?: email.substringBefore("@")
        val accountType = doc.getString("accountType") ?: ACCOUNT_TYPE_COACH
        return User(
            id = uid,
            email = email,
            name = name,
            accountType = accountType,
            coachId = doc.getString("coachId"),
            isEmailVerified = firebaseUser?.isEmailVerified == true,
            isMfaEnabled = doc.getBoolean("isMfaEnabled") == true,
            mfaSecret = doc.getString("mfaSecret"),
            photoBase64 = doc.getString("photoBase64").orEmpty()
        )
    }

    private suspend fun createFirebaseAuthUserWithRest(email: String, password: String): String = withContext(Dispatchers.IO) {
        val endpoint = URL("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${BuildConfig.FIREBASE_API_KEY}")
        val body = JSONObject()
            .put("email", email)
            .put("password", password)
            .put("returnSecureToken", false)
            .toString()

        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }

        OutputStreamWriter(connection.outputStream).use { it.write(body) }
        val response = if (connection.responseCode in 200..299) {
            connection.inputStream.bufferedReader().use { it.readText() }
        } else {
            val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val message = runCatching {
                JSONObject(errorBody).getJSONObject("error").getString("message")
                    .lowercase()
                    .replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
            }.getOrDefault("Could not create athlete account.")
            error(message)
        }

        JSONObject(response).getString("localId")
    }

    private fun trainingFieldForStyle(style: String): String? =
        when (style.lowercase().replace(" ", "")) {
            "freestyle" -> "trainingFreestyle"
            "backstroke" -> "trainingBackstroke"
            "breaststroke" -> "trainingBreaststroke"
            "butterfly" -> "trainingButterfly"
            "medley" -> "trainingMedley"
            else -> null
        }

    private fun raceFieldForStyle(style: String): String? =
        when (style.lowercase().replace(" ", "")) {
            "freestyle" -> "raceFreestyle"
            "backstroke" -> "raceBackstroke"
            "breaststroke" -> "raceBreaststroke"
            "butterfly" -> "raceButterfly"
            "medley" -> "raceMedley"
            "openwater" -> "raceOpenWater"
            else -> null
        }

    private fun requireAuth() = auth ?: error(notConfiguredMessage)
    private fun requireDb() = db ?: error(notConfiguredMessage)

    private suspend inline fun <T> runFirebase(block: suspend () -> T): T? =
        if (!FirebaseInitializer.isConfigured) {
            lastFirebaseError = notConfiguredMessage
            null
        } else try {
            lastFirebaseError = null
            val result = block()
            result
        } catch (e: Exception) {
            lastFirebaseError = e.localizedMessage ?: "Unexpected Firebase error."
            null
        }

    private fun firebaseErrorMessage() = lastFirebaseError ?: notConfiguredMessage

    private val notConfiguredMessage =
        "Firebase is not configured. Fill the .env file with your project credentials."

    const val ACCOUNT_TYPE_COACH = "coach"
    const val ACCOUNT_TYPE_ATHLETE = "athlete"
}

private object Totp {
    private const val STEP_SECONDS = 30L
    private val random = SecureRandom()

    fun newSecret(): String {
        val bytes = ByteArray(20)
        random.nextBytes(bytes)
        return Base32.encode(bytes)
    }

    fun verify(secret: String, code: String): Boolean {
        if (code.length != 6 || !code.all { it.isDigit() }) return false
        val counter = System.currentTimeMillis() / 1000L / STEP_SECONDS
        return (-1L..1L).any { offset -> generate(secret, counter + offset) == code }
    }

    private fun generate(secret: String, counter: Long): String {
        val key = Base32.decode(secret)
        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val hmac = Mac.getInstance("HmacSHA1").apply {
            init(SecretKeySpec(key, "HmacSHA1"))
        }.doFinal(data)
        val offset = hmac.last().toInt() and 0x0f
        val binary = ((hmac[offset].toInt() and 0x7f) shl 24) or
            ((hmac[offset + 1].toInt() and 0xff) shl 16) or
            ((hmac[offset + 2].toInt() and 0xff) shl 8) or
            (hmac[offset + 3].toInt() and 0xff)
        val otp = binary % 10.0.pow(6).toInt()
        return otp.toString().padStart(6, '0')
    }
}

private object Base32 {
    private const val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun encode(bytes: ByteArray): String {
        var buffer = 0
        var bitsLeft = 0
        val out = StringBuilder()
        bytes.forEach { byte ->
            buffer = (buffer shl 8) or (byte.toInt() and 0xff)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                out.append(alphabet[(buffer shr (bitsLeft - 5)) and 31])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) out.append(alphabet[(buffer shl (5 - bitsLeft)) and 31])
        return out.toString()
    }

    fun decode(value: String): ByteArray {
        var buffer = 0
        var bitsLeft = 0
        val out = mutableListOf<Byte>()
        value.replace(" ", "").uppercase().forEach { char ->
            val idx = alphabet.indexOf(char)
            if (idx < 0) return@forEach
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.add(((buffer shr (bitsLeft - 8)) and 0xff).toByte())
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }
}

