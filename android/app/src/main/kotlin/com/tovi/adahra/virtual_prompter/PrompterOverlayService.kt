package com.tovi.adahra.virtual_prompter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class PrompterOverlayService : Service() {

    companion object {
        const val EXTRA_SCRIPT = "extra_script"
        private const val CHANNEL_ID = "virtual_prompter_overlay"
        private const val NOTIF_ID = 1001
    }

    private var windowManager: android.view.WindowManager? = null
    private var overlayView: View? = null
    private var scrollView: ScrollView? = null
    private var scriptView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var scrolling = false
    private var scrollSpeedPx = 2
    private var fontSizeSp = 18f
    private val scrollRunnable = object : Runnable {
        override fun run() {
            if (scrolling) {
                scrollView?.scrollBy(0, scrollSpeedPx)
                handler.postDelayed(this, 16L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundNotification()
        }

        val script = intent?.getStringExtra(EXTRA_SCRIPT) ?: ""
        if (overlayView == null) {
            createOverlay(script)
        } else {
            scriptView?.text = script
        }
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Virtual Prompter Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Menjaga overlay prompter tetap aktif"
            manager.createNotificationChannel(channel)
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("Virtual Prompter aktif")
            .setContentText("Overlay prompter ditampilkan di sisi kanan layar")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()

        startForeground(NOTIF_ID, notification)
    }

    private fun createOverlay(script: String) {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager

        val density = resources.displayMetrics.density
        val pad = (8 * density).toInt()
        val btnPad = (4 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(pad, pad, pad, pad)
        }

        val textView = TextView(this).apply {
            text = script
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            setLineSpacing(0f, 1.2f)
        }
        scriptView = textView

        val sv = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(
                textView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        scrollView = sv

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, pad, 0, 0)
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val playPause = makeButton("Play/Pause", btnPad)
        val speedDown = makeButton("Spd-", btnPad)
        val speedUp = makeButton("Spd+", btnPad)
        val fontDown = makeButton("A-", btnPad)
        val fontUp = makeButton("A+", btnPad)
        val closeBtn = makeButton("Tutup", btnPad)

        playPause.setOnClickListener { toggleScroll() }
        speedDown.setOnClickListener {
            if (scrollSpeedPx > 1) scrollSpeedPx -= 1
        }
        speedUp.setOnClickListener {
            if (scrollSpeedPx < 20) scrollSpeedPx += 1
        }
        fontDown.setOnClickListener {
            if (fontSizeSp > 10f) {
                fontSizeSp -= 2f
                scriptView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            }
        }
        fontUp.setOnClickListener {
            if (fontSizeSp < 60f) {
                fontSizeSp += 2f
                scriptView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            }
        }
        closeBtn.setOnClickListener { stopSelf() }

        row1.addView(playPause, buttonParams())
        row1.addView(speedDown, buttonParams())
        row1.addView(speedUp, buttonParams())
        row2.addView(fontDown, buttonParams())
        row2.addView(fontUp, buttonParams())
        row2.addView(closeBtn, buttonParams())

        controls.addView(row1)
        controls.addView(row2)

        root.addView(
            sv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        root.addView(
            controls,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            android.view.WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = android.view.WindowManager.LayoutParams(
            resources.displayMetrics.widthPixels / 2,
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            type,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = 0
            y = 0
        }

        overlayView = root
        windowManager?.addView(root, params)
    }

    private fun makeButton(label: String, pad: Int): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = 8f
            }
        }
    }

    private fun buttonParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            val m = (2 * resources.displayMetrics.density).toInt()
            setMargins(m, m, m, m)
        }
    }

    private fun toggleScroll() {
        scrolling = !scrolling
        handler.removeCallbacks(scrollRunnable)
        if (scrolling) {
            handler.post(scrollRunnable)
        }
    }

    override fun onDestroy() {
        scrolling = false
        handler.removeCallbacks(scrollRunnable)
        handler.removeCallbacksAndMessages(null)
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        scrollView = null
        scriptView = null
        super.onDestroy()
    }
}
