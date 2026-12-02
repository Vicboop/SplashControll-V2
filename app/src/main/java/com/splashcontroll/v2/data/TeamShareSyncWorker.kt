package com.splashcontroll.v2.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.splashcontroll.v2.FirebaseInitializer
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class TeamShareSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        FirebaseInitializer.initialize(applicationContext)
        if (!FirebaseInitializer.isConfigured) return Result.failure()
        val coachId = inputData.getString(COACH_ID) ?: return Result.failure()
        // A pending job never uploads another signed-in user's data.
        if (FirebaseAuth.getInstance().currentUser?.uid != coachId) return Result.success()
        val changedIds = inputData.getStringArray(ATHLETE_IDS)?.toSet()
        return try {
            TeamShareRepository.sync(changedIds, expectedCoachId = coachId)
            Result.success()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            if (FirebaseAuth.getInstance().currentUser?.uid != coachId) Result.success() else Result.retry()
        }
    }

    companion object {
        private const val COACH_ID = "coachId"
        private const val ATHLETE_IDS = "athleteIds"
        internal fun enqueue(coachId: String, changedAthleteIds: Set<String>?) {
            val context = FirebaseApp.getInstance().applicationContext
            val request = OneTimeWorkRequestBuilder<TeamShareSyncWorker>()
                .setInputData(workDataOf(COACH_ID to coachId, ATHLETE_IDS to changedAthleteIds?.toTypedArray()))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()
            // Appending avoids cancelling an upload or losing a save that arrives
            // while the previous worker is reading its Firebase snapshot.
            WorkManager.getInstance(context).enqueueUniqueWork(
                "team-times-$coachId", ExistingWorkPolicy.APPEND_OR_REPLACE, request
            )
        }
    }
}

