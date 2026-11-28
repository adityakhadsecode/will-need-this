package com.willneedthis.app.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.willneedthis.app.core.notifications.Notifications
import com.willneedthis.app.core.sync.BackupManager
import com.willneedthis.app.core.sync.DriveAuthRequiredException
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.domain.usecase.ItemPipeline
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import java.io.IOException

@HiltWorker
class ProcessItemWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val pipeline: ItemPipeline,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getString(KEY_ITEM_ID) ?: return Result.failure()
        return when (pipeline.process(itemId, runAttemptCount)) {
            ItemPipeline.Outcome.DONE -> Result.success()
            ItemPipeline.Outcome.RETRY -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        Notifications.processingForegroundInfo(applicationContext, "Organizing your saved item")

    companion object {
        const val KEY_ITEM_ID = "item_id"
        private const val MAX_RETRIES = 6
    }
}

@HiltWorker
class SweepWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val pipeline: ItemPipeline,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val retry = pipeline.sweep()
        return if (retry && runAttemptCount < 4) Result.retry() else Result.success()
    }
}

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repo: ItemRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getString(KEY_ITEM_ID) ?: return Result.failure()
        val item = repo.get(itemId) ?: return Result.success()
        if (item.isArchived || item.reminderAt == null) return Result.success()
        val title = item.aiAction?.let { "Reminder: $it" } ?: "Reminder"
        val body = listOfNotNull(item.title ?: item.fileName ?: item.type.label, item.aiIntent ?: item.userNote)
            .joinToString(" — ")
        Notifications.showReminder(applicationContext, itemId, title, body)
        repo.setReminder(itemId, null)
        return Result.success()
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
    }
}

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backups: BackupManager,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val bytes = backups.backupToDrive()
        Result.success(workDataOf(KEY_BYTES to bytes))
    } catch (e: CancellationException) {
        throw e
    } catch (e: DriveAuthRequiredException) {
        Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Reconnect Google Drive")))
    } catch (e: IOException) {
        Log.w("BackupWorker", "Backup failed", e)
        if (runAttemptCount < 3) Result.retry() else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Backup failed")))
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        Notifications.processingForegroundInfo(applicationContext, "Backing up to Google Drive")

    companion object {
        const val KEY_BYTES = "bytes"
        const val KEY_ERROR = "error"
    }
}
