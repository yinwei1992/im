package com.xxx.live.capture

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.xxx.live.api.VideoConfig
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Camera capture implementation using CameraX.
 */
class CameraCapture(
    private val context: Context,
    private val videoConfig: VideoConfig
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var isFrontFacing: Boolean = videoConfig.isFrontCamera
    private var cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var frameListener: ((VideoFrame) -> Unit)? = null
    private var currentLifecycleOwner: LifecycleOwner? = null
    private var currentPreviewView: PreviewView? = null

    // Preallocated buffers to eliminate GC churn and lag
    private var rawNv21Buffer: ByteArray? = null
    private var rotatedNv21Buffer: ByteArray? = null

    fun setFrameListener(listener: (VideoFrame) -> Unit) {
        this.frameListener = listener
    }

    fun start(lifecycleOwner: LifecycleOwner, previewView: PreviewView? = null) {
        this.currentLifecycleOwner = lifecycleOwner
        this.currentPreviewView = previewView

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cameraProvider = future.get()
                bindCamera(lifecycleOwner, previewView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) {
        val provider = cameraProvider ?: return
        provider.unbindAll()

        val cameraSelector = if (isFrontFacing) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val resolutionSelector = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
            .setResolutionStrategy(
                androidx.camera.core.resolutionselector.ResolutionStrategy(
                    Size(1280, 720),
                    androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                )
            )
            .setAspectRatioStrategy(
                androidx.camera.core.resolutionselector.AspectRatioStrategy(
                    androidx.camera.core.AspectRatio.RATIO_16_9,
                    androidx.camera.core.resolutionselector.AspectRatioStrategy.FALLBACK_RULE_AUTO
                )
            )
            .build()

        preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()

        previewView?.let {
            preview?.surfaceProvider = it.surfaceProvider
        }

        imageAnalysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()

        imageAnalysis?.setAnalyzer(cameraExecutor) { imageProxy ->
            processImageProxy(imageProxy)
        }

        try {
            if (preview != null && imageAnalysis != null) {
                provider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageAnalysis)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun processImageProxy(imageProxy: ImageProxy) {
        try {
            val width = imageProxy.width
            val height = imageProxy.height
            val requiredSize = width * height * 3 / 2

            if (rawNv21Buffer == null) {
                val yP = imageProxy.planes[0]
                val uP = imageProxy.planes[1]
                val vP = imageProxy.planes[2]
                android.util.Log.i("LiveLab_Video", "Camera Image: ${width}x${height}, rot=${imageProxy.imageInfo.rotationDegrees}, yStride=${yP.rowStride}, uStride=${uP.rowStride}, vStride=${vP.rowStride}, uPix=${uP.pixelStride}, vPix=${vP.pixelStride}")
            }

            var raw = rawNv21Buffer
            if (raw == null || raw.size != requiredSize) {
                raw = ByteArray(requiredSize)
                rawNv21Buffer = raw
            }

            yuv420ToNv21(imageProxy, raw)

            val rotation = imageProxy.imageInfo.rotationDegrees
            val (rotatedWidth, rotatedHeight) = if (rotation == 90 || rotation == 270) {
                Pair(height, width)
            } else {
                Pair(width, height)
            }

            var rotated = rotatedNv21Buffer
            if (rotated == null || rotated.size != requiredSize) {
                rotated = ByteArray(requiredSize)
                rotatedNv21Buffer = rotated
            }

            val finalData = if (rotation == 0) {
                raw
            } else {
                rotateNV21(raw, rotated, width, height, rotation)
                rotated
            }

            val byteBuffer = ByteBuffer.wrap(finalData)
            val timestampUs = System.nanoTime() / 1000
            val frame = VideoFrame(
                timestampUs = timestampUs,
                data = byteBuffer,
                width = rotatedWidth,
                height = rotatedHeight,
                rotation = 0,
                pixelFormat = VideoFrame.PixelFormat.NV21
            )
            frameListener?.invoke(frame)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            imageProxy.close()
        }
    }

    private fun rotateNV21(src: ByteArray, dst: ByteArray, width: Int, height: Int, rotation: Int) {
        val size = width * height
        when (rotation) {
            90 -> {
                var k = 0
                for (i in 0 until width) {
                    for (j in height - 1 downTo 0) {
                        dst[k++] = src[j * width + i]
                    }
                }
                val uvHeight = height / 2
                for (i in 0 until width step 2) {
                    for (j in uvHeight - 1 downTo 0) {
                        val srcIndex = size + j * width + i
                        dst[k++] = src[srcIndex]     // V
                        dst[k++] = src[srcIndex + 1] // U
                    }
                }
            }
            180 -> {
                var k = 0
                for (i in size - 1 downTo 0) {
                    dst[k++] = src[i]
                }
                for (i in src.size - 1 downTo size step 2) {
                    dst[k++] = src[i - 1] // V
                    dst[k++] = src[i]     // U
                }
            }
            270 -> {
                var k = 0
                for (i in width - 1 downTo 0) {
                    for (j in 0 until height) {
                        dst[k++] = src[j * width + i]
                    }
                }
                val uvHeight = height / 2
                for (i in width - 2 downTo 0 step 2) {
                    for (j in 0 until uvHeight) {
                        val srcIndex = size + j * width + i
                        dst[k++] = src[srcIndex]     // V
                        dst[k++] = src[srcIndex + 1] // U
                    }
                }
            }
        }
    }

    private fun yuv420ToNv21(image: ImageProxy, outNv21: ByteArray) {
        val width = image.width
        val height = image.height
        val ySize = width * height

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride

        var pos = 0
        for (row in 0 until height) {
            yBuffer.position(row * yRowStride)
            yBuffer.get(outNv21, pos, width)
            pos += width
        }

        val uvRowStride = vPlane.rowStride
        val uvPixelStride = vPlane.pixelStride
        val uvWidth = width / 2
        val uvHeight = height / 2

        for (row in 0 until uvHeight) {
            for (col in 0 until uvWidth) {
                val vIndex = row * uvRowStride + col * uvPixelStride
                val uIndex = row * uPlane.rowStride + col * uPlane.pixelStride

                outNv21[pos++] = vBuffer.get(vIndex)
                outNv21[pos++] = uBuffer.get(uIndex)
            }
        }
    }

    fun switchCamera() {
        isFrontFacing = !isFrontFacing
        val owner = currentLifecycleOwner
        if (owner != null) {
            bindCamera(owner, currentPreviewView)
        }
    }

    fun stop() {
        cameraProvider?.unbindAll()
    }

    fun release() {
        stop()
        frameListener = null
        cameraExecutor.shutdown()
    }
}
