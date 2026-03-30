package com.clothcam.feature.display

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.widget.TextView

class ExternalDisplayController(
    private val context: Context
) {
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private var presentation: ClothCamPresentation? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            refreshPresentation()
        }

        override fun onDisplayRemoved(displayId: Int) {
            refreshPresentation()
        }

        override fun onDisplayChanged(displayId: Int) {
            refreshPresentation()
        }
    }

    fun start() {
        displayManager.registerDisplayListener(displayListener, null)
        refreshPresentation()
    }

    fun stop() {
        displayManager.unregisterDisplayListener(displayListener)
        presentation?.dismiss()
        presentation = null
    }

    fun updateStatus(text: String) {
        presentation?.updateStatus(text)
    }

    private fun refreshPresentation() {
        val displays = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        val target = displays.firstOrNull()
        if (target == null) {
            presentation?.dismiss()
            presentation = null
            return
        }
        if (presentation?.display?.displayId == target.displayId) {
            return
        }
        presentation?.dismiss()
        presentation = ClothCamPresentation(context, target).also { it.show() }
    }
}

private class ClothCamPresentation(
    context: Context,
    display: Display
) : Presentation(context, display) {
    private lateinit var textView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        textView = TextView(context).apply {
            text = "ClothCam Monitor Ready"
            textSize = 24f
        }
        setContentView(textView)
    }

    fun updateStatus(status: String) {
        textView.text = status
    }
}
