package com.mineradio.mobile.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector

@SuppressLint("ViewConstructor")
class MineradioGLSurfaceView(
    context: Context,
    val renderer: MineradioRenderer
) : GLSurfaceView(context) {

    private var lastX = 0f
    private var lastY = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.addZoomDelta(detector.scaleFactor)
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val wx = ((e.x / width.coerceAtLeast(1)) - 0.5f) * 4.4f
                val wy = (0.5f - (e.y / height.coerceAtLeast(1))) * 4.4f
                renderer.triggerRipple(wx, wy, renderer.fxSettings.rippleStrength)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                renderer.resetCamera()
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        if (!scaleDetector.isInProgress) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    renderer.addOrbitDelta(-dx * 0.006f, dy * 0.005f)
                    lastX = event.x
                    lastY = event.y
                }
            }
        }
        return true
    }
}
