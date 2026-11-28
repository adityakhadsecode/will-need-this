package com.willneedthis.app.work

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.willneedthis.app.core.notifications.Notifications
import com.willneedthis.app.core.settings.BackupErrorKind
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.sync.BackupManager
import com.willneedthis.app.core.sync.DriveAuthRequiredException
import com.willneedthis.app.core.sync.DriveRejectedException
import com.willneedthis.app.core.sync.DriveSetupException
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
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val bytes = backups.backupToDrive()
        Result.success(workDataOf(KEY_BYTES to bytes))
    } catch (e: CancellationException) {
        throw e
    } catch (e: DriveAuthRequiredException) {
        fail(e.message ?: "Reconnect Google Drive", BackupErrorKind.AUTH)
    } catch (e: DriveSetupException) {
        fail(e.message ?: "Google Drive isn't set up for this app", BackupErrorKind.SETUP)
    } catch (e: IOException) {
        // Connection trouble or a busy Drive: worth another go after a backoff.
        Log.w(TAG, "Backup failed", e)
        if (runAttemptCount < MAX_ATTEMPTS) {
            Result.retry()
        } else {
            fail(e.message ?: "Couldn't reach Google Drive. Check your connection.", BackupErrorKind.OTHER)
        }
    } catch (e: Exception) {
        // Anything else used to vanish silently; the person sees it in Settings now.
        Log.e(TAG, "Backup failed", e)
        val message = when (e) {
            is DriveRejectedException -> e.message
            else -> e.message?.let { "Backup failed: $it" }
        } ?: "Backup failed"
        fail(message, BackupErrorKind.OTHER)
    }

    private suspend fun fail(message: String, kind: BackupErrorKind): Result {
        runCatching { settings.recordBackupError(message, kind) }
        return Result.failure(workDataOf(KEY_ERROR to message, KEY_KIND to kind.name))
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        Notifications.processingForegroundInfo(applicationContext, "Backing up to Google Drive")

    companion object {
        const val KEY_BYTES = "bytes"
        const val KEY_ERROR = "error"
        const val KEY_KIND = "kind"
        private const val TAG = "BackupWorker"
        private const val MAX_ATTEMPTS = 3
    }
}
