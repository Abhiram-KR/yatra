package com.echo.yatra

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.*

/**
 * SpotAiOrbView — animated glowing plasma orb.
 *
 * Supports two distinct aesthetic states:
 *  • ONLINE MODE (Green/Teal): Deep teal background, electric aqua and mint green plasma arcs.
 *  • OFFLINE MODE (Electric Blue): Deep cosmic sapphire background, electric cyan and royal blue plasma arcs.
 *
 * Includes:
 *  • Smooth color morphing interpolation between Online and Offline modes.
 *  • Dynamic charging orbital ring rendered during a 3-second long-press hold.
 *  • Shockwave particle burst animation when switching modes.
 */
class SpotAiOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    // ── time-based animation state ──────────────────────────────────────────
    private var tick = 0f           // advances every frame (~16 ms)

    // ── mode transition state ───────────────────────────────────────────────
    // 0.0f = Online (Green/Teal), 1.0f = Offline (Electric Blue)
    var isOfflineMode: Boolean = false
        private set
    private var modeProgress = 0f
    private var modeAnimator: ValueAnimator? = null

    // ── hold-to-switch charging state (0.0f to 1.0f) ────────────────────────
    private var holdProgress = 0f
    private val chargePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    // ── switch burst / shockwave state ──────────────────────────────────────
    private var burstProgress = 1.0f
    private val burstPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    // ── paints ──────────────────────────────────────────────────────────────
    private val bgPaint       = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc1Paint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc2Paint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc3Paint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint     = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trailPaint    = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // sweep rect reused every frame
    private val sweepRect = RectF()

    // particle positions (fixed polar coords, animated alpha/radius twinkle)
    private val particleCount = 18
    private val particleAngle = FloatArray(particleCount) { it * (360f / particleCount) + it * 7f }
    private val particleRadRatio = FloatArray(particleCount) {
        0.55f + (it % 3) * 0.12f   // three orbital shells
    }

    init {
        arc1Paint.style = Paint.Style.STROKE
        arc1Paint.strokeCap = Paint.Cap.ROUND

        arc2Paint.style = Paint.Style.STROKE
        arc2Paint.strokeCap = Paint.Cap.ROUND

        arc3Paint.style = Paint.Style.STROKE
        arc3Paint.strokeCap = Paint.Cap.ROUND

        haloPaint.style = Paint.Style.STROKE
        haloPaint.strokeCap = Paint.Cap.ROUND

        trailPaint.style = Paint.Style.STROKE
        trailPaint.strokeCap = Paint.Cap.ROUND

        particlePaint.style = Paint.Style.FILL
    }

    /**
     * Sets the mode with optional smooth color transition.
     */
    fun setOfflineMode(offline: Boolean, animated: Boolean = true) {
        if (isOfflineMode == offline && modeProgress == (if (offline) 1f else 0f)) return
        isOfflineMode = offline
        val target = if (offline) 1f else 0f

        modeAnimator?.cancel()
        if (animated) {
            modeAnimator = ValueAnimator.ofFloat(modeProgress, target).apply {
                duration = 500
                addUpdateListener {
                    modeProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            modeProgress = target
            invalidate()
        }
    }

    /**
     * Updates hold progress (0f..1f) while user presses and holds for 3 seconds.
     */
    fun setHoldProgress(progress: Float) {
        holdProgress = progress.coerceIn(0f, 1f)
        invalidate()
    }

    /**
     * Triggers a cool burst and shockwave switch animation.
     */
    fun triggerSwitchBurst(toOffline: Boolean) {
        setOfflineMode(toOffline, animated = true)

        // Scale pop with overshoot
        animate()
            .scaleX(1.32f)
            .scaleY(1.32f)
            .setDuration(220)
            .setInterpolator(OvershootInterpolator(2.5f))
            .withEndAction {
                animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(280)
                    .start()
            }
            .start()

        // Canvas shockwave pulse
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 550
            addUpdateListener {
                burstProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    // ── draw ─────────────────────────────────────────────────────────────────
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        tick += 0.018f          // ~60 fps feels good

        val cx = width  / 2f
        val cy = height / 2f
        val r  = min(cx, cy) * 0.82f   // base orb radius

        // Interpolate colors based on modeProgress (0f = Green/Teal, 1f = Electric Blue)
        val p = modeProgress

        // ── 1. Deep sphere background ────────────────────────────────────────
        val bgCenter = lerpColor(Color.parseColor("#0D2B2B"), Color.parseColor("#0A192F"), p)
        val bgMid    = lerpColor(Color.parseColor("#061818"), Color.parseColor("#05101E"), p)
        val bgOuter  = lerpColor(Color.parseColor("#030D0D"), Color.parseColor("#020813"), p)

        bgPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(bgCenter, bgMid, bgOuter),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, bgPaint)

        // ── 2. Mid glow aura ─────────────────────────────────────────────────
        val glowPulse = 0.82f + 0.18f * sin(tick * 1.3f)
        val glowInner = lerpColor(Color.parseColor("#8000E5CC"), Color.parseColor("#802979FF"), p)
        val glowOuter = lerpColor(Color.parseColor("#5000BCD4"), Color.parseColor("#5000D2FF"), p)

        glowPaint.shader = RadialGradient(
            cx, cy, r * glowPulse,
            intArrayOf(glowInner, glowOuter, Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * glowPulse, glowPaint)

        // clip everything inside the sphere boundary
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })

        // ── 3. Luminous trail (rotates slowly) ────────────────────────────────
        val trailAngle = tick * 28f
        trailPaint.strokeWidth = r * 0.38f
        val trailC1 = lerpColor(Color.parseColor("#6000E5CC"), Color.parseColor("#600077B6"), p)
        val trailC2 = lerpColor(Color.parseColor("#8069F0AE"), Color.parseColor("#9000B4D8"), p)
        val trailC3 = lerpColor(Color.parseColor("#5000BCD4"), Color.parseColor("#802979FF"), p)

        trailPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, trailC1, trailC2, trailC3, Color.TRANSPARENT),
            null
        )
        sweepRect.set(cx - r * 0.62f, cy - r * 0.62f, cx + r * 0.62f, cy + r * 0.62f)
        canvas.rotate(trailAngle, cx, cy)
        canvas.drawArc(sweepRect, 0f, 270f, false, trailPaint)
        canvas.rotate(-trailAngle, cx, cy)

        // ── 4. Arc 1 — fast inner ring ───────────────────────────────────────
        val a1Angle = tick * 68f
        val a1Sweep = 160f + 60f * sin(tick * 0.9f)
        arc1Paint.strokeWidth = r * 0.065f
        val a1Color = lerpColor(Color.parseColor("#FF00FFEA"), Color.parseColor("#FF00D2FF"), p)
        arc1Paint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, a1Color, Color.TRANSPARENT),
            null
        )
        sweepRect.set(cx - r * 0.48f, cy - r * 0.48f, cx + r * 0.48f, cy + r * 0.48f)
        canvas.rotate(a1Angle, cx, cy)
        canvas.drawArc(sweepRect, 0f, a1Sweep, false, arc1Paint)
        canvas.rotate(-a1Angle, cx, cy)

        // ── 5. Arc 2 — medium ring, opposite direction ───────────────────────
        val a2Angle = -(tick * 44f)
        val a2Sweep = 120f + 80f * sin(tick * 1.4f + 1f)
        arc2Paint.strokeWidth = r * 0.055f
        val a2C1 = lerpColor(Color.parseColor("#FF69F0AE"), Color.parseColor("#FF2979FF"), p)
        val a2C2 = lerpColor(Color.parseColor("#FFB9F6CA"), Color.parseColor("#FF82B1FF"), p)
        arc2Paint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, a2C1, a2C2, Color.TRANSPARENT),
            null
        )
        sweepRect.set(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f)
        canvas.rotate(a2Angle, cx, cy)
        canvas.drawArc(sweepRect, 0f, a2Sweep, false, arc2Paint)
        canvas.rotate(-a2Angle, cx, cy)

        // ── 6. Arc 3 — shimmer outer ring ────────────────────────────────────
        val a3Angle = tick * 26f + 45f
        val a3Sweep = 80f + 100f * sin(tick * 0.7f + 2.5f)
        arc3Paint.strokeWidth = r * 0.04f
        val a3C1 = lerpColor(Color.parseColor("#C0E0FFFF"), Color.parseColor("#D0E8FF"), p)
        val a3C2 = lerpColor(Color.parseColor("#FF80DEEA"), Color.parseColor("#8064B5F6"), p)
        arc3Paint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, a3C1, a3C2, Color.TRANSPARENT),
            null
        )
        sweepRect.set(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f)
        canvas.rotate(a3Angle, cx, cy)
        canvas.drawArc(sweepRect, 0f, a3Sweep, false, arc3Paint)
        canvas.rotate(-a3Angle, cx, cy)

        // ── 7. Twinkling particles ───────────────────────────────────────────
        for (i in 0 until particleCount) {
            val angle = Math.toRadians((particleAngle[i] + tick * 20f * (if (i % 2 == 0) 1 else -1)).toDouble())
            val pr = r * particleRadRatio[i]
            val px = cx + pr * cos(angle).toFloat()
            val py = cy + pr * sin(angle).toFloat()
            val alpha = (180f + 75f * sin(tick * 3.1f + i * 0.9f)).toInt().coerceIn(60, 255)
            val pSize = r * (0.018f + 0.014f * sin(tick * 2.5f + i))

            val colorGreen = when (i % 3) {
                0    -> Color.parseColor("#A0FFEE")
                1    -> Color.parseColor("#B0FFD0")
                else -> Color.parseColor("#D0FFFF")
            }
            val colorBlue = when (i % 3) {
                0    -> Color.parseColor("#90CAF9")
                1    -> Color.parseColor("#82B1FF")
                else -> Color.parseColor("#E3F2FD")
            }

            particlePaint.color = lerpColor(colorGreen, colorBlue, p)
            particlePaint.alpha = alpha
            canvas.drawCircle(px, py, pSize, particlePaint)
        }

        canvas.restore()    // un-clip

        // ── 8. Outer halo — pulsing ring ──────────────────────────────────────
        val haloPulse = 0.92f + 0.08f * sin(tick * 1.8f)
        haloPaint.strokeWidth = r * 0.045f
        val haloC1 = lerpColor(Color.parseColor("#7000E5CC"), Color.parseColor("#802979FF"), p)
        val haloC2 = lerpColor(Color.parseColor("#9069F0AE"), Color.parseColor("#9000D2FF"), p)
        val haloC3 = lerpColor(Color.parseColor("#7000BCD4"), Color.parseColor("#801E88E5"), p)

        haloPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, haloC1, haloC2, haloC3, Color.TRANSPARENT),
            null
        )
        canvas.rotate(tick * 18f, cx, cy)
        canvas.drawCircle(cx, cy, r * haloPulse * 1.06f, haloPaint)
        canvas.rotate(-tick * 18f, cx, cy)

        // ── 9. Bright inner core — lens flare ─────────────────────────────────
        val corePulse = 0.78f + 0.22f * sin(tick * 2.2f)
        val coreFade = lerpColor(Color.parseColor("#8000E5CC"), Color.parseColor("#802979FF"), p)
        corePaint.shader = RadialGradient(
            cx - r * 0.12f, cy - r * 0.12f,
            r * 0.35f * corePulse,
            intArrayOf(
                Color.parseColor("#FFFFFFFF"),
                Color.parseColor("#C0EFFFFF"),
                coreFade,
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.25f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.45f, corePaint)

        // ── 10. 3-Second Hold Charging Arc Ring ───────────────────────────────
        if (holdProgress > 0f) {
            chargePaint.strokeWidth = r * 0.08f
            val chargeColor = if (isOfflineMode) Color.parseColor("#00E5CC") else Color.parseColor("#2979FF")
            chargePaint.color = chargeColor
            val chargeRect = RectF(cx - r * 1.14f, cy - r * 1.14f, cx + r * 1.14f, cy + r * 1.14f)
            val sweep = holdProgress * 360f
            canvas.drawArc(chargeRect, -90f, sweep, false, chargePaint)
        }

        // ── 11. Shockwave Switch Burst ────────────────────────────────────────
        if (burstProgress < 1.0f) {
            val burstRadius = r * (1.0f + burstProgress * 0.6f)
            val burstAlpha = ((1.0f - burstProgress) * 255).toInt().coerceIn(0, 255)
            burstPaint.strokeWidth = r * 0.08f * (1.0f - burstProgress)
            burstPaint.color = if (isOfflineMode) Color.parseColor("#2979FF") else Color.parseColor("#00E5CC")
            burstPaint.alpha = burstAlpha
            canvas.drawCircle(cx, cy, burstRadius, burstPaint)
        }

        // request next frame immediately for silky 60 fps
        invalidate()
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val clampedT = t.coerceIn(0f, 1f)
        val a = (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * clampedT).toInt()
        val r = (Color.red(c1)   + (Color.red(c2)   - Color.red(c1))   * clampedT).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * clampedT).toInt()
        val b = (Color.blue(c1)  + (Color.blue(c2)  - Color.blue(c1))  * clampedT).toInt()
        return Color.argb(a, r, g, b)
    }
}
