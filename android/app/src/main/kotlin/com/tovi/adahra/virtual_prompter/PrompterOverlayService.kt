package com.tovi.adahra.virtual_prompter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.util.Date
import java.util.Locale

class PrompterOverlayService : Service() {

    companion object {
        const val EXTRA_SCRIPT = "extra_script"
        const val ACTION_UPDATE_SCRIPT = "com.tovi.adahra.virtual_prompter.action.UPDATE_SCRIPT"
        private const val CHANNEL_ID = "virtual_prompter_overlay"
        private const val NOTIF_ID = 1001
    }

    // State machine
    private enum class State { IDLE, PLAYING, PAUSED, MINIMIZED }

    // View references
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var cardView: View? = null
    private var dragHandle: View? = null
    private var minimizedCircle: View? = null
    private var scrollView: ScrollView? = null
    private var scriptView: TextView? = null
    private var headerText: TextView? = null
    private var playPauseBtn: Button? = null
    private var settingsPanel: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    // Playback state
    private var state = State.IDLE
    private var paragraphs: List<String> = emptyList()
    private var currentParagraphIndex = 0
    private var scrollSpeedPx = 2
    private var fontSizeSp = 18f

    // Drag / scale state
    private val scaleGestureDetector by lazy {
        ScaleGestureDetector(this, ScaleListener())
    }
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var initialParamsX = 0
    private var initialParamsY = 0
    private val minSizeDp = 200f

    // Handlers
    private val handler = Handler(Looper.getMainLooper())

    private val scrollRunnable = object : Runnable {
        override fun run() {
            if (state == State.PLAYING) {
                scrollView?.scrollBy(0, scrollSpeedPx)
                handler.postDelayed(this, 16L)
            }
        }
    }

    private val dateTimeRunnable = object : Runnable {
        override fun run() {
            updateDateTimeHeader()
            handler.postDelayed(this, 60_000L)
        }
    }

    // Lifecycle
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val script = intent?.getStringExtra(EXTRA_SCRIPT) ?: ""
        val action = intent?.action
        if (action == ACTION_UPDATE_SCRIPT) {
            if (overlayView != null) {
                scriptView?.text = script
            }
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundNotification()
        }

        if (overlayView == null) {
            createOverlay(script)
        } else {
            scriptView?.text = script
            resetScriptState(script)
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
            .setContentText("Overlay prompter ditampilkan di tengah layar")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()

        startForeground(NOTIF_ID, notification)
    }

    // Overlay creation
    private fun createOverlay(script: String) {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        val density = metrics.density

        resetScriptState(script)

        // Root FrameLayout (wraps content so touches outside window pass through)
        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Drag handle - move icon, top-left corner, always visible
        val size = (28 * density).toInt()
        val dragHandle = TextView(this).apply {
            text = "↔"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(size, size).apply {
                gravity = Gravity.TOP or Gravity.START
                setMargins((8 * density).toInt(), (8 * density).toInt(), 0, 0)
            }
            background = GradientDrawable().apply {
                setShape(GradientDrawable.OVAL)
                setColor(Color.parseColor("#88FFFFFF"))
                setStroke((1 * density).toInt(), Color.parseColor("#FFFFFF"))
            }
            setOnTouchListener(dragTouchListener)
        }
        this.dragHandle = dragHandle

        // Card - floating widget, centered by default
        val cardWidth = (screenWidth * 0.8).toInt()
        val cardHeight = (screenHeight * 0.6).toInt()
        val cardView = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(cardWidth, cardHeight)

            background = GradientDrawable().apply {
                setColor(Color.parseColor("#88000000"))
                cornerRadius = (16 * density).toFloat()
            }
        }
        this.cardView = cardView

        // Inner vertical layout
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding((12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt())
        }

