package com.tovi.adahra.virtual_prompter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.widget.RelativeLayout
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

    // Scaling (uniform, proportional)
    private var origCardWidth = 0
    private var origCardHeight = 0
    private var origBtnSize = 0
    private var origIconTextSize = 20f
    private var origDragHandleSize = 0
    private var origMinCircleSize = 0
    private var origHeaderTextSize = 12f
    private var origSettingTitleTextSize = 14f
    private var origSettingBodyTextSize = 12f
    private var origSettingCloseTextSize = 12f
    private var uniformScale = 1.0f
    private val minScale = 0.3f

    // Scalable element refs
    private val topBarButtons = mutableListOf<Button>()
    private val controlBarButtons = mutableListOf<Button>()
    private var settingsTitle: TextView? = null
    private var settingsFontLabel: TextView? = null
    private var settingsSpeedLabel: TextView? = null
    private var settingsDragRow: TextView? = null
    private var settingsCloseBtn: Button? = null

    // Drag / scale state
    private val scaleGestureDetector by lazy {
        ScaleGestureDetector(this, ScaleListener())
    }
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var initialParamsX = 0
    private var initialParamsY = 0
    private val minSizeDp = 200f

    // Resize state (free scale)
    private var isResizing = false
    private var resizeStartX = 0f
    private var resizeStartY = 0f
    private var resizeStartWidth = 0
    private var resizeStartHeight = 0
    private var resizeCorner: String? = null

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundNotification()
        }

        if (action == ACTION_UPDATE_SCRIPT) {
            if (overlayView != null) {
                scriptView?.text = script
            }
            return START_NOT_STICKY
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

        // Intent to open app when notification is tapped
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE
            )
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
            .setSmallIcon(applicationInfo.icon)
            .setContentIntent(contentIntent)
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
        uniformScale = 1.0f
        topBarButtons.clear()
        controlBarButtons.clear()

        // Root FrameLayout (wraps content so touches outside window pass through)
        val root = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Orig dimensions (portrait default: taller than wide)
        origCardWidth = (screenWidth * 0.6f).toInt()
        origCardHeight = (screenHeight * 0.75f).toInt()
        origBtnSize = ((screenWidth * 0.06).toInt()).coerceIn((36 * density).toInt(), (60 * density).toInt())
        origIconTextSize = 20f
        origDragHandleSize = (28 * density).toInt()
        origMinCircleSize = (40 * density).toInt()
        origHeaderTextSize = 12f
        origSettingTitleTextSize = 14f
        origSettingBodyTextSize = 12f
        origSettingCloseTextSize = 12f

        // Drag handle - move icon, top-left corner, always visible
        val handleSize = scaled(origDragHandleSize)
        val dragHandle = TextView(this).apply {
            text = "↔"
            gravity = Gravity.CENTER
            textSize = 14f * uniformScale
            setTextColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(handleSize, handleSize).apply {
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

        // Card - floating widget, centered by default (portrait)
        val cardWidth = scaled(origCardWidth)
        val cardHeight = scaled(origCardHeight)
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
            textSize = origHeaderTextSize * uniformScale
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
        topBarButtons.addAll(listOf(btnSettings, btnMinimize, btnClose))
        val topBtnSize = scaled(origBtnSize)
        listOf(btnSettings, btnMinimize, btnClose).forEach { btn ->
            topBar.addView(btn, LinearLayout.LayoutParams(
                topBtnSize,
                topBtnSize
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp * uniformScale)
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

        controlBarButtons.addAll(listOf(btnPrev, btnPlayPause, btnNext, btnRestart))
        val ctrlBtnSize = scaled(origBtnSize)
        val margin = (4 * density).toInt()
        listOf(btnPrev, btnPlayPause, btnNext, btnRestart).forEach { btn ->
            controlBar.addView(btn, LinearLayout.LayoutParams(ctrlBtnSize, ctrlBtnSize).apply {
                setMargins(margin, margin, margin, margin)
            })
        }

        inner.addView(controlBar)

        // Settings panel - GONE initially
        val settingsPanel = buildSettingsPanel(density)
        this.settingsPanel = settingsPanel
        inner.addView(settingsPanel)

        // Resize handles in 4 corners (free scale)
        val cornerTags = listOf("TL", "TR", "BL", "BR")
        val cornerGravities = mapOf(
            "TL" to (Gravity.TOP or Gravity.START),
            "TR" to (Gravity.TOP or Gravity.END),
            "BL" to (Gravity.BOTTOM or Gravity.START),
            "BR" to (Gravity.BOTTOM or Gravity.END)
        )
        val handlePx = (20 * density).toInt()
        for (tag in cornerTags) {
            val handle = View(this).apply {
                this.tag = tag
                layoutParams = FrameLayout.LayoutParams(handlePx, handlePx).apply {
                    gravity = cornerGravities[tag]!!
                    setMargins((4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
                }
                background = GradientDrawable().apply {
                    setShape(GradientDrawable.OVAL)
                    setColor(Color.parseColor("#88FFFFFF"))
                    setStroke((1 * density).toInt(), Color.parseColor("#FFFFFF"))
                }
                setOnTouchListener(resizeTouchListener)
            }
            cardView.addView(handle)
        }
        cardView.addView(inner)

        // Pinch-to-scale on card
        cardView.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            true
        }

        root.addView(cardView)
        root.addView(dragHandle)

        // Minimized circle - initially GONE, appears when minimized
        val minSize = scaled(origMinCircleSize)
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
    private fun makeIconButton(label: String): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = origIconTextSize * uniformScale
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

        private fun buildSettingsPanel(density: Float): RelativeLayout {
        val panel = RelativeLayout(this).apply {
            visibility = View.GONE
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding((12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt(), (12 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC000000"))
                cornerRadius = (12 * density).toFloat()
            }
        }

        // Title centered at top
        val title = TextView(this).apply {
            id = View.generateViewId()
            text = "Pengaturan"
            setTextColor(Color.WHITE)
            textSize = origSettingTitleTextSize * uniformScale
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.CENTER_HORIZONTAL)
                addRule(RelativeLayout.ALIGN_PARENT_TOP)
            }
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        settingsTitle = title

        // Top-left: move window icon
        val moveBtn = Button(this).apply {
            text = "⇞"
            isAllCaps = false
            textSize = origSettingBodyTextSize * uniformScale
            setTextColor(Color.WHITE)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.ALIGN_PARENT_START)
                addRule(RelativeLayout.ALIGN_PARENT_TOP)
                setMargins((4 * density).toInt(), (2 * density).toInt(), 0, 0)
            }
            setOnClickListener { centerOverlay() }
        }

        // Top-right: save checkmark
        val saveBtn = Button(this).apply {
            text = "✓"
            isAllCaps = false
            textSize = origSettingBodyTextSize * uniformScale
            setTextColor(Color.WHITE)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.ALIGN_PARENT_END)
                addRule(RelativeLayout.ALIGN_PARENT_TOP)
                setMargins(0, (2 * density).toInt(), (4 * density).toInt(), 0)
            }
            setOnClickListener { toggleSettingsPanel() }
        }

        // Content container below title
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.BELOW, title.id)
                addRule(RelativeLayout.ALIGN_PARENT_START)
                addRule(RelativeLayout.ALIGN_PARENT_END)
                topMargin = (8 * density).toInt()
                bottomMargin = (36 * density).toInt()
            }
        }

        // Font size seekbar
        val fontLabel = TextView(this).apply {
            text = "Ukuran huruf: ${fontSizeSp.toInt()} sp"
            setTextColor(Color.WHITE)
            textSize = origSettingBodyTextSize * uniformScale
        }
        settingsFontLabel = fontLabel
        content.addView(fontLabel)

        val fontSeek = SeekBar(this).apply {
            max = 24 // 12sp to 36sp
            progress = (fontSizeSp - 12f).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    fontSizeSp = 12f + progress
                    fontLabel.text = "Ukuran huruf: ${fontSizeSp.toInt()} sp"
                    scriptView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp * uniformScale)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        content.addView(fontSeek)

        // Speed seekbar
        val speedLabel = TextView(this).apply {
            text = "Kecepatan scroll: $scrollSpeedPx"
            setTextColor(Color.WHITE)
            textSize = origSettingBodyTextSize * uniformScale
            setPadding(0, (8 * density).toInt(), 0, 0)
        }
        settingsSpeedLabel = speedLabel
        content.addView(speedLabel)

        val speedSeek = SeekBar(this).apply {
            max = 9 // 1 to 10
            progress = (scrollSpeedPx - 1).coerceIn(0, 9)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    scrollSpeedPx = (progress + 1).coerceIn(1, 10)
                    speedLabel.text = "Kecepatan scroll: $scrollSpeedPx"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        content.addView(speedSeek)

        // Bottom-left: reset size and position
        val dragRow = TextView(this).apply {
            text = "⛶  Reset ukuran & posisi"
            setTextColor(Color.WHITE)
            textSize = origSettingBodyTextSize * uniformScale
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.ALIGN_PARENT_START)
                addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                setMargins((8 * density).toInt(), 0, 0, (8 * density).toInt())
            }
            setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
            setOnClickListener { resetOverlayToDefault() }
        }
        settingsDragRow = dragRow

        // Bottom-right: scaling icon
        val btnClose = Button(this).apply {
            text = "⤡"
            isAllCaps = false
            textSize = origSettingCloseTextSize * uniformScale
            setTextColor(Color.WHITE)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(RelativeLayout.ALIGN_PARENT_END)
                addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                setMargins(0, 0, (8 * density).toInt(), (8 * density).toInt())
            }
            setOnClickListener { toggleSettingsPanel() }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33FFFFFF"))
                cornerRadius = 8f
            }
        }
        settingsCloseBtn = btnClose

        panel.addView(title)
        panel.addView(moveBtn)
        panel.addView(saveBtn)
        panel.addView(content)
        panel.addView(dragRow)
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
                val cv = cardView
                if (p != null && cv != null) {
                    p.x = initialParamsX + dx
                    p.y = initialParamsY + dy
                    clampOverlayToScreen(p, cv.width, cv.height)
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
                val cv = cardView
                if (p != null && cv != null) {
                    p.x = initialParamsX + dx
                    p.y = initialParamsY + dy
                    clampOverlayToScreen(p, cv.width, cv.height)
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
                    true // Tap consumed; no click listener attached
                } else {
                    true // Drag → consumed
                }
            }
            else -> false
        }
    }

    private val resizeTouchListener = View.OnTouchListener { v, event ->
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                isResizing = true
                resizeStartX = event.rawX
                resizeStartY = event.rawY
                resizeStartWidth = cardView?.width ?: 0
                resizeStartHeight = cardView?.height ?: 0
                resizeCorner = v.tag as? String
                true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isResizing || cardView == null || overlayParams == null) return@OnTouchListener false
                val density = resources.displayMetrics.density
                val minDp = (minSizeDp * density).toInt()
                val metrics = resources.displayMetrics
                val dx = (event.rawX - resizeStartX).toInt()
                val dy = (event.rawY - resizeStartY).toInt()

                var newWidth = resizeStartWidth
                var newHeight = resizeStartHeight

                when (resizeCorner) {
                    "BR" -> {
                        newWidth = (resizeStartWidth + dx).coerceIn(minDp, metrics.widthPixels)
                        newHeight = (resizeStartHeight + dy).coerceIn(minDp, metrics.heightPixels)
                    }
                    "BL" -> {
                        newWidth = (resizeStartWidth - dx).coerceIn(minDp, metrics.widthPixels)
                        newHeight = (resizeStartHeight + dy).coerceIn(minDp, metrics.heightPixels)
                        val deltaX = resizeStartWidth - newWidth
                        overlayParams?.x = (overlayParams?.x ?: 0) + deltaX
                    }
                    "TR" -> {
                        newWidth = (resizeStartWidth + dx).coerceIn(minDp, metrics.widthPixels)
                        newHeight = (resizeStartHeight - dy).coerceIn(minDp, metrics.heightPixels)
                        val deltaY = resizeStartHeight - newHeight
                        overlayParams?.y = (overlayParams?.y ?: 0) + deltaY
                    }
                    "TL" -> {
                        newWidth = (resizeStartWidth - dx).coerceIn(minDp, metrics.widthPixels)
                        newHeight = (resizeStartHeight - dy).coerceIn(minDp, metrics.heightPixels)
                        val deltaX = resizeStartWidth - newWidth
                        val deltaY = resizeStartHeight - newHeight
                        overlayParams?.x = (overlayParams?.x ?: 0) + deltaX
                        overlayParams?.y = (overlayParams?.y ?: 0) + deltaY
                    }
                    else -> return@OnTouchListener false
                }

                val cv = cardView ?: return@OnTouchListener false
                val p = overlayParams ?: return@OnTouchListener false
                cv.layoutParams.width = newWidth
                cv.layoutParams.height = newHeight

                clampOverlayToScreen(p, newWidth, newHeight)
                windowManager?.updateViewLayout(overlayView, p)
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isResizing = false
                resizeCorner = null
                true
            }
            else -> false
        }
    }

    // Scale listener
    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val cv = cardView ?: return false
            val p = overlayParams ?: return false
            val density = resources.displayMetrics.density

            uniformScale = (uniformScale * detector.scaleFactor).coerceIn(minScale, computeMaxScale())

            // Resize card
            val newWidth = scaled(origCardWidth).coerceAtLeast((minSizeDp * density).toInt())
            val newHeight = scaled(origCardHeight).coerceAtLeast((minSizeDp * density).toInt())
            cv.layoutParams.width = newWidth
            cv.layoutParams.height = newHeight

            // Resize all chrome proportionally
            applyScaleToChrome()

            clampOverlayToScreen(p, newWidth, newHeight)
            windowManager?.updateViewLayout(overlayView, p)
            return true
        }
    }

    private fun scaled(dimensionPx: Int): Int = (dimensionPx.toFloat() * uniformScale).toInt()

    // Batas atas skala: kartu boleh tumbuh sampai pas mengisi layar (lebar/tinggi).
    private fun computeMaxScale(): Float {
        if (origCardWidth <= 0 || origCardHeight <= 0) return 1.0f
        val metrics = resources.displayMetrics
        val ratioWidth = metrics.widthPixels.toFloat() / origCardWidth
        val ratioHeight = metrics.heightPixels.toFloat() / origCardHeight
        return maxOf(1.0f, minOf(ratioWidth, ratioHeight))
    }

    // Geser posisi overlay agar kartu tetap berada di dalam layar setelah resize.
    private fun clampOverlayToScreen(p: WindowManager.LayoutParams, width: Int, height: Int) {
        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - width).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - height).coerceAtLeast(0)
        p.x = p.x.coerceIn(0, maxX)
        p.y = p.y.coerceIn(0, maxY)
    }

    private fun applyScaleToChrome() {
        val density = resources.displayMetrics.density

        // Drag handle
        val handleSize = scaled(origDragHandleSize)
        dragHandle?.layoutParams?.apply {
            width = handleSize
            height = handleSize
        }
        (dragHandle as? TextView)?.textSize = 14f * uniformScale

        // Top bar buttons
        val topBtnSize = scaled(origBtnSize)
        topBarButtons.forEach { btn ->
            btn.textSize = origIconTextSize * uniformScale
            (btn.layoutParams as? LinearLayout.LayoutParams)?.apply {
                width = topBtnSize
                height = topBtnSize
            }
        }

        // Control bar buttons
        val ctrlBtnSize = scaled(origBtnSize)
        controlBarButtons.forEach { btn ->
            btn.textSize = origIconTextSize * uniformScale
            (btn.layoutParams as? LinearLayout.LayoutParams)?.apply {
                width = ctrlBtnSize
                height = ctrlBtnSize
            }
        }

        // Header text
        headerText?.textSize = origHeaderTextSize * uniformScale

        // Settings panel
        settingsTitle?.textSize = origSettingTitleTextSize * uniformScale
        settingsFontLabel?.textSize = origSettingBodyTextSize * uniformScale
        settingsSpeedLabel?.textSize = origSettingBodyTextSize * uniformScale
        settingsDragRow?.textSize = origSettingBodyTextSize * uniformScale
        settingsCloseBtn?.textSize = origSettingCloseTextSize * uniformScale

        // Script text
        scriptView?.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp * uniformScale)

        // Minimized circle
        val minSize = scaled(origMinCircleSize)
        minimizedCircle?.layoutParams?.apply {
            width = minSize
            height = minSize
        }
    }

    private fun centerOverlay() {
        val p = overlayParams ?: return
        val cv = cardView ?: return
        val metrics = resources.displayMetrics
        p.x = ((metrics.widthPixels - cv.width) / 2).coerceAtLeast(0)
        p.y = ((metrics.heightPixels - cv.height) / 2).coerceAtLeast(0)
        clampOverlayToScreen(p, cv.width, cv.height)
        windowManager?.updateViewLayout(overlayView, p)
    }

    private fun resetOverlayToDefault() {
        val p = overlayParams ?: return
        val cv = cardView ?: return
        val density = resources.displayMetrics.density
        uniformScale = 1.0f

        val newWidth = origCardWidth.coerceAtLeast((minSizeDp * density).toInt())
        val newHeight = origCardHeight.coerceAtLeast((minSizeDp * density).toInt())
        cv.layoutParams.width = newWidth
        cv.layoutParams.height = newHeight

        applyScaleToChrome()

        val metrics = resources.displayMetrics
        p.x = ((metrics.widthPixels - newWidth) / 2).coerceAtLeast(0)
        p.y = ((metrics.heightPixels - newHeight) / 2).coerceAtLeast(0)
        clampOverlayToScreen(p, newWidth, newHeight)
        windowManager?.updateViewLayout(overlayView, p)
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
