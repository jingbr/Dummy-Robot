package com.example.mocklocation

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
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
 * 坐标系可选：BD09(百度) / GCJ02(高德) / WGS84(原始)，
 * 统一转成 WGS84 后注入系统。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText
    private lateinit var statusText: TextView
    private lateinit var startBtn: Button
    private lateinit var stopBtn: Button

    // 0=BD09(百度), 1=GCJ02(高德), 2=WGS84(原始)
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

        findViewById<Button>(R.id.coordBd09).setOnClickListener { coordType = 0; toast("使用 BD09(百度) 坐标") }
        findViewById<Button>(R.id.coordGcj02).setOnClickListener { coordType = 1; toast("使用 GCJ02(高德) 坐标") }
        findViewById<Button>(R.id.coordWgs84).setOnClickListener { coordType = 2; toast("使用 WGS84(原始) 坐标") }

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
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                100
            )
        }
    }

    /** 检查系统是否已把本 APP 设为「模拟位置信息应用」 */
    private fun isMockLocationAllowed(): Boolean {
        return try {
            val appOps = getSystemService(APP_OPS_SERVICE) as AppOpsManager
            val op = AppOpsManager.OPSTR_MOCK_LOCATION
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(op, Process.myUid(), packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(op, Process.myUid(), packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            true // 部分定制系统查不到，交给后续注入时的 SecurityException 兜底
        }
    }

    /** 按所选坐标系转换为系统需要的 WGS84 */
    private fun resolveWgs84(): Pair<Double, Double>? {
        val lat = latInput.text.toString().trim().toDoubleOrNull()
        val lon = lonInput.text.toString().trim().toDoubleOrNull()
        if (lat == null || lon == null) {
            toast("请输入有效的经纬度（数字）")
            return null
        }
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            toast("纬度范围 -90~90，经度范围 -180~180")
            return null
        }
        val wgs = when (coordType) {
            0 -> CoordTransform.bd09ToWgs84(lat, lon)
            1 -> CoordTransform.gcj02ToWgs84(lat, lon)
            else -> doubleArrayOf(lat, lon)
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

        if (!isMockLocationAllowed()) {
            statusText.text = "未授权为模拟位置应用：\n请点上方按钮进入开发者选项 → 选择模拟位置信息应用 → 选择「模拟定位」"
            toast("请先把本 APP 设为模拟位置应用")
            openMockLocationSettings()
            return
        }

        try {
            MockLocationService.start(this, lat, lon, 0.0)
            isRunning = true
            startBtn.isEnabled = false
            stopBtn.isEnabled = true
            val srcName = when (coordType) { 0 -> "BD09"; 1 -> "GCJ02"; else -> "WGS84" }
            statusText.text = "模拟定位运行中\n输入坐标($srcName): ${latInput.text}, ${lonInput.text}\n已注入 WGS84: $lat, $lon"
            toast("模拟定位已开启")
        } catch (e: Exception) {
            statusText.text = "启动失败：${e.message}"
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
