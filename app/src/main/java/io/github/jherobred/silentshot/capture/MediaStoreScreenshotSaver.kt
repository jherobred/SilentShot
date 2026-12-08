package io.github.jherobred.silentshot.capture

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Encodes a captured [HardwareBuffer] to lossless PNG in MediaStore under DCIM/Screenshots.
 */
class MediaStoreScreenshotSaver(
    context: Context,
    private val filenameGenerator: ScreenshotFilenameGenerator = ScreenshotFilenameGenerator(),
) {
    private val appContext = context.applicationContext ?: context

    suspend fun save(hardwareBuffer: HardwareBuffer, colorSpace: ColorSpace?): Result<Uri> {
        var hardwareBitmap: Bitmap? = null
        var softwareBitmap: Bitmap? = null
        val resolver = appContext.contentResolver

        return try {
            withContext(Dispatchers.IO) {
                var pendingUri: Uri? = null
                try {
                    val wrapped = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                        ?: return@withContext Result.failure(
                            IllegalStateException("Failed to wrap screenshot hardware buffer")
                        )
                    hardwareBitmap = wrapped

                    val copied = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                        ?: return@withContext Result.failure(
                            IllegalStateException("Failed to copy screenshot to software bitmap")
                        )
                    softwareBitmap = copied

                    val now = System.currentTimeMillis()
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filenameGenerator.next(now))
                        put(MediaStore.Images.Media.MIME_TYPE, PNG_MIME_TYPE)
                        put(MediaStore.Images.Media.RELATIVE_PATH, SCREENSHOTS_RELATIVE_PATH)
                        put(MediaStore.Images.Media.DATE_TAKEN, now)
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }

                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext Result.failure(
                            IOException("Failed to create MediaStore entry")
                        )
                    pendingUri = uri

                    val outputStream = resolver.openOutputStream(uri)
                        ?: throw IOException("Failed to open MediaStore output stream")
                    outputStream.use { stream ->
                        if (!copied.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                            throw IOException("Failed to compress screenshot PNG")
                        }
                    }

                    val publishValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    val updatedRows = resolver.update(uri, publishValues, null, null)
                    if (updatedRows <= 0) {
                        throw IOException("Failed to publish screenshot in MediaStore")
                    }
                    pendingUri = null
                    Result.success(uri)
                } catch (ce: CancellationException) {
                    pendingUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
                    throw ce
                } catch (t: Throwable) {
                    pendingUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
                    Result.failure(t)
                }
            }
        } finally {
            softwareBitmap?.let { if (!it.isRecycled) it.recycle() }
            hardwareBitmap?.let { if (!it.isRecycled) it.recycle() }
            hardwareBuffer.close()
        }
    }

    private companion object {
        const val PNG_MIME_TYPE = "image/png"
        val SCREENSHOTS_RELATIVE_PATH =
            Environment.DIRECTORY_DCIM + File.separator + Environment.DIRECTORY_SCREENSHOTS
    }
}
