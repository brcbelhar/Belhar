package com.nikhil.belhar.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nikhil.belhar.R

class CallerIdService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private lateinit var lifecycleOwner: ServiceLifecycleOwner
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var viewModel: CallViewModel
    private var isOverlayAdded = false

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "CallerIdServiceChannel"
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onCreate() {
        super.onCreate()
        Log.d("CallerIdService", "onCreate")
        lifecycleOwner = ServiceLifecycleOwner()
        lifecycleOwner.create()

        val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
        viewModel = ViewModelProvider(lifecycleOwner, factory)[CallViewModel::class.java]

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

        @Suppress("DEPRECATION")
        flags = flags or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        val contextWrapper = ContextThemeWrapper(applicationContext, R.style.Theme_Belhar)
        overlayView = ComposeView(contextWrapper).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                com.nikhil.belhar.ui.theme.BelharTheme {
                    CallerIdScreen(
                        viewModel = viewModel,
                        onClose = { stopSelf() }
                    )
                }
            }
        }
        lifecycleOwner.resume()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("CallerIdService", "onStartCommand")
        
        if (!Settings.canDrawOverlays(this)) {
            Log.e("CallerIdService", "Overlay permission not granted. Stopping.")
            stopSelf()
            return START_NOT_STICKY
        }

        // Start foreground immediately to satisfy Android requirements
        createNotificationChannel()
        val notification = createSilentNotification()
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL)
                } catch (e: Exception) {
                    Log.w("CallerIdService", "phoneCall foreground service type rejected, fallback to default", e)
                    try {
                        startForeground(NOTIFICATION_ID, notification)
                    } catch (e2: Exception) {
                        Log.e("CallerIdService", "default startForeground fallback failed", e2)
                    }
                }
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e("CallerIdService", "Failed to start foreground service", e)
        }

        val name = intent?.getStringExtra("callerName")
        val school = intent?.getStringExtra("schoolName")
        val head = intent?.getStringExtra("headOfSchool")
        val mobile = intent?.getStringExtra("mobileNumber")
        
        viewModel.updateCallerInfo(name, school, head, mobile)

        try {
            if (overlayView != null && !isOverlayAdded) {
                windowManager.addView(overlayView, params)
                isOverlayAdded = true
                Log.d("CallerIdService", "Overlay added to window")
            }
        } catch (e: Exception) {
            Log.e("CallerIdService", "Error adding view to window", e)
        }

        return START_STICKY
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Caller ID Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun createSilentNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Caller ID Active")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d("CallerIdService", "onDestroy")
        if (overlayView != null && isOverlayAdded) {
            try {
                windowManager.removeView(overlayView)
                isOverlayAdded = false
            } catch (e: Exception) {
                Log.e("CallerIdService", "Error removing overlay", e)
            }
        }
        lifecycleOwner.destroy()
    }
}
