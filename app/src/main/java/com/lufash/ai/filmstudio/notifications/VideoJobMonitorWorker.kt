package com.lufash.ai.filmstudio.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lufash.ai.filmstudio.model.FilmStudioJobStatus
import com.lufash.ai.filmstudio.model.LiveGenerationStage
import com.lufash.ai.filmstudio.network.LiveMirrorEngine
import com.lufash.ai.filmstudio.network.McpOAuthClient
import com.lufash.ai.filmstudio.network.McpVideoExecutionClient
import com.lufash.ai.filmstudio.network.ModelTimingManager
import com.lufash.ai.filmstudio.network.VideoRetrievalManager
import com.lufash.ai.filmstudio.security.SecureCredentialStore
import java.util.concurrent.TimeUnit

/**
 * Background read-only status monitor scheduled via WorkManager so active jobs
 * keep updating and send Android notifications even when Lufash AI is closed.
 * Never submits duplicate generation requests.
 */
class VideoJobMonitorWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val localId = inputData.getString(KEY_LOCAL_ID) ?: return Result.success()
        val store = SecureCredentialStore(applicationContext)
        val currentLive = store.loadLiveJobs().firstOrNull { it.localId == localId }
            ?: return Result.success()
        if (currentLive.isTerminal || currentLive.remoteJobId.isBlank() || currentLive.cancelRequested) {
            return Result.success()
        }

        val resourceUrl = store.loadMcpResourceUrl().orEmpty()
        if (resourceUrl.isBlank()) return Result.success()

        val accessToken = loadValidToken(store) ?: run {
            val expired = currentLive.copy(
                stage = LiveGenerationStage.FAILED,
                sessionExpired = true,
                errorMessage = "Authorization expired while monitoring in background. Re-authorize to continue.",
                completedAtMillis = System.currentTimeMillis(),
            )
            saveLiveJob(store, expired)
            VideoNotificationHelper.notifyJobFailed(applicationContext, expired, expired.errorMessage)
            return Result.success()
        }

        val poll = McpVideoExecutionClient.pollVideoTask(
            resourceUrl = resourceUrl,
            accessToken = accessToken,
            remoteTaskId = currentLive.remoteJobId,
        ).getOrElse { err ->
            val classified = LiveMirrorEngine.classifyError(err)
            if (classified.sessionExpired) {
                val failed = currentLive.copy(
                    stage = LiveGenerationStage.FAILED,
                    sessionExpired = true,
                    errorMessage = classified.message,
                    completedAtMillis = System.currentTimeMillis(),
                )
                saveLiveJob(store, failed)
                VideoNotificationHelper.notifyJobFailed(applicationContext, failed, classified.message)
                return Result.success()
            }
            saveLiveJob(
                store,
                currentLive.copy(
                    networkInterrupted = true,
                    connectionStatus = "CONNECTION INTERRUPTED",
                ),
            )
            enqueue(applicationContext, localId, delaySeconds = 30L)
            return Result.success()
        }

        val now = System.currentTimeMillis()
        val stage = LiveMirrorEngine.mapProviderStatusToStage(poll.status, poll.providerStatusRaw)
        when (stage) {
            LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO -> {
                if (poll.videoUrl.isBlank()) {
                    val failed = currentLive.copy(
                        stage = LiveGenerationStage.FAILED,
                        errorMessage = "Provider reported completion without a video URL.",
                        errorCode = "NO_VIDEO_URL",
                        completedAtMillis = now,
                    )
                    saveLiveJob(store, failed)
                    VideoNotificationHelper.notifyJobFailed(applicationContext, failed, failed.errorMessage)
                    return Result.success()
                }
                val check = VideoRetrievalManager.verifyVideoAccessible(poll.videoUrl)
                if (!check.ready) {
                    if (check.expired) {
                        val expired = currentLive.copy(
                            stage = LiveGenerationStage.FAILED,
                            videoUrl = poll.videoUrl,
                            videoExpired = true,
                            errorMessage = check.errorMessage,
                            completedAtMillis = now,
                        )
                        saveLiveJob(store, expired)
                        VideoNotificationHelper.notifyJobFailed(applicationContext, expired, check.errorMessage)
                    } else {
                        saveLiveJob(
                            store,
                            currentLive.copy(
                                stage = LiveGenerationStage.SUCCESS_RETRIEVING_VIDEO,
                                videoUrl = poll.videoUrl,
                                stageDetail = "SUCCESS — RETRIEVING VIDEO (${check.errorMessage})",
                                lastSyncedAtMillis = now,
                            ),
                        )
                        enqueue(applicationContext, localId, delaySeconds = 20L)
                    }
                    return Result.success()
                }

                val elapsedSec = ((now - currentLive.startedAtMillis).coerceAtLeast(0L) / 1000L).toInt()
                val nextTimings = ModelTimingManager.recordCompletedRun(
                    existing = store.loadModelTimingHistory(),
                    modelId = currentLive.modelId,
                    modelVersion = currentLive.modelVersion,
                    durationSeconds = elapsedSec,
                    completedAtMillis = now,
                )
                store.saveModelTimingHistory(nextTimings)

                val ready = currentLive.copy(
                    stage = LiveGenerationStage.VIDEO_READY,
                    stageDetail = "VIDEO READY — verified and ready to preview.",
                    reportedProgressPercent = poll.reportedProgressPercent ?: 100,
                    videoUrl = poll.videoUrl,
                    videoRetrievalVerified = true,
                    videoContentLengthBytes = check.contentLengthBytes,
                    videoExpired = false,
                    networkInterrupted = false,
                    connectionStatus = "Connected",
                    lastSyncedAtMillis = now,
                    completedAtMillis = now,
                )
                saveLiveJob(store, ready)
                updateHistoryStatus(store, localId, FilmStudioJobStatus.COMPLETED, poll.videoUrl, "", now)
                VideoNotificationHelper.notifyVideoReady(applicationContext, ready)
            }
            LiveGenerationStage.FAILED, LiveGenerationStage.TIMEOUT -> {
                val msg = poll.errorMessage.ifBlank { poll.statusDetail.ifBlank { "Generation failed on provider." } }
                val failed = currentLive.copy(
                    stage = stage,
                    stageDetail = msg,
                    errorMessage = msg,
                    lastSyncedAtMillis = now,
                    completedAtMillis = now,
                )
                saveLiveJob(store, failed)
                updateHistoryStatus(store, localId, FilmStudioJobStatus.FAILED, "", msg, now)
                VideoNotificationHelper.notifyJobFailed(applicationContext, failed, msg)
            }
            LiveGenerationStage.CANCELLED -> {
                val cancelled = currentLive.copy(
                    stage = LiveGenerationStage.CANCELLED,
                    stageDetail = poll.statusDetail.ifBlank { "Cancelled on server." },
                    lastSyncedAtMillis = now,
                    completedAtMillis = now,
                )
                saveLiveJob(store, cancelled)
                updateHistoryStatus(store, localId, FilmStudioJobStatus.CANCELLED, "", "", now)
            }
            else -> {
                val elapsedSec = ((now - currentLive.startedAtMillis).coerceAtLeast(0L) / 1000L).toInt()
                val timing = ModelTimingManager.resolveEstimate(
                    providerEstimatedRemainingSeconds = poll.estimatedRemainingSeconds,
                    modelId = currentLive.modelId,
                    modelVersion = currentLive.modelVersion,
                    elapsedSeconds = elapsedSec,
                    history = store.loadModelTimingHistory(),
                )
                val updated = LiveMirrorEngine.applyIdempotentMirrorUpdate(
                    current = currentLive,
                    incomingStage = stage,
                    providerStatusRaw = poll.providerStatusRaw,
                    stageDetail = poll.statusDetail.ifBlank { stage.label },
                    reportedProgressPercent = poll.reportedProgressPercent,
                    estimatedRemainingSeconds = timing.remainingSeconds,
                    etaSource = timing.source,
                    eventSequence = poll.eventSequence,
                    syncedAtMillis = now,
                )
                saveLiveJob(store, updated)
                enqueue(applicationContext, localId, delaySeconds = 18L)
            }
        }
        return Result.success()
    }

    private suspend fun loadValidToken(store: SecureCredentialStore): String? {
        val current = store.loadMcpAccessToken() ?: return null
        val expiresAt = store.loadMcpExpiresAtMillis()
        if (expiresAt == 0L || System.currentTimeMillis() < expiresAt - 60_000L) return current
        val refresh = store.loadMcpRefreshToken() ?: return null
        val tokenEndpoint = store.loadMcpTokenEndpoint() ?: return null
        val clientId = store.loadMcpClientId().orEmpty().ifBlank { "lufash-ai-android" }
        val resourceUrl = store.loadMcpResourceUrl().orEmpty()
        return McpOAuthClient.refreshAccessToken(
            tokenEndpoint = tokenEndpoint,
            clientId = clientId,
            refreshToken = refresh,
            resourceUrl = resourceUrl,
        ).getOrNull()?.let { refreshed ->
            store.saveAuthorizedSessionCredentials(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken ?: refresh,
                clientId = clientId,
                tokenEndpoint = tokenEndpoint,
                resourceUrl = resourceUrl,
                expiresInSeconds = refreshed.expiresInSeconds,
            )
            refreshed.accessToken
        }
    }

    private fun saveLiveJob(store: SecureCredentialStore, updated: com.lufash.ai.filmstudio.model.LiveProcessingJob) {
        val list = listOf(updated) + store.loadLiveJobs().filterNot { it.localId == updated.localId }
        store.saveLiveJobs(list.take(25))
    }

    private fun updateHistoryStatus(
        store: SecureCredentialStore,
        localId: String,
        status: FilmStudioJobStatus,
        videoUrl: String,
        errorMessage: String,
        now: Long,
    ) {
        val updated = store.loadJobsHistory().map { j ->
            if (j.localId == localId) {
                j.copy(
                    status = status,
                    videoUrl = videoUrl.ifBlank { j.videoUrl },
                    errorMessage = errorMessage.ifBlank { j.errorMessage },
                    updatedAtMillis = now,
                )
            } else j
        }
        store.saveJobsHistory(updated)
    }

    companion object {
        private const val KEY_LOCAL_ID = "local_id"

        fun enqueue(context: Context, localId: String, delaySeconds: Long = 15L) {
            val request = OneTimeWorkRequestBuilder<VideoJobMonitorWorker>()
                .setInputData(workDataOf(KEY_LOCAL_ID to localId))
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "lufash_monitor_$localId",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context, localId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("lufash_monitor_$localId")
        }
    }
}
