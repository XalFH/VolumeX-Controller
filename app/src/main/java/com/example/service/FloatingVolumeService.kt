package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.TileService
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioController
import com.example.data.AppPreferences
import com.example.data.PreferencesRepository
import com.example.data.VolumeStreamType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lightweight Foreground Service hosting:
 * 1) Persistent notification controls (optional)
 * 2) Draggable floating volume button + compact expandable panel (optional, requires overlay permission)
 */
class FloatingVolumeService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var audioController: AudioController
    private lateinit var repository: PreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentPrefs = AppPreferences()
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelPercentText: TextView? = null
    private var panelProgressBar: ProgressBar? = null
    private var panelMuteButton: ImageButton? = null
    private var bubblePercentBadge: TextView? = null

    private var isPanelExpanded = false
    private var isReceiverRegistered = false
    private var isObserverRegistered = false

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshAllDisplays()
        }
    }

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            refreshAllDisplays()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioController = AudioController(this)
        repository = PreferencesRepository(this)

        NotificationHelper.ensureChannel(this)
        startForegroundSafely()
        registerSystemSync()

        serviceScope.launch {
            repository.preferencesFlow.collectLatest { prefs ->
                currentPrefs = prefs
                syncUiWithPreferences(prefs)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_REFRESH -> refreshAllDisplays()
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        startForegroundSafely()
        serviceScope.launch {
            val prefs = repository.getPreferences()
            currentPrefs = prefs
            syncUiWithPreferences(prefs)
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampBubbleInsideScreen()
        if (isPanelExpanded) {
            updatePanelPosition()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        removePanel()
        removeBubble()
        unregisterSystemSync()
        super.onDestroy()
    }

    private fun startForegroundSafely() {
        val notification = NotificationHelper.buildNotification(this, audioController)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NotificationHelper.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NotificationHelper.NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Gracefully avoid crashing if system blocks FGS start while backgrounded
        }
    }

    private fun syncUiWithPreferences(prefs: AppPreferences) {
        val canDraw = Settings.canDrawOverlays(this)
        val wantsBubble = prefs.floatingEnabled && canDraw
        val wantsNotif = prefs.notificationEnabled

        if (!wantsBubble && !wantsNotif) {
            stopSelf()
            return
        }

        if (wantsBubble) {
            if (bubbleView == null) {
                createBubble(prefs)
            } else {
                applyBubbleAppearance(prefs)
            }
        } else {
            removePanel()
            removeBubble()
        }

        refreshAllDisplays()
    }

    private fun registerSystemSync() {
        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(AudioController.ACTION_VOLUME_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                this,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isReceiverRegistered = true
        }
        if (!isObserverRegistered) {
            contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
            isObserverRegistered = true
        }
    }

    private fun unregisterSystemSync() {
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(volumeReceiver)
            } catch (_: Exception) {
            }
            isReceiverRegistered = false
        }
        if (isObserverRegistered) {
            try {
                contentResolver.unregisterContentObserver(volumeObserver)
            } catch (_: Exception) {
            }
            isObserverRegistered = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubble(prefs: AppPreferences) {
        if (!Settings.canDrawOverlays(this) || bubbleView != null) return

        val sizePx = dp(prefs.floatingSizeDp)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = ContextCompat.getDrawable(context, R.drawable.bg_floating_bubble)
            alpha = prefs.floatingOpacity
            elevation = dp(8).toFloat()
            contentDescription = getString(R.string.cd_floating_bubble)
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_tile_volume)
            setColorFilter(Color.parseColor("#2563EB"))
            val iconSize = (sizePx * 0.44f).toInt().coerceAtLeast(dp(20))
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        val badge = TextView(this).apply {
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        container.addView(icon)
        container.addView(badge)
        bubblePercentBadge = badge

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.floatingPosX
            y = prefs.floatingPosY
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            val p = bubbleParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = p.x
                    initialY = p.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        val (maxW, maxH) = screenBounds()
                        p.x = (initialX + dx).coerceIn(0, (maxW - p.width).coerceAtLeast(0))
                        p.y = (initialY + dy).coerceIn(dp(24), (maxH - p.height - dp(24)).coerceAtLeast(dp(24)))
                        try {
                            windowManager.updateViewLayout(container, p)
                            if (isPanelExpanded) updatePanelPosition()
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (currentPrefs.vibrationEnabled) audioController.vibrateLight()
                        togglePanel()
                    } else {
                        val saveX = p.x
                        val saveY = p.y
                        serviceScope.launch {
                            repository.setFloatingPosition(saveX, saveY)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            bubbleView = container
            bubbleParams = params
            clampBubbleInsideScreen()
            refreshAllDisplays()
        } catch (_: Exception) {
            bubbleView = null
            bubbleParams = null
        }
    }

    private fun applyBubbleAppearance(prefs: AppPreferences) {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val sizePx = dp(prefs.floatingSizeDp)
        params.width = sizePx
        params.height = sizePx
        view.alpha = prefs.floatingOpacity
        if (view is LinearLayout && view.childCount > 0) {
            val icon = view.getChildAt(0)
            val iconSize = (sizePx * 0.44f).toInt().coerceAtLeast(dp(20))
            icon.layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        try {
            windowManager.updateViewLayout(view, params)
            clampBubbleInsideScreen()
        } catch (_: Exception) {
        }
    }

    private fun togglePanel() {
        if (isPanelExpanded) removePanel() else showPanel()
    }

    private fun showPanel() {
        if (!Settings.canDrawOverlays(this) || panelView != null) return

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_floating_panel)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dp(12).toFloat()
        }

        // Header Row: title + percentage + open app + close
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val title = TextView(this).apply {
            text = getString(R.string.floating_panel_title)
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val pctText = TextView(this).apply {
            setTextColor(Color.parseColor("#2563EB"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(8), 0)
        }
        panelPercentText = pctText

        val openBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_open_app)
            setColorFilter(Color.parseColor("#64748B"))
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = getString(R.string.floating_open_app)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener {
                removePanel()
                val intent = Intent(this@FloatingVolumeService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(intent)
            }
        }

        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#64748B"))
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = getString(R.string.cd_floating_close)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { removePanel() }
        }

        header.addView(title)
        header.addView(pctText)
        header.addView(openBtn)
        header.addView(closeBtn)

        // Progress bar
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(6),
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(12)
            }
            val bgClip = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(6).toFloat()
                setColor(Color.parseColor("#E2E8F0"))
            }
            val fillClip = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(6).toFloat()
                setColor(Color.parseColor("#2563EB"))
            }
            progressDrawable = android.graphics.drawable.LayerDrawable(
                arrayOf(bgClip, android.graphics.drawable.ClipDrawable(fillClip, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL))
            )
        }
        panelProgressBar = progress

        // Controls row: -  |  Mute  |  +
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val btnDown = makeCircleButton(
            R.drawable.ic_minus,
            R.drawable.bg_floating_btn,
            Color.parseColor("#0F172A"),
            getString(R.string.cd_volume_down),
        ) {
            audioController.stepVolume(VolumeStreamType.MEDIA, -1)
            if (currentPrefs.vibrationEnabled) audioController.vibrateLight()
            refreshAllDisplays()
        }

        val btnMute = makeCircleButton(
            R.drawable.ic_volume_off,
            R.drawable.bg_floating_btn_accent,
            Color.WHITE,
            getString(R.string.cd_mute_toggle),
        ) {
            serviceScope.launch {
                val before = audioController.getStreamState(VolumeStreamType.MEDIA)
                val fallback = repository.getLastUnmutedVolume(VolumeStreamType.MEDIA)
                if (!before.isMuted && before.current > 0) {
                    repository.saveLastUnmutedVolume(VolumeStreamType.MEDIA, before.current)
                }
                audioController.toggleMute(VolumeStreamType.MEDIA, fallback)
                if (currentPrefs.vibrationEnabled) audioController.vibrateLight()
                refreshAllDisplays()
            }
        }
        panelMuteButton = btnMute

        val btnUp = makeCircleButton(
            R.drawable.ic_plus,
            R.drawable.bg_floating_btn,
            Color.parseColor("#0F172A"),
            getString(R.string.cd_volume_up),
        ) {
            audioController.stepVolume(VolumeStreamType.MEDIA, +1)
            if (currentPrefs.vibrationEnabled) audioController.vibrateLight()
            refreshAllDisplays()
        }

        val spacer1 = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(16), 1) }
        val spacer2 = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(16), 1) }
        controls.addView(btnDown)
        controls.addView(spacer1)
        controls.addView(btnMute)
        controls.addView(spacer2)
        controls.addView(btnUp)

        panel.addView(header)
        panel.addView(progress)
        panel.addView(controls)

        val panelWidth = dp(248)
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        panelView = panel
        panelParams = params
        isPanelExpanded = true
        positionPanelParams(params)

        try {
            windowManager.addView(panel, params)
            refreshAllDisplays()
        } catch (_: Exception) {
            panelView = null
            panelParams = null
            isPanelExpanded = false
        }
    }

    private fun makeCircleButton(
        iconRes: Int,
        bgRes: Int,
        iconTint: Int,
        desc: String,
        onClick: () -> Unit,
    ): ImageButton = ImageButton(this).apply {
        setImageResource(iconRes)
        setColorFilter(iconTint)
        background = ContextCompat.getDrawable(context, bgRes)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = desc
        layoutParams = LinearLayout.LayoutParams(dp(50), dp(50))
        setOnClickListener { onClick() }
    }

    private fun positionPanelParams(params: WindowManager.LayoutParams) {
        val (maxW, maxH) = screenBounds()
        val bp = bubbleParams
        val targetX = if (bp != null) {
            val centered = bp.x + (bp.width / 2) - (params.width / 2)
            centered.coerceIn(dp(12), (maxW - params.width - dp(12)).coerceAtLeast(dp(12)))
        } else {
            ((maxW - params.width) / 2).coerceAtLeast(dp(12))
        }
        val estimatedPanelHeight = dp(148)
        val targetY = if (bp != null) {
            val below = bp.y + bp.height + dp(10)
            if (below + estimatedPanelHeight < maxH - dp(24)) {
                below
            } else {
                (bp.y - estimatedPanelHeight - dp(10)).coerceAtLeast(dp(36))
            }
        } else {
            dp(140)
        }
        params.x = targetX
        params.y = targetY
    }

    private fun updatePanelPosition() {
        val view = panelView ?: return
        val params = panelParams ?: return
        positionPanelParams(params)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun clampBubbleInsideScreen() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val (maxW, maxH) = screenBounds()
        params.x = params.x.coerceIn(0, (maxW - params.width).coerceAtLeast(0))
        params.y = params.y.coerceIn(dp(24), (maxH - params.height - dp(24)).coerceAtLeast(dp(24)))
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun removePanel() {
        panelView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        panelView = null
        panelParams = null
        panelPercentText = null
        panelProgressBar = null
        panelMuteButton = null
        isPanelExpanded = false
    }

    private fun removeBubble() {
        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
        bubbleParams = null
        bubblePercentBadge = null
    }

    private fun refreshAllDisplays() {
        val media = audioController.getStreamState(VolumeStreamType.MEDIA)
        val muted = media.isMuted || media.percent == 0

        bubblePercentBadge?.text = if (muted) "0%" else "${media.percent}%"
        panelPercentText?.text = if (muted) getString(R.string.label_muted) else "${media.percent}%"
        panelProgressBar?.progress = media.percent
        panelMuteButton?.setImageResource(
            if (muted) R.drawable.ic_tile_volume else R.drawable.ic_volume_off
        )

        NotificationHelper.updateNotification(this, audioController)
        try {
            TileService.requestListeningState(
                this,
                ComponentName(this, VolumeQuickTileService::class.java),
            )
        } catch (_: Exception) {
        }
    }

    private fun screenBounds(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()

    companion object {
        const val ACTION_REFRESH = "com.volumex.controller.ACTION_REFRESH"
        const val ACTION_STOP = "com.volumex.controller.ACTION_STOP"

        fun startOrSync(context: Context, prefs: AppPreferences) {
            val canDraw = Settings.canDrawOverlays(context)
            val shouldRun = (prefs.floatingEnabled && canDraw) || prefs.notificationEnabled
            val intent = Intent(context, FloatingVolumeService::class.java)
            if (shouldRun) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }

        fun requestUiRefresh(context: Context) {
            val intent = Intent(context, FloatingVolumeService::class.java).apply {
                action = ACTION_REFRESH
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // Service may not be running; safe to ignore
            }
        }
    }
}
