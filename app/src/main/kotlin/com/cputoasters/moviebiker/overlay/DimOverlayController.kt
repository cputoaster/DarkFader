package com.cputoasters.moviebiker.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.cputoasters.moviebiker.model.DimmingState
import com.cputoasters.moviebiker.model.PulseZoneConfig
import com.cputoasters.moviebiker.model.PulseZoneStatus
import kotlin.math.abs

class DimOverlayController(context: Context) {

    private val appContext = context.applicationContext
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayRoot: FrameLayout? = null
    private var scrimView: View? = null
    private var cueContainer: LinearLayout? = null
    private var cueText: TextView? = null
    private var stopHintText: TextView? = null

    private var isAttached = false
    private var currentAlpha = 0f
    private var targetDarkness = 0f
    private var animator: ValueAnimator? = null

    fun update(
        dimmingState: DimmingState,
        bpm: Int?,
        config: PulseZoneConfig,
    ) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyUpdate(dimmingState, bpm, config)
        } else {
            mainHandler.post { applyUpdate(dimmingState, bpm, config) }
        }
    }

    fun hideAndDetach() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            detachImmediately()
        } else {
            mainHandler.post { detachImmediately() }
        }
    }

    private fun applyUpdate(
        dimmingState: DimmingState,
        bpm: Int?,
        config: PulseZoneConfig,
    ) {
        val clampedTarget = dimmingState.darkness.coerceIn(0f, 1f)
        targetDarkness = clampedTarget

        if (clampedTarget <= DETACH_THRESHOLD) {
            updateCueViews(dimmingState, bpm, config, clampedTarget)
            if (isAttached) {
                animateScrimTo(0f, detachWhenDone = true)
            }
            return
        }

        if (!Settings.canDrawOverlays(appContext)) {
            detachImmediately()
            return
        }

        ensureViewsCreated()
        if (!isAttached) {
            if (!attachOverlay()) return
        }

        updateCueViews(dimmingState, bpm, config, clampedTarget)
        if (abs(currentAlpha - clampedTarget) > 0.005f || animator == null) {
            animateScrimTo(clampedTarget, detachWhenDone = false)
        }
    }

    private fun updateCueViews(
        dimmingState: DimmingState,
        bpm: Int?,
        config: PulseZoneConfig,
        darkness: Float,
    ) {
        val container = cueContainer ?: return
        val cue = cueText ?: return
        val hint = stopHintText ?: return

        val shouldShowCue = config.showOverlayCue &&
            darkness >= 0.15f &&
            bpm != null &&
            (dimmingState.status == PulseZoneStatus.BELOW_RANGE ||
                dimmingState.status == PulseZoneStatus.ABOVE_RANGE)

        if (!shouldShowCue) {
            container.visibility = View.GONE
            return
        }

        container.visibility = View.VISIBLE
        if (dimmingState.status == PulseZoneStatus.BELOW_RANGE) {
            cue.text = "$bpm bpm · Pedal faster (target ${config.lowerBpm}–${config.upperBpm})"
            cue.setTextColor(Color.argb(185, 245, 158, 11)) // muted amber
        } else {
            cue.text = "$bpm bpm · Ease off (target ${config.lowerBpm}–${config.upperBpm})"
            cue.setTextColor(Color.argb(185, 56, 189, 248)) // muted sky blue
        }

        hint.visibility = if (darkness >= 0.85f) View.VISIBLE else View.GONE
    }

    private fun animateScrimTo(target: Float, detachWhenDone: Boolean) {
        val scrim = scrimView ?: return
        animator?.cancel()

        val start = currentAlpha
        if (abs(start - target) <= 0.001f) {
            currentAlpha = target
            scrim.alpha = target
            if (detachWhenDone) {
                detachOverlay()
            }
            return
        }

        val valueAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = ANIMATION_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                currentAlpha = v
                scrim.alpha = v
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled && detachWhenDone && targetDarkness <= DETACH_THRESHOLD) {
                        detachOverlay()
                    }
                    if (animator === this@apply) {
                        animator = null
                    }
                }
            })
        }
        animator = valueAnimator
        valueAnimator.start()
    }

    private fun ensureViewsCreated() {
        if (overlayRoot != null) return

        val root = FrameLayout(appContext).apply {
            setBackgroundColor(Color.TRANSPARENT)
            alpha = 1f
        }

        val scrim = View(appContext).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
        }
        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val density = appContext.resources.displayMetrics.density
        val padHorizontal = (24 * density).toInt()
        val padTop = (40 * density).toInt()

        val container = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padHorizontal, padTop, padHorizontal, 0)
            visibility = View.GONE
        }

        val cue = TextView(appContext).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(Color.argb(180, 245, 158, 11))
            setShadowLayer(8f, 0f, 2f, Color.argb(180, 0, 0, 0))
        }
        container.addView(
            cue,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        val hint = TextView(appContext).apply {
            text = "Pull down notification to stop"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setTextColor(Color.argb(115, 226, 232, 240))
            setPadding(0, (8 * density).toInt(), 0, 0)
            visibility = View.GONE
        }
        container.addView(
            hint,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        root.addView(
            container,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ),
        )

        overlayRoot = root
        scrimView = scrim
        cueContainer = container
        cueText = cue
        stopHintText = hint
    }

    private fun attachOverlay(): Boolean {
        val root = overlayRoot ?: return false
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            gravity = Gravity.TOP or Gravity.START
        }

        return try {
            windowManager.addView(root, params)
            isAttached = true
            true
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "Cannot attach overlay window (BadToken)", e)
            isAttached = false
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot attach overlay window (SecurityException)", e)
            isAttached = false
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Cannot attach overlay window (IllegalArgument)", e)
            isAttached = false
            false
        }
    }

    private fun detachOverlay() {
        val root = overlayRoot ?: run {
            isAttached = false
            return
        }
        if (!isAttached) return
        try {
            windowManager.removeView(root)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Overlay view already detached", e)
        } catch (e: Exception) {
            Log.w(TAG, "Error detaching overlay view", e)
        } finally {
            isAttached = false
            currentAlpha = 0f
            scrimView?.alpha = 0f
            cueContainer?.visibility = View.GONE
        }
    }

    private fun detachImmediately() {
        animator?.cancel()
        animator = null
        targetDarkness = 0f
        detachOverlay()
    }

    companion object {
        private const val TAG = "DimOverlayController"
        private const val ANIMATION_DURATION_MS = 350L
        private const val DETACH_THRESHOLD = 0.001f
    }
}
