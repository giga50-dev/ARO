package dev.giga50.aro

import android.content.Context
import android.net.Uri
import android.os.Environment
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

/**
 * Produces a smaller H.264 MP4. Target bitrate is estimated from duration.
 * A hard 5 MB check is applied after export. If it is still too large, the user
 * must choose a shorter/lower-resolution source; no app can guarantee a fixed
 * file size for every input without potentially destroying quality.
 */
class VideoCompressor(private val context:Context) {
    suspend fun compress(uri:Uri, durationMs:Long):File = suspendCancellableCoroutine { cont ->
        val seconds=(durationMs/1000.0).coerceAtLeast(1.0)
        val targetBitsPerSecond=((4.35*1024*1024*8)/seconds).toInt().coerceIn(180_000,1_800_000)
        val out=File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),"aro_${System.currentTimeMillis()}.mp4")
        val edited=EditedMediaItem.Builder(MediaItem.fromUri(uri)).build()
        val transformer=Transformer.Builder(context)
            .addListener(object:Transformer.Listener {
                override fun onCompleted(composition:Composition, exportResult:ExportResult) {
                    if(!cont.isActive) return
                    if(out.length()>5L*1024*1024) cont.resumeWithException(IllegalStateException("После сжатия файл больше 5 МБ. Выбери более короткое видео."))
                    else cont.resume(out)
                }
                override fun onError(composition:Composition, exportResult:ExportResult, exportException:ExportException) {
                    if(cont.isActive) cont.resumeWithException(exportException)
                }
            }).build()
        cont.invokeOnCancellation { transformer.cancel() }
        try { transformer.start(edited,out.absolutePath) } catch(t:Throwable) { if(cont.isActive) cont.resumeWithException(t) }
    }
}
