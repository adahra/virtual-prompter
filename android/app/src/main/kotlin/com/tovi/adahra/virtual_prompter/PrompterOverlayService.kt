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
        private const val CHANNEL_ID = "virtual_prompter_overlay"
        private const val NOTIF_ID = 1001
    }

    // State machine
    private enum class State { IDLE, PLAYING, PAUSED, FINISHED }

    // View references
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var cardView: View? = null
    private var dragHandle: View? = null
    private var scrollView: ScrollView? = null
    private var scriptView: TextView? = null
    private var headerText: TextView? = null
    private var playPauseBtn: Button? = null
    private var settingsPanel: View? = null
    private var finishedModal: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    // Playback state
    private var state = State.IDLE
    private var paragraphs: List<String> = emptyList()
    private var currentParagraphIndex = 0
    private var scrollSpeedPx = 2
    private var fontSizeSp = 18f
    private var countdownSeconds = 5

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
                checkScriptEnd()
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

    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (state != State.FINISHED) return
            countdownSeconds--
            if (countdownSeconds <= 0) {
                onMulaiLagi()
            } else {
                handler.postDelayed(this, 1_000L)
            }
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundNotification()
        }

        val script = intent?.getStringExtra(EXTRA_SCRIPT) ?: ""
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

        // Root FrameLayout (full screen, touch passthrough via flags)
        val root = FrameLayout(this)

        // Drag handle - 24dp circle, top-left corner, always visible
        val size = (24 * density).toInt()
        val dragHandle = View(this).apply {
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
            layoutParams = FrameLayout.LayoutParams(cardWidth, cardHeight).apply {
                gravity = Gravity.CENTER
            }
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

        // Header bar - date + time (Indonesian)
        val header = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        updateDateTimeHeader()
        this.headerText = header
        inner.addView(header)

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

        // Control bar - 6 icon buttons
        val controlBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }

        val btnClose = makeIconButton("✕")
        val btnPrev = makeIconButton("⏮")
        val btnPlayPause = makeIconButton("▶")
        val btnNext = makeIconButton("⏭")
        val btnRestart = makeIconButton("↻")
        val btnSettings = makeIconButton("⚙")

        playPauseBtn = btnPlayPause

        btnClose.setOnClickListener { stopSelf() }
        btnPrev.setOnClickListener { onPrev() }
        btnPlayPause.setOnClickListener { onPlayPause() }
        btnNext.setOnClickListener { onNext() }
        btnRestart.setOnClickListener { onRestart() }
        btnSettings.setOnClickListener { toggleSettingsPanel() }

        listOf(btnClose, btnPrev, btnPlayPause, btnNext, btnRestart, btnSettings).forEach { btn ->
            controlBar.addView(btn, LinearLayout.LayoutParams(
                (48 * density).toInt(),
                (48 * density).toInt()
            ).apply {
                val m = (4 * density).toInt()
                setMargins(m, m, m, m)
            })
        }

        inner.addView(controlBar)

        // Settings panel - GONE initially
        val settingsPanel = buildSettingsPanel(density)
        this.settingsPanel = settingsPanel
        inner.addView(settingsPanel)

        // Finished modal - GONE initially
        val finishedModal = buildFinishedModal(density)
        this.finishedModal = finishedModal
        inner.addView(finishedModal)

        cardView.addView(inner)

        // Pinch-to-scale on card
        cardView.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            true
        }

        root.addView(dragHandle)
        root.addView(cardView)

        // WindowManager params - full screen, NOT_FOCUSABLE for passthrough
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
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

    private fun checkScriptEnd() {
        if (state != State.PLAYING) return
        val sv = scrollView ?: return
        val bottom = sv.height + sv.scrollY
        val contentBottom = sv.getChildAt(0)?.height ?: 0
        if (bottom >= contentBottom - 50) {
            setState(State.FINISHED)
        }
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
            State.FINISHED -> showFinishedModal()
            State.IDLE -> {
                stopAutoScroll()
                hideFinishedModal()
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
        if (state == State.FINISHED) {
            onMulaiLagi()
        } else {
            setState(if (state == State.PLAYING) State.PAUSED else State.PLAYING)
        }
    }

    private fun onPrev() {
        if (state == State.FINISHED) return
        seekToParagraph(currentParagraphIndex - 1)
    }

    private fun onNext() {
        if (state == State.FINISHED) return
        seekToParagraph(currentParagraphIndex + 1)
    }

    private fun onRestart() {
        seekToParagraph(0)
        setState(State.PLAYING)
    }

    private fun onMulaiLagi() {
        handler.removeCallbacks(countdownRunnable)
        seekToParagraph(0)
        setState(State.PLAYING)
        hideFinishedModal()
    }

    private fun onAkhir() {
        handler.removeCallbacks(countdownRunnable)
        stopSelf()
    }

    private fun toggleSettingsPanel() {
        settingsPanel?.visibility = if (settingsPanel?.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        finishedModal?.visibility = View.GONE
    }

    // UI builders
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

    private fun buildFinishedModal(density: Float): FrameLayout {
        val modal = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }

        val backdrop = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#66000000"))
        }
        modal.addView(backdrop)

        val card = FrameLayout(this).apply {
            val w = (screenWidthDp() * 0.85 * density).toInt()
            val h = (260 * density).toInt()
            layoutParams = FrameLayout.LayoutParams(w, h).apply {
                gravity = Gravity.CENTER
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#AA000000"))
                cornerRadius = (16 * density).toFloat()
            }
        }
        modal.addView(card)

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            setPadding((20 * density).toInt(), (20 * density).toInt(), (20 * density).toInt(), (20 * density).toInt())
        }
        card.addView(inner)

        val title = TextView(this).apply {
            text = "Skrip selesai"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
        }
        inner.addView(title)

        val countdown = TextView(this).apply {
            text = "Akan memulai lagi dalam 5 detik"
            setTextColor(Color.parseColor("#00E676"))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
            setPadding(0, (8 * density).toInt(), 0, (16 * density).toInt())
        }
        inner.addView(countdown)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = Gravity.CENTER
        }
        inner.addView(btnRow)

        val btnMulaiLagi = Button(this).apply {
            text = "Mulai lagi"
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
            setOnClickListener { onMulaiLagi() }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00E676"))
                cornerRadius = 8f
            }
        }
        btnRow.addView(btnMulaiLagi)

        val btnAkhir = Button(this).apply {
            text = "Akhir"
            isAllCaps = false
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
            setOnClickListener { onAkhir() }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF5252"))
                cornerRadius = 8f
            }
        }
        btnRow.addView(btnAkhir)

        // Store countdown text ref for updates
        modal.tag = countdown

        return modal
    }

    private fun updateCountdownText() {
        val modal = finishedModal ?: return
        val countdown = modal.tag as? TextView ?: return
        countdown.text = "Akan memulai lagi dalam $countdownSeconds detik"
    }

    private fun showFinishedModal() {
        countdownSeconds = 5
        updateCountdownText()
        finishedModal?.visibility = View.VISIBLE
        handler.post(countdownRunnable)
    }

    private fun hideFinishedModal() {
        handler.removeCallbacks(countdownRunnable)
        finishedModal?.visibility = View.GONE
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
        handler.removeCallbacks(countdownRunnable)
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
        finishedModal = null
        overlayParams = null
        super.onDestroy()
    }
}
