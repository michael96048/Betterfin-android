package dev.jdtech.jellyfin.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

@HiltWorker
class MediaDownloadWorker
@AssistedInject
constructor(
    @Assisted private val appContext: Context,
    @Assisted private val params: WorkerParameters,
    private val database: ServerDatabaseDao,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val url = params.inputData.getString(KEY_URL) ?: return@withContext Result.failure()
            val destPath =
                params.inputData.getString(KEY_DEST) ?: return@withContext Result.failure()
            val sourceId =
                params.inputData.getString(KEY_SOURCE_ID) ?: return@withContext Result.failure()
            val token = params.inputData.getString(KEY_TOKEN)
            val dest = File(destPath)
            dest.parentFile?.mkdirs()
            try {
                val client = OkHttpClient.Builder().build()
                val requestBuilder = Request.Builder().url(url)
                if (!token.isNullOrBlank()) {
                    requestBuilder.header("X-Emby-Token", token)
                }
                client.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val message =
                            if (response.code in listOf(400, 403, 500)) {
                                ERROR_TRANSCODE
                            } else {
                                "HTTP ${response.code}"
                            }
                        return@withContext Result.failure(workDataOf(KEY_ERROR to message))
                    }
                    val body = response.body ?: return@withContext Result.failure()
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        FileOutputStream(dest).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var read: Int
                            var downloaded = 0L
                            while (input.read(buffer).also { read = it } >= 0) {
                                if (isStopped) {
                                    dest.delete()
                                    return@withContext Result.failure()
                                }
                                output.write(buffer, 0, read)
                                downloaded += read
                                val progress =
                                    if (total > 0) ((downloaded * 100) / total).toInt() else 0
                                setProgress(workDataOf(KEY_PROGRESS to progress))
                            }
                        }
                    }
                }
                val finished = dest.path.replace(".download", "")
                if (dest.renameTo(File(finished))) {
                    database.setSourcePath(sourceId, finished)
                }
                Result.success()
            } catch (error: Exception) {
                Timber.e(error, "Media download failed")
                dest.delete()
                Result.failure(workDataOf(KEY_ERROR to (error.message ?: "download failed")))
            }
        }

    companion object {
        const val KEY_URL = "url"
        const val KEY_DEST = "dest"
        const val KEY_SOURCE_ID = "sourceId"
        const val KEY_TOKEN = "token"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val ERROR_TRANSCODE = "transcode_unavailable"
    }
}
