package com.example.mocklocation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * 虚拟定位核心引擎（逆向自 com.zcshou.service.ServiceGo）。
 *
 * 负责：
 * 1. 在 onCreate 中注册 gps / network 两个 TestProvider
 * 2. 用独立 HandlerThread 持续 setTestProviderLocation 注入伪造位置
 * 3. 伪造完整 Location（精度/海拔/方向/速度/卫星数）
 * 4. onDestroy 时移除 provider 恢复真实定位
 */
class MockLocationService : Service() {

    private lateinit var locationManager: LocationManager
    private var workThread: HandlerThread? = null
    private var workHandler: Handler? = null

    // 当前伪造坐标（WGS84）
    private var mockLat = 0.0
    private var mockLng = 0.0
    private var mockAlt = 0.0
    private var mockSpeed = 0.0f
    private var mockBearing = 0.0f
    private var running = false

    private val pushRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            pushLocation(LocationManager.GPS_PROVIDER, accuracy = 1.0f, satellites = 7)
            pushLocation(LocationManager.NETWORK_PROVIDER, accuracy = 20.0f, satellites = -1)
            workHandler?.postDelayed(this, INTERVAL_MS)
        }
    }

    companion object {
        const val EXTRA_LAT = "LAT_VALUE"
        const val EXTRA_LNG = "LNG_VALUE"
        const val EXTRA_ALT = "ALT_VALUE"
        private const val INTERVAL_MS = 1000L
        private const val CHANNEL_ID = "MOCK_LOCATION_CHANNEL"

        fun start(ctx: Context, lat: Double, lng: Double, alt: Double) {
            val i = Intent(ctx, MockLocationService::class.java).apply {
                putExtra(EXTRA_LAT, lat)
                putExtra(EXTRA_LNG, lng)
                putExtra(EXTRA_ALT, alt)
            }
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, MockLocationService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // 逆向自 ServiceGo.onCreate：先 remove 再 add，保证干净
        removeProvider(LocationManager.GPS_PROVIDER)
        removeProvider(LocationManager.NETWORK_PROVIDER)
        addProvider(LocationManager.GPS_PROVIDER)
        addProvider(LocationManager.NETWORK_PROVIDER)

        // 独立后台线程推送位置
        workThread = HandlerThread("MockLocationThread").also { it.start() }
        workHandler = Handler(workThread!!.looper)

        running = true
        startForegroundWithNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 逆向自 ServiceGo.onStartCommand：接收坐标
        mockLat = intent?.getDoubleExtra(EXTRA_LAT, mockLat) ?: mockLat
        mockLng = intent?.getDoubleExtra(EXTRA_LNG, mockLng) ?: mockLng
        mockAlt = intent?.getDoubleExtra(EXTRA_ALT, mockAlt) ?: mockAlt
        Log.i("MockLocationService", "开始模拟定位 lat=$mockLat lng=$mockLng")
        workHandler?.post(pushRunnable)
        return START_STICKY
    }

    private fun addProvider(provider: String) {
        try {
            locationManager.addTestProvider(
                provider,
                false, false, false, false,
                true, true, true, true,
                1, 1
            )
            locationManager.setTestProviderEnabled(provider, true)
        } catch (e: SecurityException) {
            Log.e("MockLocationService", "addTestProvider $provider 失败，请在开发者选项中授权本APP为模拟位置应用", e)
        }
    }

    private fun removeProvider(provider: String) {
        try {
            if (locationManager.getProvider(provider) != null) {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            }
        } catch (_: Exception) {
        }
    }

    /** 构造并推送一条伪造位置（逆向自 ServiceGo.u / v） */
    private fun pushLocation(provider: String, accuracy: Float, satellites: Int) {
        try {
            val loc = Location(provider).apply {
                latitude = mockLat
                longitude = mockLng
                altitude = mockAlt
                this.accuracy = accuracy
                bearing = mockBearing
                speed = mockSpeed
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                if (satellites > 0) {
                    extras = android.os.Bundle().apply { putInt("satellites", satellites) }
                }
            }
            locationManager.setTestProviderLocation(provider, loc)
        } catch (e: Exception) {
            Log.e("MockLocationService", "setTestProviderLocation $provider 失败", e)
        }
    }

    private fun startForegroundWithNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID, "模拟定位服务", NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("模拟定位运行中")
            .setContentText("纬度 $mockLat, 经度 $mockLng")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
        startForeground(1, notification)
    }

    override fun onDestroy() {
        running = false
        workHandler?.removeCallbacks(pushRunnable)
        workThread?.quit()
        workThread = null
        removeProvider(LocationManager.GPS_PROVIDER)
        removeProvider(LocationManager.NETWORK_PROVIDER)
        Log.i("MockLocationService", "模拟定位已停止，恢复真实定位")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
