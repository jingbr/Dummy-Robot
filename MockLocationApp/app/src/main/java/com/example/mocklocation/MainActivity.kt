package com.example.mocklocation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

/**
 * 主界面：手动输入经纬度 -> 启动 MockLocationService 前台服务注入模拟定位。
 *
 * 参考 GoGoGo (com.zcshou.gogogo) 逆向实现：
 * - 坐标可选 BD09(百度)/GCJ02(高德)/WGS84(原始) 三种，统一转成 WGS84 注入系统
 * - 通过前台 Service 持续推送，保证其它 APP 持续读到该位置
 */
class MainActivity : AppCompatActivity() {

    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText
    private lateinit var statusText: TextView
    private lateinit var startBtn: Button
    private lateinit var stopBtn: Button

    // 坐标系选择：0=BD09(百度), 1=GCJ02(高德), 2=WGS84(原始)
    private var coordType = 0
    private var isRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        latInput = findViewById(R.id.latInput)
        lonInput = findViewById(R.id.lonInput)
        statusText = findViewById(R.id.statusText)
        startBtn = findViewById(R.id.startBtn)
        stopBtn = findViewById(R.id.stopBtn)

        startBtn.setOnClickListener { startMocking() }
        stopBtn.setOnClickListener { stopMocking() }
        findViewById<Button>(R.id.openDevSettingsBtn).setOnClickListener { openMockLocationSettings() }

        // 坐标系切换
        findViewById<Button>(R.id.coordBd09).setOnClickListener { coordType = 0; toast("使用 BD09(百度) 坐标") }
        findViewById<Button>(R.id.coordGcj02).setOnClickListener { coordType = 1; toast("使用 GCJ02(高德) 坐标") }
        findViewById<Button>(R.id.coordWgs84).setOnClickListener { coordType = 2; toast("使用 WGS84(原始) 坐标") }

        // 快捷城市（默认填百度 BD09 坐标）
        findViewById<Button>(R.id.cityBeijing).setOnClickListener { setPreset(39.914889, 116.403874) }
        findViewById<Button>(R.id.cityShanghai).setOnClickListener { setPreset(31.236629, 121.287602) }
        findViewById<Button>(R.id.cityGuangzhou).setOnClickListener { setPreset(23.133974, 113.23715) }
        findViewById<Button>(R.id.cityNewYork).setOnClickListener { setPreset(40.7128, -74.0060) }
        findViewById<Button>(R.id.cityTokyo).setOnClickListener { setPreset(35.700941, 139.763215) }

        ensurePermissions()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun setPreset(lat: Double, lon: Double) {
        latInput.setText(lat.toString())
        lonInput.setText(lon.toString())
    }

    private fun openMockLocationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: Exception) {
            toast("无法打开开发者选项，请手动进入系统设置")
        }
    }

    private fun ensurePermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                100
            )
        }
        // Android 12+ 需要悬浮窗权限（用于前台服务通知交互，可选）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            toast("建议授予悬浮窗权限以显示前台服务")
        }
    }

    /** 把界面输入的坐标按所选坐标系转换成系统需要的 WGS84 */
    private fun resolveWgs84(): Pair<Double, Double>? {
        val lat = latInput.text.toString().trim().toDoubleOrNull()
        val lon = lonInput.text.toString().trim().toDoubleOrNull()
        if (lat == null || lon == null) {
            toast("请输入有效的经纬度（数字）")
            return null
        }
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            toast("纬度 -90~90, 经度 -180~180")
            return null
        }
        val wgs = when (coordType) {
            0 -> CoordTransform.bd09ToWgs84(lat, lon)   // BD09 -> WGS84
            1 -> CoordTransform.gcj02ToWgs84(lat, lon)  // GCJ02 -> WGS84
            else -> doubleArrayOf(lat, lon)              // 已是 WGS84
        }
        return Pair(wgs[0], wgs[1])
    }

    private fun startMocking() {
        val wgs = resolveWgs84() ?: return
        val (lat, lon) = wgs

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            toast("请先授予定位权限")
            ensurePermissions()
            return
        }

        try {
            MockLocationService.start(this, lat, lon, 0.0)
            isRunning = true
            startBtn.isEnabled = false
            stopBtn.isEnabled = true
            val srcName = when (coordType) { 0 -> "BD09"; 1 -> "GCJ02"; else -> "WGS84" }
            statusText.text = "模拟定位运行中\n输入坐标($srcName): ${latInput.text}, ${lonInput.text}\n已注入WGS84: $lat, $lon"
            toast("模拟定位已开启")
        } catch (e: Exception) {
            statusText.text = "启动失败：${e.message}\n请确认已在开发者选项中把本APP设为模拟位置应用"
        }
    }

    private fun stopMocking() {
        MockLocationService.stop(this)
        isRunning = false
        startBtn.isEnabled = true
        stopBtn.isEnabled = false
        statusText.text = "模拟定位已关闭，定位恢复正常"
        toast("模拟定位已关闭")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isRunning) MockLocationService.stop(this)
    }
}
