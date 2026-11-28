package com.willneedthis.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkScheduler @Inject constructor(@ApplicationContext private val context: Context) {

    private val work: WorkManager get() = WorkManager.getInstance(context)

    /** Runs the full pipeline for one item. [rerun] restarts it if it's already queued or running. */
    fun process(itemId: String, rerun: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<ProcessItemWorker>()
            .setInputData(workDataOf(ProcessItemWorker.KEY_ITEM_ID to itemId))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG_PROCESS)
            .build()
        val policy = if (rerun) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        work.enqueueUniqueWork("process-$itemId", policy, request)
    }

    /**
     * Catches up on everything: missing embeddings (e.g. after switching provider), items the
     * AI hasn't filed yet, and voice notes waiting for a speech model.
     */
    fun sweep(replace: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<SweepWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .addTag(TAG_SWEEP)
            .build()
        work.enqueueUniqueWork(UNIQUE_SWEEP, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    fun observeSweepRunning(): Flow<Boolean> = work.getWorkInfosForUniqueWorkFlow(UNIQUE_SWEEP)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }

    fun scheduleReminder(itemId: String, atMillis: Long) {
        val delay = (atMillis - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInputData(workDataOf(ReminderWorker.KEY_ITEM_ID to itemId))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(TAG_REMINDER)
            .build()
        work.enqueueUniqueWork("reminder-$itemId", ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelReminder(itemId: String) {
        work.cancelUniqueWork("reminder-$itemId")
    }

    /** Daily Drive backup while enabled; wifi-only when the person asked for it. */
    fun configureAutoBackup(enabled: Boolean, wifiOnly: Boolean) {
        if (!enabled) {
            work.cancelUniqueWork(UNIQUE_AUTO_BACKUP)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(backupConstraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        work.enqueueUniquePeriodicWork(UNIQUE_AUTO_BACKUP, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Backs up now. Replaces a manual backup that is still waiting (e.g. backing off after a
     * failure), so tapping "Sync now" always starts a fresh attempt.
     */
    fun backupNow() {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        work.enqueueUniqueWork(UNIQUE_MANUAL_BACKUP, ExistingWorkPolicy.REPLACE, request)
    }

    fun observeManualBackup(): Flow<WorkInfo?> =
        work.getWorkInfosForUniqueWorkFlow(UNIQUE_MANUAL_BACKUP)
            .map { infos -> infos.firstOrNull { !it.state.isFinished } ?: infos.lastOrNull() }

    private fun backupConstraints(wifiOnly: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    companion object {
        const val TAG_PROCESS = "process"
        const val TAG_SWEEP = "sweep"
        const val TAG_REMINDER = "reminder"
        private const val UNIQUE_SWEEP = "sweep"
        private const val UNIQUE_AUTO_BACKUP = "auto-backup"
        private const val UNIQUE_MANUAL_BACKUP = "manual-backup"
    }
}
