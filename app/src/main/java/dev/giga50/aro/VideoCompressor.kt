package dev.giga50.aro

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Media3 Transformer is Looper-confined. Call compress() from the Android main thread. */
class VideoCompressor(private val context: Context) {
    suspend fun compress(uri: Uri, durationMs: Long): File = suspendCancellableCoroutine { cont ->
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "VideoCompressor must be started on the main thread"
        }
        val out = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "aro_${System.currentTimeMillis()}.mp4")
        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!cont.isActive) return
                    if (out.length() > 5L * 1024L * 1024L) {
                        cont.resumeWithException(IllegalStateException("После обработки видео больше 5 МБ. Выбери более короткий ролик."))
                    } else cont.resume(out)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            }).build()
        cont.invokeOnCancellation {
            // Transformer cancellation must also happen on its owning Looper.
            if (Looper.myLooper() == Looper.getMainLooper()) transformer.cancel()
        }
        try {
            transformer.start(EditedMediaItem.Builder(MediaItem.fromUri(uri)).build(), out.absolutePath)
        } catch (t: Throwable) {
            if (cont.isActive) cont.resumeWithException(t)
        }
    }
}
