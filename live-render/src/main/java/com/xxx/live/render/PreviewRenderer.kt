package com.xxx.live.render

import android.view.Surface
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner

/**
 * Interface defining preview rendering behavior.
 */
interface PreviewRenderer {
    fun attachPreview(previewView: PreviewView)
    fun getSurface(): Surface?
    fun release()
}

/**
 * Standard implementation of PreviewRenderer for CameraX PreviewView.
 */
class CameraPreviewRenderer : PreviewRenderer {
    private var previewView: PreviewView? = null

    override fun attachPreview(previewView: PreviewView) {
        this.previewView = previewView
        previewView.implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
    }

    override fun getSurface(): Surface? {
        return null // Provided directly via PreviewView surface provider
    }

    override fun release() {
        previewView = null
    }
}
