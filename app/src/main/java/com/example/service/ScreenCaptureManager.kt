package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.example.core.CoordinateMapper
import java.io.ByteArrayOutputStream

private const val TAG = "ScreenCaptureManager"
private const val MAX_FRAME_SIDE_PX = 1024
private const val JPEG_QUALITY = 65

data class CapturedFrame(
    val bitmap: Bitmap,
    val jpegSizeBytes: Int,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
)

/**
 * In-memory MediaProjection frame capturer. Never writes screenshots to disk.
 */
class ScreenCaptureManager(private val context: Context) {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var latestFrame: CapturedFrame? = null

    val isActive: Boolean
        get() = mediaProjection != null && virtualDisplay != null

    fun start(resultCode: Int, data: Intent, onStopped: () -> Unit) {
        stop()
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return
        val projection = mgr.getMediaProjection(resultCode, data) ?: return
        mediaProjection = projection

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                Log.d(TAG, "MediaProjection stopped by system or user")
                stop()
                onStopped()
            }
        }, mainHandler)

        val (width, height, density) = readDisplayMetrics()
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ imgReader ->
            val image = try {
                imgReader.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val fullBitmap = Bitmap.createBitmap(
                    image.width + rowPadding / pixelStride,
                    image.height,
                    Bitmap.Config.ARGB_8888
                )
                fullBitmap.copyPixelsFromBuffer(buffer)

                val cropped = if (rowPadding > 0) {
                    Bitmap.createBitmap(fullBitmap, 0, 0, image.width, image.height).also {
                        fullBitmap.recycle()
                    }
                } else {
                    fullBitmap
                }

                val (scaledW, scaledH) = CoordinateMapper.computeScaledSize(
                    cropped.width,
                    cropped.height,
                    MAX_FRAME_SIDE_PX
                )
                val scaled = if (scaledW != cropped.width || scaledH != cropped.height) {
                    Bitmap.createScaledBitmap(cropped, scaledW, scaledH, true).also {
                        cropped.recycle()
                    }
                } else {
                    cropped
                }

                val jpegBytes = ByteArrayOutputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    out.size()
                }

                latestFrame = CapturedFrame(
                    bitmap = scaled,
                    jpegSizeBytes = jpegBytes,
                    screenWidthPx = width,
                    screenHeightPx = height,
                )
            } catch (e: Exception) {
                Log.w(TAG, "Frame capture conversion error", e)
            } finally {
                image.close()
            }
        }, mainHandler)

        virtualDisplay = projection.createVirtualDisplay(
            "SkyDiveScreenStream",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )
        Log.d(TAG, "MediaProjection virtual display started (${width}x$height @ ${density}dpi)")
    }

    fun getLatestFrame(): CapturedFrame? = latestFrame

    fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        return Triple(
            dm.widthPixels.coerceAtLeast(1),
            dm.heightPixels.coerceAtLeast(1),
            dm.densityDpi.coerceAtLeast(160),
        )
    }

    fun stop() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        latestFrame = null
    }
}
