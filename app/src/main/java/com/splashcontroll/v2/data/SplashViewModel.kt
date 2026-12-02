package com.splashcontroll.v2.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SplashUiState(
    val user: AuthRepository.User? = AuthRepository.currentUser,
    val athletes: List<AuthRepository.AthleteProfile> = emptyList(),
    val groups: List<AuthRepository.TrainingGroup> = emptyList(),
    val sessions: List<AuthRepository.TimerTrainingSession> = emptyList(),
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val preselectedTimerGroupId: String? = null,
    val focusedCalendarDate: String? = null,
    val activeWorkoutRun: ActiveWorkoutRun? = null,
    val isAnyTimerRunning: Boolean = false
)

class SplashViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SplashUiState(user = AuthRepository.currentUser))
    val uiState: StateFlow<SplashUiState> = _uiState.asStateFlow()

    val currentUser: AuthRepository.User? get() = AuthRepository.currentUser
    val isCoach: Boolean get() = currentUser?.accountType != AuthRepository.ACCOUNT_TYPE_ATHLETE

    fun refreshUserFromRepo() {
        _uiState.update { it.copy(user = AuthRepository.currentUser) }
    }

    fun loadDashboardData(forceRefresh: Boolean = false) {
        val u = AuthRepository.currentUser ?: return
        if (_uiState.value.hasLoadedOnce && !forceRefresh && _uiState.value.user?.id == u.id) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    user = u,
                    isInitialLoading = !it.hasLoadedOnce,
                    isRefreshing = it.hasLoadedOnce
                )
            }
            try {
                coroutineScope {
                    val athletesDeferred = async { AuthRepository.getMyAthletes(requireFresh = forceRefresh) }
                    val groupsDeferred = async { AuthRepository.getMyGroups(requireFresh = forceRefresh) }
                    val sessionsDeferred = async { AuthRepository.getRecentTimerTrainingSessions(limit = 60) }
                    val athletes = athletesDeferred.await()
                    val groups = groupsDeferred.await()
                    val sessions = sessionsDeferred.await()
                    _uiState.update {
                        it.copy(
                            user = AuthRepository.currentUser,
                            athletes = athletes,
                            groups = groups,
                            sessions = sessions,
                            isInitialLoading = false,
                            isRefreshing = false,
                            hasLoadedOnce = true
                        )
                    }
                }
                TeamShareRepository.requestSync()
            } catch (_: Exception) {
                _uiState.update { it.copy(isInitialLoading = false, isRefreshing = false) }
            }
        }
    }

    suspend fun reloadAllNow() {
        val u = AuthRepository.currentUser ?: return
        coroutineScope {
            val a = async { AuthRepository.getMyAthletes(requireFresh = false) }
            val g = async { AuthRepository.getMyGroups(requireFresh = false) }
            val s = async { AuthRepository.getRecentTimerTrainingSessions(limit = 60) }
            _uiState.update {
                it.copy(
                    user = AuthRepository.currentUser ?: u,
                    athletes = a.await(),
                    groups = g.await(),
                    sessions = s.await(),
                    hasLoadedOnce = true
                )
            }
        }
    }

    fun requestTimerForGroup(groupId: String?) {
        _uiState.update { it.copy(preselectedTimerGroupId = groupId) }
    }

    fun consumePreselectedTimerGroup() {
        _uiState.update { it.copy(preselectedTimerGroupId = null) }
    }

    fun requestCalendarDate(dateDdMmYyyy: String?) {
        _uiState.update { it.copy(focusedCalendarDate = dateDdMmYyyy) }
    }

    fun consumeFocusedCalendarDate() {
        _uiState.update { it.copy(focusedCalendarDate = null) }
    }

    fun startWorkoutInTimer(plan: WorkoutPlan, blockIndex: Int = 0) {
        _uiState.update {
            it.copy(
                activeWorkoutRun = ActiveWorkoutRun(
                    plan = plan,
                    currentBlockIndex = blockIndex.coerceIn(0, (plan.blocks.lastIndex).coerceAtLeast(0))
                )
            )
        }
    }

    fun advanceWorkoutBlock(delta: Int) {
        _uiState.update { state ->
            val run = state.activeWorkoutRun ?: return@update state
            val nextIdx = (run.currentBlockIndex + delta).coerceIn(0, (run.plan.blocks.lastIndex).coerceAtLeast(0))
            state.copy(activeWorkoutRun = run.copy(currentBlockIndex = nextIdx))
        }
    }

    fun clearActiveWorkout() {
        _uiState.update { it.copy(activeWorkoutRun = null) }
    }

    fun setAnyTimerRunning(running: Boolean) {
        if (_uiState.value.isAnyTimerRunning != running) {
            _uiState.update { it.copy(isAnyTimerRunning = running) }
        }
    }

    // ── Auth ──────────────────────────────────────────────────────────────────
    suspend fun register(name: String, email: String, password: String) =
        AuthRepository.register(name, email, password)

    suspend fun verifyEmail(email: String) = AuthRepository.verifyEmail(email)
    suspend fun resendEmailVerification() = AuthRepository.resendEmailVerification()

    suspend fun login(email: String, password: String): AuthRepository.LoginResult {
        val res = AuthRepository.login(email, password)
        if (res is AuthRepository.LoginResult.Success) {
            _uiState.update { it.copy(user = AuthRepository.currentUser, hasLoadedOnce = false) }
        }
        return res
    }

    suspend fun verifyMfaLogin(code: String): AuthRepository.AuthResult {
        val res = AuthRepository.verifyMfaLogin(code)
        if (res is AuthRepository.AuthResult.Success) {
            _uiState.update { it.copy(user = AuthRepository.currentUser, hasLoadedOnce = false) }
        }
        return res
    }

    suspend fun requestPasswordReset(email: String) = AuthRepository.requestPasswordReset(email)
    suspend fun changePassword(current: String, newPass: String) = AuthRepository.changePassword(current, newPass)
    suspend fun initMfaSetup() = AuthRepository.initMfaSetup()

    suspend fun enableMfa(code: String): AuthRepository.AuthResult {
        val res = AuthRepository.enableMfa(code)
        refreshUserFromRepo()
        return res
    }

    suspend fun disableMfa(): AuthRepository.AuthResult {
        val res = AuthRepository.disableMfa()
        refreshUserFromRepo()
        return res
    }

    suspend fun updateCoachPhoto(photoBase64: String): AuthRepository.AuthResult {
        val res = AuthRepository.updateCoachPhoto(photoBase64)
        refreshUserFromRepo()
        return res
    }

    suspend fun deactivateAccount(): AuthRepository.AuthResult {
        val res = AuthRepository.deactivateAccount()
        if (res is AuthRepository.AuthResult.Success) {
            _uiState.value = SplashUiState(user = null)
        }
        return res
    }

    fun logout() {
        AuthRepository.logout()
        _uiState.value = SplashUiState(user = null)
    }

    // ── Athletes & Groups (auto-sync reactive state!) ─────────────────────────
    suspend fun createAthlete(
        name: String,
        email: String = "",
        temporaryPassword: String = "",
        birthDate: String = "",
        height: String = "",
        weight: String = "",
        bpm: String = "",
        gender: String = "",
        goals: List<Map<String, String>> = emptyList(),
        raceFreestyle: List<AuthRepository.PerformanceEntry> = emptyList(),
        trainingFreestyle: List<AuthRepository.PerformanceEntry> = emptyList(),
        raceBackstroke: List<AuthRepository.PerformanceEntry> = emptyList(),
        trainingBackstroke: List<AuthRepository.PerformanceEntry> = emptyList(),
        raceBreaststroke: List<AuthRepository.PerformanceEntry> = emptyList(),
        trainingBreaststroke: List<AuthRepository.PerformanceEntry> = emptyList(),
        raceButterfly: List<AuthRepository.PerformanceEntry> = emptyList(),
        trainingButterfly: List<AuthRepository.PerformanceEntry> = emptyList(),
        raceMedley: List<AuthRepository.PerformanceEntry> = emptyList(),
        trainingMedley: List<AuthRepository.PerformanceEntry> = emptyList(),
        photoBase64: String = "",
        assignToGroupId: String? = null
    ): AuthRepository.CreateAthleteResult {
        val result = AuthRepository.createAthlete(
            name = name,
            email = email,
            temporaryPassword = temporaryPassword,
            birthDate = birthDate,
            height = height,
            weight = weight,
            bpm = bpm,
            gender = gender,
            goals = goals,
            raceFreestyle = raceFreestyle,
            trainingFreestyle = trainingFreestyle,
            raceBackstroke = raceBackstroke,
            trainingBackstroke = trainingBackstroke,
            raceBreaststroke = raceBreaststroke,
            trainingBreaststroke = trainingBreaststroke,
            raceButterfly = raceButterfly,
            trainingButterfly = trainingButterfly,
            raceMedley = raceMedley,
            trainingMedley = trainingMedley,
            photoBase64 = photoBase64
        )
        if (result.isSuccess) {
            reloadAllNow()
            if (!assignToGroupId.isNullOrBlank()) {
                val created = _uiState.value.athletes.firstOrNull {
                    it.name.equals(name.trim(), ignoreCase = true) &&
                        (email.isBlank() || it.email.equals(email.trim(), ignoreCase = true))
                }
                val targetGroup = _uiState.value.groups.firstOrNull { it.id == assignToGroupId }
                if (created != null && targetGroup != null) {
                    AuthRepository.updateGroupAthletes(
                        assignToGroupId,
                        (targetGroup.athleteIds + created.id).distinct()
                    )
                    reloadAllNow()
                }
            }
        }
        return result
    }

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
    ): AuthRepository.AuthResult {
        val res = AuthRepository.updateAthleteInfo(athleteId, name, birthDate, height, weight, bpm, gender, mainStyle, photoBase64)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun archiveAthlete(athleteId: String): AuthRepository.AuthResult {
        val res = AuthRepository.archiveAthlete(athleteId)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun mergeAthleteTimes(sourceId: String, targetId: String): AuthRepository.AuthResult {
        val res = AuthRepository.mergeAthleteTimes(sourceId, targetId)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun createTrainingGroup(group: AuthRepository.TrainingGroup): AuthRepository.AuthResult {
        val res = AuthRepository.createTrainingGroup(group)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun updateTrainingGroup(
        groupId: String,
        name: String,
        schedule: List<AuthRepository.ScheduleSlot>,
        athleteIds: List<String>,
        subGroups: List<AuthRepository.TrainingSubGroup>
    ): AuthRepository.AuthResult {
        val res = AuthRepository.updateTrainingGroup(groupId, name, schedule, athleteIds, subGroups)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun updateGroupAthletes(groupId: String, athleteIds: List<String>): AuthRepository.AuthResult {
        val res = AuthRepository.updateGroupAthletes(groupId, athleteIds)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun deleteTrainingGroup(groupId: String): AuthRepository.AuthResult {
        val res = AuthRepository.deleteTrainingGroup(groupId)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    // ── Times, Goals & Sessions ───────────────────────────────────────────────
    suspend fun saveTrainingTime(
        athleteIds: List<String>,
        style: String,
        distance: String,
        time: String,
        date: String? = null,
        title: String = "",
        comment: String = "",
        laps: List<String> = emptyList(),
        refreshAfter: Boolean = true,
        onRecordsSaved: ((Set<String>) -> Unit)? = null
    ): AuthRepository.AuthResult {
        val res = AuthRepository.saveTrainingTime(athleteIds, style, distance, time, date, title, comment, laps, onRecordsSaved)
        if (res is AuthRepository.AuthResult.Success && refreshAfter) reloadAllNow()
        return res
    }

    suspend fun saveRaceTime(
        athleteId: String,
        style: String,
        distance: String,
        time: String,
        title: String = "",
        comment: String = "",
        refreshAfter: Boolean = true
    ): AuthRepository.AuthResult {
        val res = AuthRepository.saveRaceTime(athleteId, style, distance, time, title, comment)
        if (res is AuthRepository.AuthResult.Success && refreshAfter) reloadAllNow()
        return res
    }

    suspend fun addAthleteGoal(athleteId: String, style: String, distance: String, time: String): AuthRepository.AuthResult {
        val res = AuthRepository.addAthleteGoal(athleteId, style, distance, time)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun deleteAthleteGoal(athleteId: String, style: String, distance: String, time: String): AuthRepository.AuthResult {
        val res = AuthRepository.deleteAthleteGoal(athleteId, style, distance, time)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun deleteTrainingEntry(athleteId: String, style: String, distance: String): AuthRepository.AuthResult {
        val res = AuthRepository.deleteTrainingEntry(athleteId, style, distance)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun editTrainingEntry(
        athleteId: String,
        style: String,
        distance: String,
        newTime: String,
        title: String? = null,
        comment: String? = null,
        race: Boolean = false,
        originalEntry: AuthRepository.PerformanceEntry? = null
    ): AuthRepository.AuthResult {
        val res = AuthRepository.editTrainingEntry(athleteId, style, distance, newTime, title, comment, race, originalEntry)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun deleteHistoryEntry(athleteId: String, entry: AuthRepository.TrainingHistoryEntry): AuthRepository.AuthResult {
        val res = AuthRepository.deleteHistoryEntry(athleteId, entry)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun editHistoryEntry(
        athleteId: String,
        oldEntry: AuthRepository.TrainingHistoryEntry,
        newTime: String,
        title: String? = null,
        comment: String? = null
    ): AuthRepository.AuthResult {
        val res = AuthRepository.editHistoryEntry(athleteId, oldEntry, newTime, title, comment)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun saveTimerTrainingSession(session: AuthRepository.TimerTrainingSession, refreshAfter: Boolean = true): AuthRepository.AuthResult {
        val res = AuthRepository.saveTimerTrainingSession(session)
        if (res is AuthRepository.AuthResult.Success && refreshAfter) reloadAllNow()
        return res
    }

    suspend fun getGroupTimerTrainingSessions(groupId: String) =
        AuthRepository.getGroupTimerTrainingSessions(groupId)

    suspend fun deleteTimerTrainingSession(session: AuthRepository.TimerTrainingSession, removeFromAthletes: Boolean): AuthRepository.AuthResult {
        val res = AuthRepository.deleteTimerTrainingSession(session, removeFromAthletes)
        if (res is AuthRepository.AuthResult.Success) reloadAllNow()
        return res
    }

    suspend fun importHtmlTimes(html: String, asRaceTimes: Boolean = false, createMissingAthletes: Boolean = true): Result<AuthRepository.HtmlImportSummary> {
        val res = AuthRepository.importHtmlTimes(html, asRaceTimes, createMissingAthletes)
        if (res.isSuccess) reloadAllNow()
        return res
    }
}
