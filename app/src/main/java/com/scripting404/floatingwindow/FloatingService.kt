package com.scripting404.floatingwindow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class FloatingService : Service() {
    private lateinit var windowManager: WindowManager
    private var root: LinearLayout? = null
    private var expanded = false
    private var params: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(41, buildNotification())
        if (Settings.canDrawOverlays(this)) showLauncher()
        else stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root == null && Settings.canDrawOverlays(this)) showLauncher()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "floating_window",
                "Floating Window",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, "floating_window")
        } else Notification.Builder(this)
        return builder.setContentTitle("Floating Window aktif")
            .setContentText("Launcher mengambang sedang berjalan.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
    }

    private fun showLauncher() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = rounded(0xF0182033.toInt(), 22)
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(4), dp(8))
        }
        val heading = TextView(this).apply {
            text = "  FLOATING  •  APPS"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val close = TextView(this).apply {
            text = "×"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFB4B4.toInt())
            setPadding(dp(12), 0, dp(8), 0)
            setOnClickListener { stopSelf() }
        }
        header.addView(heading, LinearLayout.LayoutParams(0, dp(40), 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(40), dp(40)))
        header.setOnTouchListener(DragTouchListener())
        panel.addView(header)

        val toggle = TextView(this).apply {
            text = "  ▦   Buka / tutup daftar aplikasi"
            textSize = 14f
            setTextColor(0xFFE8EEFF.toInt())
            setPadding(dp(10), dp(12), dp(10), dp(12))
            background = rounded(0xFF263653.toInt(), 14)
            setOnClickListener { toggleApps(panel) }
        }
        panel.addView(toggle)

        val grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(8)
            horizontalSpacing = dp(6)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            visibility = View.GONE
            adapter = AppAdapter(this@FloatingService)
        }
        panel.addView(grid, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(310)
        ).apply { topMargin = dp(8) })

        val wmType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val lp = WindowManager.LayoutParams(
            dp(260),
            WindowManager.LayoutParams.WRAP_CONTENT,
            wmType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(100)
        }

        try {
            windowManager.addView(panel, lp)
            root = panel
            params = lp
            panel.tag = grid
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun toggleApps(panel: LinearLayout) {
        val grid = panel.tag as? GridView ?: return
        expanded = !expanded
        grid.visibility = if (expanded) View.VISIBLE else View.GONE
        panel.requestLayout()
    }

    private inner class DragTouchListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val lp = params ?: return false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX - (event.rawX - touchX).toInt()
                    lp.y = startY + (event.rawY - touchY).toInt()
                    try { windowManager.updateViewLayout(root, lp) } catch (_: Exception) {}
                    return true
                }
            }
            return event.action == MotionEvent.ACTION_UP
        }
    }

    private inner class AppAdapter(private val context: Context) : BaseAdapter() {
        private val apps = run {
            val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        }

        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup?): View {
            val item = apps[position]
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(7))
                background = rounded(0xFF202D45.toInt(), 12)
            }
            val icon = ImageView(context).apply {
                setImageDrawable(item.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            cell.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))
            val label = TextView(context).apply {
                text = item.loadLabel(packageManager).toString()
                textSize = 10f
                gravity = Gravity.CENTER
                maxLines = 2
                setTextColor(Color.WHITE)
                setPadding(0, dp(4), 0, 0)
            }
            cell.addView(label, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32)
            ))
            cell.setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(item.activityInfo.packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { if (launch != null) startActivity(launch) } catch (_: Exception) {}
            }
            return cell
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        try { root?.let { windowManager.removeView(it) } } catch (_: Exception) {}
        root = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
