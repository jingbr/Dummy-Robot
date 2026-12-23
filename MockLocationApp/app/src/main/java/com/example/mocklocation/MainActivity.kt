package com.example.mocklocation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

/**
 * 手动输入经纬度并模拟手机定位的 APP。
 *
 * 原理：通过 LocationManager.addTestProvider + setTestProviderLocation，
 * 把用户输入的经纬度作为 GPS / 网络位置注入系统，所有读取位置的 APP 都会看到这个假位置。
 *
 * 使用前必须在系统「开发者选项 -> 选择模拟位置信息应用」里把本 APP 设为模拟位置应用。
 */
class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText
    private lateinit var statusText: TextView
    private lateinit var startBtn: Button
    private lateinit var stopBtn: Button

    private lateinit var locationManager: LocationManager
    private var isMocking = false
    private val handler = Handler(Looper.getMainLooper())

    // 每 1 秒重发一次模拟位置，保证其它 APP 持续读到该位置
    private val mockRunnable = object : Runnable {
        override fun run() {
            if (isMocking) {
                pushMockLocation()
                handler.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        latInput = findViewById(R.id.latInput)
        lonInput = findViewById(R.id.lonInput)
        statusText = findViewById(R.id.statusText)
        startBtn = findViewById(R.id.startBtn)
        stopBtn = findViewById(R.id.stopBtn)

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        startBtn.setOnClickListener { startMocking() }
        stopBtn.setOnClickListener { stopMocking() }
        findViewById<Button>(R.id.openDevSettingsBtn).setOnClickListener { openMockLocationSettings() }

        // 快捷城市按钮
        findViewById<Button>(R.id.cityBeijing).setOnClickListener { setPreset(39.9042, 116.4074) }
        findViewById<Button>(R.id.cityShanghai).setOnClickListener { setPreset(31.2304, 121.4737) }
        findViewById<Button>(R.id.cityGuangzhou).setOnClickListener { setPreset(23.1291, 113.2644) }
        findViewById<Button>(R.id.cityNewYork).setOnClickListener { setPreset(40.7128, -74.0060) }
        findViewById<Button>(R.id.cityTokyo).setOnClickListener { setPreset(35.6812, 139.7671) }
    }

    private fun setPreset(lat: Double, lon: Double) {
        latInput.setText(lat.toString())
        lonInput.setText(lon.toString())
    }

    /** 打开系统「开发者选项 -> 模拟位置应用」设置页，引导用户授权 */
    private fun openMockLocationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(this, "无法打开开发者选项，请手动进入系统设置", Toast.LENGTH_LONG).show()
        }
    }

    private fun parseLatLon(): Pair<Double, Double>? {
        val lat = latInput.text.toString().trim().toDoubleOrNull()
        val lon = lonInput.text.toString().trim().toDoubleOrNull()
        if (lat == null || lon == null) {
            Toast.makeText(this, "请输入有效的经纬度（数字）", Toast.LENGTH_SHORT).show()
            return null
        }
        if (lat < -90 || lat > 90) {
            Toast.makeText(this, "纬度范围应为 -90 ~ 90", Toast.LENGTH_SHORT).show()
            return null
        }
        if (lon < -180 || lon > 180) {
            Toast.makeText(this, "经度范围应为 -180 ~ 180", Toast.LENGTH_SHORT).show()
            return null
        }
        return Pair(lat, lon)
    }

    private fun startMocking() {
        val coords = parseLatLon() ?: return

        // 申请定位权限
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                100
            )
            Toast.makeText(this, "请先授予定位权限", Toast.LENGTH_LONG).show()
            return
        }

        try {
            // 为 GPS 和 NETWORK 两个 provider 都注册模拟位置，兼容性最好
            registerProvider(LocationManager.GPS_PROVIDER)
            registerProvider(LocationManager.NETWORK_PROVIDER)

            isMocking = true
            startBtn.isEnabled = false
            stopBtn.isEnabled = true
            statusText.text = "正在模拟定位：纬度 ${coords.first}, 经度 ${coords.second}"

            handler.post(mockRunnable)
            Toast.makeText(this, "模拟定位已开启", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            isMocking = false
            statusText.text = "权限不足：请先在「开发者选项」中把本 APP 设为模拟位置应用"
            Toast.makeText(this, "请先在开发者选项中授权本 APP 为模拟位置应用", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            statusText.text = "启动失败：${e.message}"
        }
    }

    private fun registerProvider(provider: String) {
        // 若已存在则先移除
        try {
            locationManager.removeTestProvider(provider)
        } catch (_: Exception) {
        }
        locationManager.addTestProvider(
            provider,
            false, false, false, false,
            true, true, true, true,
            1, 1
        )
        locationManager.setTestProviderEnabled(provider, true)
    }

    private fun pushMockLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return

        val coords = parseLatLon() ?: return
        val (lat, lon) = coords

        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                val loc = Location(provider).apply {
                    latitude = lat
                    longitude = lon
                    altitude = 0.0
                    accuracy = 1.0f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
                }
                locationManager.setTestProviderLocation(provider, loc)
            } catch (_: Exception) {
            }
        }
    }

    private fun stopMocking() {
        isMocking = false
        handler.removeCallbacks(mockRunnable)

        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            } catch (_: Exception) {
            }
        }

        startBtn.isEnabled = true
        stopBtn.isEnabled = false
        statusText.text = "模拟定位已关闭，定位恢复正常"
        Toast.makeText(this, "模拟定位已关闭", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isMocking) stopMocking()
    }

    // LocationListener 占位（预留，当前未注册监听）
    override fun onLocationChanged(location: Location) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
}
