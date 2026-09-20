package com.echo.yatra

import android.animation.*
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/**
 * A full-screen custom splash canvas that draws:
 *  1. A pulsing, radial particle burst (150 particles)
 *  2. Two animated arc rings that rotate in opposite directions
 *  3. A glowing centre dot that expands into the logo circle
 */
class SplashCanvasView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    // ── Timing ──────────────────────────────────────────────────────────────
    var progress: Float = 0f          // 0..1 driven from MainActivity
        set(value) { field = value; invalidate() }

    // ── Paints ──────────────────────────────────────────────────────────────
    private val bgPaint = Paint().apply { color = Color.parseColor("#F6F8FA") }

    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style  = Paint.Style.STROKE
        strokeWidth = 3f
        color  = Color.parseColor("#22EBB207")
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#EBB207")
    }

    // ── Particles ────────────────────────────────────────────────────────────
    data class Particle(
        val angle: Float,          // fixed direction
        val speed: Float,          // 0.3..1.0 (fraction of max radius)
        val size: Float,           // 3..8 dp
        val hue: Float,            // 35..55 for warm yellow-amber
        val delay: Float           // 0..0.3  normalised start delay
    )

    private val particles: List<Particle> = (0 until 120).map {
        Particle(
            angle = Random.nextFloat() * 360f,
            speed = 0.3f + Random.nextFloat() * 0.7f,
            size  = 3f + Random.nextFloat() * 6f,
            hue   = 35f + Random.nextFloat() * 20f,
            delay = Random.nextFloat() * 0.25f
        )
    }

    // ── Draw ─────────────────────────────────────────────────────────────────
    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val maxR = hypot(cx, cy) * 0.75f

        // Solid background
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // ── phase fractions ──
        // 0.00–0.20  burst: particles fly out
        // 0.20–0.70  rings rotate; particles continue to fade
        // 0.70–0.85  all settle
        // 0.85–1.00  fade-out (handled in Activity by animating alpha)

        val p = progress

        // ── 1. Radial glow behind everything ─────────────────────────────
        val glowRadius = lerp(20f, maxR * 0.9f, easeOut(clamp(p, 0f, 0.6f) / 0.6f))
        val glowAlpha  = (sin(PI * clamp(p, 0f, 0.85f) / 0.85f) * 60).toInt()
        val colors = intArrayOf(
            Color.argb(glowAlpha, 235, 178, 7),
            Color.argb(0, 235, 178, 7)
        )
        val radialShader = RadialGradient(cx, cy, glowRadius, colors, null, Shader.TileMode.CLAMP)
        glowPaint.shader = radialShader
        canvas.drawCircle(cx, cy, glowRadius, glowPaint)

        // ── 2. Particles ──────────────────────────────────────────────────
        for (particle in particles) {
            val localP = clamp((p - particle.delay) / (1f - particle.delay), 0f, 1f)
            if (localP <= 0f) continue

            val dist   = easeOut(localP) * maxR * particle.speed
            val rad    = Math.toRadians(particle.angle.toDouble())
            val px     = cx + cos(rad).toFloat() * dist
            val py     = cy + sin(rad).toFloat() * dist

            // fade in then out
            val alpha  = (sin(PI * localP) * 255).toInt().coerceIn(0, 255)
            val hsv    = floatArrayOf(particle.hue, 0.9f, 0.95f)
            particlePaint.color = Color.HSVToColor(alpha, hsv)

            canvas.drawCircle(px, py, particle.size, particlePaint)
        }

        // ── 3. Counter-rotating arc rings ────────────────────────────────
        val ringFrac = clamp((p - 0.1f) / 0.75f, 0f, 1f)
        if (ringFrac > 0f) {
            val ringAlpha = (sin(PI * ringFrac) * 180).toInt().coerceIn(0, 255)
            ringPaint.alpha = ringAlpha

            // Outer ring — clockwise
            val rOuter = lerp(20f, maxR * 0.55f, easeOut(ringFrac))
            val oval1 = RectF(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter)
            ringPaint.strokeWidth = 2f
            canvas.drawArc(oval1, p * 360f * 1.8f, 240f, false, ringPaint)

            // Middle ring — counter-clockwise, dashed effect via short arcs
            val rMid = lerp(10f, maxR * 0.35f, easeOut(ringFrac))
            val oval2 = RectF(cx - rMid, cy - rMid, cx + rMid, cy + rMid)
            ringPaint.strokeWidth = 3f
            for (i in 0 until 6) {
                canvas.drawArc(oval2, -p * 360f * 2.5f + i * 60f, 36f, false, ringPaint)
            }

            // Inner ring — pulsing
            val rInner = lerp(5f, maxR * 0.18f, easeOut(ringFrac))
            val pulse  = sin(p * PI * 8).toFloat() * 0.2f + 0.8f
            val oval3  = RectF(cx - rInner * pulse, cy - rInner * pulse,
                               cx + rInner * pulse, cy + rInner * pulse)
            ringPaint.strokeWidth = 1.5f
            canvas.drawOval(oval3, ringPaint)
        }

        // ── 4. Central glowing dot → circle (will sit behind logo) ───────
        val dotFrac   = clamp((p - 0.05f) / 0.5f, 0f, 1f)
        val dotRadius = lerp(0f, 56f, easeOutElastic(dotFrac))  // 56dp target
        dotPaint.alpha = (clamp(dotFrac, 0f, 1f) * 255).toInt()
        canvas.drawCircle(cx, cy, dotRadius, dotPaint)
    }

    // ── Maths helpers ─────────────────────────────────────────────────────
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun clamp(v: Float, lo: Float, hi: Float) = v.coerceIn(lo, hi)
    private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t)

    // Elastic overshoot for the dot expanding
    private fun easeOutElastic(t: Float): Float {
        if (t == 0f || t == 1f) return t
        val c4 = (2 * PI / 3).toFloat()
        return (2f.pow(-10f * t) * sin((t * 10f - 0.75f) * c4) + 1f)
    }
}
