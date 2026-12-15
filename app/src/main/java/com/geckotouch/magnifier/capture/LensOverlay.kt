package com.geckotouch.magnifier.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.max

/** Floating lens surface. It is briefly hidden between capture frames to prevent feedback. */
class LensOverlay(
    context: Context,
    private val windowManager: WindowManager,
    private val params: WindowManager.LayoutParams,
    private val onMoved: (Float, Float) -> Unit,
    private val onShapeChanged: (Boolean) -> Unit
) : View(context) {
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(96, 216, 18); style = Paint.Style.STROKE; strokeWidth = dp(5f)
    }
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds = RectF()
    private var frame: Bitmap? = null
    private var circular = true
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var moved = false

    fun setFrame(bitmap: Bitmap) {
        val old = frame
        frame = bitmap
        if (old !== bitmap && old != null && !old.isRecycled) old.recycle()
        postInvalidateOnAnimation()
    }

    fun toggleShape() { circular = !circular; onShapeChanged(circular); invalidate() }

    /** Hide/show the complete window around capture frames to keep the overlay out of its own source. */
    fun setCaptureVisible(visible: Boolean) {
        visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }
    fun isCircular() = circular

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        bounds.set(0f, 0f, side, side)
        val path = Path().apply {
            if (circular) addOval(bounds, Path.Direction.CW)
            else addRoundRect(bounds, dp(22f), dp(22f), Path.Direction.CW)
        }
        val save = canvas.save()
        canvas.clipPath(path)
        frame?.let { canvas.drawBitmap(it, null, bounds, imagePaint) }
            ?: canvas.drawColor(Color.DKGRAY)
        canvas.restoreToCount(save)
        canvas.drawPath(path, border)
        // Small unobtrusive zoom/shape indicator.
        val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC202820.toInt() }
        canvas.drawRoundRect(dp(10f), height - dp(34f), dp(104f), height - dp(8f), dp(12f), dp(12f), badge)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = dp(14f); isFakeBoldText = true }
        canvas.drawText(if (circular) "GECKO · ○" else "GECKO · ▭", dp(19f), height - dp(15f), label)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX; downY = event.rawY
                startX = params.x; startY = params.y; moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downX).toInt(); val dy = (event.rawY - downY).toInt()
                if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(5f)) moved = true
                if (moved) {
                    params.x = max(0, startX + dx)
                    params.y = max(0, startY + dy)
                    try { windowManager.updateViewLayout(this, params) } catch (_: Exception) {}
                    onMoved(event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) toggleShape()
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    private fun dp(v: Float) = v * resources.displayMetrics.density
}
