package com.gideon.bridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat

class GideonOverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "gideon_overlay"
        const val NOTIFICATION_ID = 3001

        // Bubble sizes — small/idle vs expanded/active. Kept as
        // constants rather than magic numbers scattered through the
        // resize math below.
        private const val SMALL_SIZE_DP = 56
        private const val EXPANDED_SIZE_DP = 180

        // Reference to the running instance so external callers (the
        // ambient trigger sources, and now WakeWordService) can ask
        // the bubble to react without needing a bound service
        // connection for something this simple.
        private var instance: GideonOverlayService? = null

        fun start(context: Context) {
            val intent = Intent(context, GideonOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GideonOverlayService::class.java))
        }

        /**
         * Makes the floating bubble visibly react, a quick scale pulse,
         * so ambient events (screen on, a notification, an app switch)
         * have somewhere to show up even when the user isn't looking at
         * the chat screen. Safe to call even if the overlay isn't
         * currently showing, it's just a no-op then.
         */
        fun pulse() {
            instance?.playPulseAnimation()
        }

        /**
         * Called from WakeWordService whenever the voice state changes.
         * Grows the bubble to full size, showing the real orb state
         * (listening/thinking/speaking) via the same CoreState enum
         * used everywhere else in the app — no separate glow effect
         * invented here, GideonCoreView already does that.
         *
         * Deliberately checks MainActivity.isInForeground itself,
         * rather than trusting every call site to remember to check —
         * if the person is looking at the in-app orb already, a second
         * full-size floating one over it would just be redundant.
         * Safe to call even if the overlay service isn't running.
         */
        fun showVoiceState(state: CoreState) {
            if (MainActivity.isInForeground) return
            instance?.expand(state)
        }

        /** Called when a voice session ends — shrinks back to idle. */
        fun hideVoiceState() {
            instance?.collapse()
        }

        /**
         * Feeds live mic RMS into the bubble's orb — makes it actually
         * react to voice volume while listening, not just switch colors
         * on state change. GideonCoreView.audioLevel already decays on
         * its own each frame, so this is safe to call on every single
         * audio chunk with no throttling needed on this end. Silent
         * no-op if the overlay isn't running or nothing's expanded —
         * feeding a collapsed idle bubble is harmless either way, so
         * no isExpanded gate here; GideonCoreView handles both sizes.
         */
        fun updateAudioLevel(level: Float) {
            instance?.coreView?.audioLevel = level
        }
    }

    private var windowManager: WindowManager? = null
    private var overlayContainer: FrameLayout? = null
    private var coreView: GideonCoreView? = null
    private var params: WindowManager.LayoutParams? = null
    private var isExpanded = false
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var screenStateReceiver: ScreenStateReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        try {
            screenStateReceiver = ScreenStateReceiver()
            registerReceiver(screenStateReceiver, ScreenStateReceiver.intentFilter())
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (android.provider.Settings.canDrawOverlays(this)) {
                createOverlayBubble()
            }
        } else {
            createOverlayBubble()
        }
    }

    private fun createOverlayBubble() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        // Renamed from `layoutParams` — that name collided with
        // View.layoutParams inside the .apply{} blocks below, causing
        // Kotlin to shadow-resolve their assignments back to THIS
        // outer val instead of the FrameLayout/GideonCoreView's own
        // property (a val, so illegal to reassign — that's the actual
        // compile error this was).
        val windowParams = WindowManager.LayoutParams(
            SMALL_SIZE_DP.dp,
            SMALL_SIZE_DP.dp,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 300
        }
        params = windowParams

        val container = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(SMALL_SIZE_DP.dp, SMALL_SIZE_DP.dp)
        }

        // The real orb, not a static icon — same GideonCoreView used
        // in-app and in the workspace UI, so the floating bubble can
        // actually reflect listening/thinking/speaking state instead
        // of just sitting there as a fixed logo.
        val orb = GideonCoreView(this).apply {
            layoutParams = FrameLayout.LayoutParams(SMALL_SIZE_DP.dp, SMALL_SIZE_DP.dp)
            state = CoreState.DORMANT
            elevation = 8f.dp
        }
        coreView = orb

        container.addView(orb)
        overlayContainer = container

        container.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = windowParams.x
                    initialY = windowParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    windowParams.x = initialX + (event.rawX - initialTouchX).toInt()
                    windowParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager?.updateViewLayout(container, windowParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    // if barely moved, treat as tap
                    // bug fix: was missing abs() — dragging left/up gave
                    // negative dx/dy, which always passed "< 10" no
                    // matter how far the drag actually went
                    if (kotlin.math.abs(dx) < 10 && kotlin.math.abs(dy) < 10) {
                        onBubbleTapped()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(container, windowParams)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun onBubbleTapped() {
        // open main app
        try {
            val intent = packageManager
                .getLaunchIntentForPackage(packageName)
                ?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            intent?.let { startActivity(it) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Grows the bubble from its small idle size to the full orb size,
     * keeping the SAME center point rather than growing off in one
     * direction — resizing the actual WindowManager touch bounds
     * immediately, then animating the view's scale from small→full so
     * it visually grows into that space smoothly instead of a
     * WindowManager per-frame resize (janky, expensive).
     */
    private fun expand(state: CoreState) {
        val cv = coreView ?: return
        val p = params ?: return
        val container = overlayContainer ?: return

        if (isExpanded) {
            cv.state = state
            return
        }
        isExpanded = true

        val delta = (EXPANDED_SIZE_DP.dp - SMALL_SIZE_DP.dp) / 2
        p.x -= delta
        p.y -= delta
        p.width = EXPANDED_SIZE_DP.dp
        p.height = EXPANDED_SIZE_DP.dp
        try { windowManager?.updateViewLayout(container, p) } catch (e: Exception) { e.printStackTrace() }

        cv.layoutParams = FrameLayout.LayoutParams(EXPANDED_SIZE_DP.dp, EXPANDED_SIZE_DP.dp)
        cv.state = state
        val startScale = SMALL_SIZE_DP.toFloat() / EXPANDED_SIZE_DP.toFloat()
        cv.scaleX = startScale
        cv.scaleY = startScale
        cv.animate().scaleX(1f).scaleY(1f).setDuration(260).start()
    }

    /** Shrinks back to the small idle bubble once a voice session ends. */
    private fun collapse() {
        val cv = coreView ?: return
        val p = params ?: return
        val container = overlayContainer ?: return
        if (!isExpanded) return

        val endScale = SMALL_SIZE_DP.toFloat() / EXPANDED_SIZE_DP.toFloat()
        cv.animate().scaleX(endScale).scaleY(endScale).setDuration(220)
            .withEndAction {
                isExpanded = false
                val delta = (EXPANDED_SIZE_DP.dp - SMALL_SIZE_DP.dp) / 2
                p.x += delta
                p.y += delta
                p.width = SMALL_SIZE_DP.dp
                p.height = SMALL_SIZE_DP.dp
                try { windowManager?.updateViewLayout(container, p) } catch (e: Exception) { e.printStackTrace() }
                cv.layoutParams = FrameLayout.LayoutParams(SMALL_SIZE_DP.dp, SMALL_SIZE_DP.dp)
                cv.scaleX = 1f
                cv.scaleY = 1f
                cv.state = CoreState.DORMANT
            }
            .start()
    }

    /**
     * Scales the bubble up and back down once, a simple, low-cost way
     * to make it look like Gideon just noticed something. Runs on the
     * view itself, no extra window or animation resource needed.
     */
    private fun playPulseAnimation() {
        val view = overlayContainer ?: return
        try {
            view.animate()
                .scaleX(1.35f).scaleY(1.35f)
                .setDuration(180)
                .withEndAction {
                    view.animate()
                        .scaleX(1f).scaleY(1f)
                        .setDuration(180)
                        .start()
                }
                .start()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gideon Overlay",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Gideon floating button"
                setShowBadge(false)
                setSound(null, null)
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Gideon")
            .setContentText("Floating button active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        instance = null
        try {
            screenStateReceiver?.let { unregisterReceiver(it) }
            screenStateReceiver = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            overlayContainer?.let { windowManager?.removeView(it) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        super.onDestroy()
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private val Float.dp: Float
        get() = (this * resources.displayMetrics.density)
}