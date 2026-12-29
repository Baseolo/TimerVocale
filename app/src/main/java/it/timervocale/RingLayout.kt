package it.timervocale

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import android.os.SystemClock
import android.util.AttributeSet
import android.widget.FrameLayout

/** Negli ultimi secondi il countdown diventa corallo. */
const val LAST_SECONDS = 10

/** Riquadro quadrato con un anello colorato che si svuota durante il countdown. */
class RingLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private val stroke = 14 * resources.displayMetrics.density
    private val track = paint().apply { color = context.getColor(R.color.ring_track) }
    private val full = paint()
    private val last = paint().apply { color = context.getColor(R.color.coral) }
    private var end = 0L
    private var total = 0L

    init { setWillNotDraw(false) }

    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
    }

    fun start(endMs: Long, totalMs: Long) {
        end = endMs
        total = totalMs
        invalidate()
    }

    fun stop() {
        total = 0
        invalidate()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val side = minOf(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
        val square = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
        super.onMeasure(square, square)
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        val c = context
        full.shader = SweepGradient(
            w / 2f, h / 2f,
            intArrayOf(
                c.getColor(R.color.cyan), c.getColor(R.color.violet),
                c.getColor(R.color.pink), c.getColor(R.color.cyan),
            ),
            null,
        ).apply { setLocalMatrix(Matrix().apply { setRotate(-90f, w / 2f, h / 2f) }) }
    }

    override fun onDraw(canvas: Canvas) {
        val inset = stroke
        val right = width - inset
        val bottom = height - inset
        val left = end - SystemClock.elapsedRealtime()
        if (total <= 0 || left <= 0) {
            // a riposo l'anello è intero ma tenue
            full.alpha = 90
            canvas.drawArc(inset, inset, right, bottom, 0f, 360f, false, full)
            return
        }
        canvas.drawArc(inset, inset, right, bottom, 0f, 360f, false, track)
        full.alpha = 255
        val paint = if (left <= LAST_SECONDS * 1000L) last else full
        canvas.drawArc(inset, inset, right, bottom, -90f, 360f * left / total, false, paint)
        postInvalidateDelayed(33)
    }
}
