package com.hcode91.stableandroid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.min

/**
 * Interactive pinch-to-zoom, pan, and double-tap zoom image viewer for full-screen output preview.
 */
class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var bitmap: Bitmap? = null
        set(value) {
            field = value
            updateMatrix()
        }

    private val matrix = Matrix()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var userScale = 1f
    private var panX = 0f
    private var panY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val old = userScale
                userScale = (userScale * d.scaleFactor).coerceIn(1f, 10f)
                val f = userScale / old
                panX = d.focusX - (d.focusX - panX) * f
                panY = d.focusY - (d.focusY - panY) * f
                updateMatrix()
                return true
            }
        })

    private val gestureDetector = GestureDetector(context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (userScale > 1.2f) {
                    resetZoom()
                } else {
                    val target = 2.5f
                    val f = target / userScale
                    userScale = target
                    panX = e.x - (e.x - panX) * f
                    panY = e.y - (e.y - panY) * f
                    updateMatrix()
                }
                return true
            }
        })

    fun resetZoom() {
        userScale = 1f
        panX = 0f
        panY = 0f
        updateMatrix()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrix()
    }

    private fun updateMatrix() {
        val bmp = bitmap
        matrix.reset()
        if (bmp != null && width > 0 && height > 0) {
            val fit = min(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
            val dx = (width - bmp.width * fit) / 2f
            val dy = (height - bmp.height * fit) / 2f
            matrix.postScale(fit, fit)
            matrix.postTranslate(dx, dy)
            matrix.postScale(userScale, userScale)
            matrix.postTranslate(panX, panY)
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1 && !scaleDetector.isInProgress && userScale > 1.01f) {
                    panX += event.x - lastX
                    panY += event.y - lastY
                    lastX = event.x
                    lastY = event.y
                    updateMatrix()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        canvas.drawBitmap(bmp, matrix, paint)
    }
}