        // Top bar - date/time header left, window controls right
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER_VERTICAL
        }

        val header = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { weight = 1f }
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        updateDateTimeHeader()
        this.headerText = header
        topBar.addView(header)

        val btnSettings = makeIconButton("⚙")
        val btnMinimize = makeIconButton("➖")
        val btnClose = makeIconButton("✕")
        btnSettings.setOnClickListener { toggleSettingsPanel() }
        btnMinimize.setOnClickListener { onMinimize() }
        btnClose.setOnClickListener { stopSelf() }
        listOf(btnSettings, btnMinimize, btnClose).forEach { btn ->
            topBar.addView(btn, LinearLayout.LayoutParams(
                buttonSizePx(density, screenWidth),
                buttonSizePx(density, screenWidth)
            ).apply {
                val m = (4 * density).toInt()
                setMargins(m, m, m, m)
            })
        }

        inner.addView(topBar)

        // ScrollView + script TextView
        val sv = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0
            ).apply { weight = 1f }
            isVerticalScrollBarEnabled = true
        }
        val scriptText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            text = script
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            setLineSpacing(0f, 1.5f)
            setPadding((8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt(), (8 * density).toInt())
        }
        scriptView = scriptText
        scrollView = sv
        sv.addView(scriptText)
        inner.addView(sv)

        // Control bar - playback buttons, bottom center
        val controlBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }

        val btnPrev = makeIconButton("⏮")
        val btnPlayPause = makeIconButton("▶")
        val btnNext = makeIconButton("⏭")
        val btnRestart = makeIconButton("↻")

        playPauseBtn = btnPlayPause

        btnPrev.setOnClickListener { onPrev() }
        btnPlayPause.setOnClickListener { onPlayPause() }
        btnNext.setOnClickListener { onNext() }
        btnRestart.setOnClickListener { onRestart() }

        val btnSize = buttonSizePx(density, screenWidth)
        val margin = (4 * density).toInt()
        listOf(btnPrev, btnPlayPause, btnNext, btnRestart).forEach { btn ->
            controlBar.addView(btn, LinearLayout.LayoutParams(btnSize, btnSize).apply {
                setMargins(margin, margin, margin, margin)
            })
        }

        inner.addView(controlBar)

        // Settings panel - GONE initially
        val settingsPanel = buildSettingsPanel(density)
        this.settingsPanel = settingsPanel
        inner.addView(settingsPanel)

        cardView.addView(inner)

        // Pinch-to-scale on card
        cardView.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            true
        }

        root.addView(cardView)
        root.addView(dragHandle)

        // Minimized circle - initially GONE, appears when minimized
        val minSize = (40 * density).toInt()
        val minimizedCircle = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(minSize, minSize).apply {
                gravity = Gravity.CENTER
            }
            background = GradientDrawable().apply {
                setShape(GradientDrawable.OVAL)
                setColor(Color.parseColor("#CC000000"))
                setStroke((2 * density).toInt(), Color.parseColor("#FFFFFF"))
            }
            // Drag + tap to restore (handled in minimizedDragListener)
            setOnTouchListener(minimizedDragListener)
            visibility = View.GONE
        }
        this.minimizedCircle = minimizedCircle
        root.addView(minimizedCircle)

        // WindowManager params - wrap content so touches outside pass through to apps below
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val initialX = ((screenWidth - cardWidth) / 2).coerceAtLeast(0)
        val initialY = ((screenHeight - cardHeight) / 2).coerceAtLeast(0)
        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        this.overlayView = root
        windowManager?.addView(root, overlayParams!!)

        // Start state machine
        state = State.PLAYING
        startDateTimeUpdater()
        startAutoScroll()
    }

    // Script / paragraph helpers
    private fun resetScriptState(script: String) {
        paragraphs = script.split("\n\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(script.trim()) }
        currentParagraphIndex = 0
        scrollView?.scrollTo(0, 0)
    }

    private fun seekToParagraph(index: Int) {
        if (paragraphs.isEmpty()) return
        currentParagraphIndex = index.coerceIn(0, paragraphs.size - 1)
        val text = paragraphs[currentParagraphIndex]
        scriptView?.text = text
        scrollView?.scrollTo(0, 0)
        updatePlayPauseButton()
    }

    // State transitions
    private fun setState(newState: State) {
        state = newState
        when (newState) {
            State.PLAYING -> startAutoScroll()
            State.PAUSED -> stopAutoScroll()
            State.IDLE -> {
                stopAutoScroll()
                // Restore: show card, hide minimized circle
                cardView?.visibility = View.VISIBLE
                dragHandle?.visibility = View.VISIBLE
                minimizedCircle?.visibility = View.GONE
            }
            State.MINIMIZED -> {
                stopAutoScroll()
                settingsPanel?.visibility = View.GONE
                // Minimize: hide card, show minimized circle
                cardView?.visibility = View.GONE
                dragHandle?.visibility = View.GONE
                minimizedCircle?.visibility = View.VISIBLE
            }
        }
        updatePlayPauseButton()
    }

    private fun startAutoScroll() {
        stopAutoScroll()
        handler.post(scrollRunnable)
    }

    private fun stopAutoScroll() {
        handler.removeCallbacks(scrollRunnable)
    }

    private fun startDateTimeUpdater() {
        handler.post(dateTimeRunnable)
    }

    private fun stopDateTimeUpdater() {
        handler.removeCallbacks(dateTimeRunnable)
    }

    // Actions
    private fun onPlayPause() {
        setState(if (state == State.PLAYING) State.PAUSED else State.PLAYING)
    }

    private fun onPrev() {
        seekToParagraph(currentParagraphIndex - 1)
    }

    private fun onNext() {
        seekToParagraph(currentParagraphIndex + 1)
    }

    private fun onRestart() {
        seekToParagraph(0)
        setState(State.PLAYING)
    }

    private fun toggleSettingsPanel() {
        settingsPanel?.visibility = if (settingsPanel?.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun onMinimize() {
        setState(State.MINIMIZED)
    }

    private fun onRestore() {
        setState(State.IDLE)
    }

    // UI builders
    private fun buttonSizePx(density: Float, screenWidth: Int): Int {
        val byScreen = (screenWidth * 0.06).toInt()
        return byScreen.coerceIn((36 * density).toInt(), (60 * density).toInt())
    }

    private fun makeIconButton(label: String): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 20f
            setTextColor(Color.WHITE)
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = 10f
            }
        }
    }

    private fun updatePlayPauseButton() {
        val btn = playPauseBtn ?: return
        val isPlaying = state == State.PLAYING
        btn.text = if (isPlaying) "⏸" else "▶"
        val color = if (isPlaying) "#00E676" else "#33FFFFFF"
        (btn.background as GradientDrawable).setColor(Color.parseColor(color))
    }

    private fun updateDateTimeHeader() {
        val sdf = java.text.SimpleDateFormat("EEE, dd MMM HH:mm", Locale("id", "ID"))
        headerText?.text = sdf.format(Date())
    }

    private fun buildSettingsPanel(density: Float): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding((12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC000000"))
                cornerRadius = (12 * density).toFloat()
            }
        }

        val title = TextView(this).apply {
            text = "Pengaturan"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        panel.addView(title)

        // Font size seekbar
        val fontLabel = TextView(this).apply {
            text = "Ukuran huruf: ${fontSizeSp.toInt()} sp"
            setTextColor(Color.WHITE)
            textSize = 12f
        }
        panel.addView(fontLabel)

        val fontSeek = SeekBar(this).apply {
            max = 24 // 12sp to 36sp
            progress = (fontSizeSp - 12f).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        fontSizeSp = (12f + progress.toFloat())
                        scriptView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
                        fontLabel.text = "Ukuran huruf: ${fontSizeSp.toInt()} sp"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        panel.addView(fontSeek)

        // Scroll speed seekbar
        val speedLabel = TextView(this).apply {
            text = "Kecepatan scroll: $scrollSpeedPx"
            setTextColor(Color.WHITE)
            textSize = 12f
        }
        panel.addView(speedLabel)

        val speedSeek = SeekBar(this).apply {
            max = 9 // 1 to 10
            progress = scrollSpeedPx - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        scrollSpeedPx = progress + 1
                        speedLabel.text = "Kecepatan scroll: $scrollSpeedPx"
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        panel.addView(speedSeek)

        // Drag-to-move hint row
        val dragRow = TextView(this).apply {
            text = "⇋  Seret layar untuk pindah"
            setTextColor(Color.WHITE)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
        }
        panel.addView(dragRow)

        val btnClose = Button(this).apply {
            text = "Tutup"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            setOnClickListener { toggleSettingsPanel() }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = 8f
            }
        }
        panel.addView(btnClose)

        return panel
    }

    // Drag handle
    private val dragTouchListener = View.OnTouchListener { _, event ->
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = event.rawX
                dragStartY = event.rawY
                initialParamsX = overlayParams?.x ?: 0
                initialParamsY = overlayParams?.y ?: 0
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - dragStartX).toInt()
                val dy = (event.rawY - dragStartY).toInt()
                val p = overlayParams
                if (p != null) {
                    p.x = initialParamsX + dx
                    p.y = initialParamsY + dy
                    windowManager?.updateViewLayout(overlayView, p)
                }
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
            else -> false
        }
    }

    // Minimized circle drag listener
    private val minimizedDragListener = View.OnTouchListener { _, event ->
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = event.rawX
                dragStartY = event.rawY
                initialParamsX = overlayParams?.x ?: 0
                initialParamsY = overlayParams?.y ?: 0
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - dragStartX).toInt()
                val dy = (event.rawY - dragStartY).toInt()
                val p = overlayParams
                if (p != null) {
                    p.x = initialParamsX + dx
                    p.y = initialParamsY + dy
                    windowManager?.updateViewLayout(overlayView, p)
                }
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // Detect tap vs drag: if movement small, it's a tap → restore
                val dx = (event.rawX - dragStartX).toInt()
                val dy = (event.rawY - dragStartY).toInt()
                val touchSlop = resources.displayMetrics.density * 10 // ~10dp
                if (Math.hypot(dx.toDouble(), dy.toDouble()) < touchSlop) {
                    onRestore() // Tap → restore
                    false // Allow click listener to also fire
                } else {
                    true // Drag → consumed
                }
            }
            else -> false
        }
    }

    // Scale listener
    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val cv = cardView ?: return false
            val p = overlayParams ?: return false
            val scale = detector.scaleFactor
            val density = resources.displayMetrics.density
            val minSizePx = (minSizeDp * density).toInt()
            val maxWidthPx = (resources.displayMetrics.widthPixels * 0.9).toInt()
            val maxHeightPx = (resources.displayMetrics.heightPixels * 0.9).toInt()

            val newWidth = (cv.width * scale).toInt().coerceIn(minSizePx, maxWidthPx)
            val newHeight = (cv.height * scale).toInt().coerceIn(minSizePx, maxHeightPx)

            cv.layoutParams.width = newWidth
            cv.layoutParams.height = newHeight
            windowManager?.updateViewLayout(overlayView, p)
            return true
        }
    }

    private fun screenWidthDp(): Int {
        return (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
    }

    // Cleanup
    override fun onDestroy() {
        stopAutoScroll()
        stopDateTimeUpdater()
        handler.removeCallbacksAndMessages(null)
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        cardView = null
        dragHandle = null
        scrollView = null
        scriptView = null
        headerText = null
        playPauseBtn = null
        settingsPanel = null
        overlayParams = null
        super.onDestroy()
    }
}
