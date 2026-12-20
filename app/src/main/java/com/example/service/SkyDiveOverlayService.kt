package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.ui.components.AnnotationOverlayCanvas
import com.example.ui.components.FloatingDockContent
import com.example.ui.components.SafetyReviewCard
import com.example.ui.theme.SkyDiveTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "SkyDiveOverlayService"
private const val CHANNEL_ID = "skydive_session_channel"
private const val NOTIFICATION_ID = 4201

class SkyDiveOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private lateinit var controller: SkyDiveSessionController
    private val serviceScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )
    private var safetyObserverJob: kotlinx.coroutines.Job? = null

    private var annotationOverlayView: ComposeView? = null
    private var dockOverlayView: ComposeView? = null
    private var safetyOverlayView: ComposeView? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        com.example.ensureFirebaseInitialized(this)
        controller = SkyDiveSessionController.getInstance(this)
        createNotificationChannel()
        observeSafetyOverlay()
    }

    private fun observeSafetyOverlay() {
        safetyObserverJob?.cancel()
        safetyObserverJob = serviceScope.launch {
            controller.state.collect { st ->
                val pending = st.pendingSafety
                if (pending != null && Settings.canDrawOverlays(this@SkyDiveOverlayService)) {
                    attachSafetyOverlay()
                } else {
                    detachSafetyOverlay()
                }
            }
        }
    }

    private fun attachSafetyOverlay() {
        if (safetyOverlayView != null) return
        val safetyParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        )
        safetyOverlayView = buildComposeView {
            val st by controller.state.collectAsState()
            val req = st.pendingSafety
            if (req != null) {
                SkyDiveTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SafetyReviewCard(
                            request = req,
                            onAllowOnce = controller::allowPendingSafetyAction,
                            onCancel = controller::cancelPendingSafetyAction,
                        )
                    }
                }
            }
        }
        try {
            windowManager.addView(safetyOverlayView, safetyParams)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach safety overlay", e)
            safetyOverlayView = null
        }
    }

    private fun detachSafetyOverlay() {
        safetyOverlayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        safetyOverlayView = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                controller.emergencyStop("Notification Stop")
                ScreenCaptureService.stop(this)
                controller.captureManager.stop()
                controller.setDockVisible(false)
                controller.refreshPermissions()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_HIDE_DOCK -> {
                removeOverlays()
                controller.setDockVisible(false)
                return START_STICKY
            }

            else -> {
                if (!startForegroundSpecialUse()) {
                    controller.showToast("Could not launch floating dock notification")
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (Settings.canDrawOverlays(this)) {
                    attachOverlays()
                    controller.setDockVisible(true)
                } else {
                    controller.showToast("Enable 'Draw Over Apps' to show the floating dock")
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundSpecialUse(): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Foreground start error", e)
            false
        }
    }

    private fun attachOverlays() {
        if (annotationOverlayView == null) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            annotationOverlayView = buildComposeView {
                val state by controller.state.collectAsState()
                val settings by controller.settings.collectAsState()
                SkyDiveTheme {
                    AnnotationOverlayCanvas(
                        marks = state.overlayMarks,
                        palette = settings.overlayPalette,
                        cursor = state.cursor,
                    )
                }
            }
            windowManager.addView(annotationOverlayView, params)
        }

        if (dockOverlayView == null) {
            val dockParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = 64
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }

            dockOverlayView = buildComposeView {
                val state by controller.state.collectAsState()
                SkyDiveTheme {
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        FloatingDockContent(
                            state = state,
                            onSetMode = controller::setMode,
                            onToggleMic = controller::toggleMic,
                            onToggleText = controller::toggleTextInput,
                            onSubmitPrompt = { controller.submitPrompt(it) },
                            onClearMarks = controller::clearMarks,
                            onToggleTimeline = controller::toggleTimeline,
                            onOpenSettings = {
                                val openIntent = Intent(this@SkyDiveOverlayService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                                }
                                startActivity(openIntent)
                            },
                            onStartStop = {
                                if (state.isRunning) {
                                    controller.emergencyStop("Dock Stop")
                                } else {
                                    controller.startSession(sandboxMode = !controller.captureManager.isActive)
                                }
                            },
                            onCloseDock = {
                                removeOverlays()
                                controller.setDockVisible(false)
                                stopSelf()
                            },
                            onToggleCursor = controller::toggleCursor,
                        )
                    }
                }
            }.apply {
                attachVerticalDragListener(this, dockParams)
            }
            windowManager.addView(dockOverlayView, dockParams)
        }
    }

    private fun attachVerticalDragListener(view: View, params: WindowManager.LayoutParams) {
        var initialY = 0
        var initialTouchY = 0f
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    dragging = false
                    false
                }

                MotionEvent.ACTION_MOVE -> {
                    val deltaY = event.rawY - initialTouchY
                    if (abs(deltaY) > 18f) {
                        dragging = true
                        params.y = (initialY - deltaY.toInt()).coerceIn(24, 900)
                        try {
                            windowManager.updateViewLayout(view, params)
                        } catch (_: Exception) {
                        }
                    }
                    dragging
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging
                else -> false
            }
        }
    }

    private fun buildComposeView(content: @androidx.compose.runtime.Composable () -> Unit): ComposeView {
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@SkyDiveOverlayService)
            setViewTreeViewModelStoreOwner(this@SkyDiveOverlayService)
            setViewTreeSavedStateRegistryOwner(this@SkyDiveOverlayService)
            setContent(content)
        }
    }

    private fun removeOverlays() {
        listOf(annotationOverlayView, dockOverlayView, safetyOverlayView).forEach { view ->
            if (view != null) {
                try {
                    windowManager.removeView(view)
                } catch (_: Exception) {
                }
            }
        }
        annotationOverlayView = null
        dockOverlayView = null
        safetyOverlayView = null
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SkyDiveOverlayService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Floating dock ready · tap Stop anytime to halt")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_session),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_session_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        safetyObserverJob?.cancel()
        safetyObserverJob = null
        removeOverlays()
        controller.setDockVisible(false)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_SHOW_DOCK = "com.example.action.SHOW_DOCK"
        const val ACTION_HIDE_DOCK = "com.example.action.HIDE_DOCK"
        const val ACTION_STOP_ALL = "com.example.action.STOP_ALL"

        fun showDock(context: Context) {
            val intent = Intent(context, SkyDiveOverlayService::class.java).apply {
                action = ACTION_SHOW_DOCK
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopAll(context: Context) {
            val intent = Intent(context, SkyDiveOverlayService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            context.startService(intent)
        }
    }
}
