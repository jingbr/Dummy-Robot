package com.example.mocklocation

import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.math.atan2

/**
 * 坐标系转换工具（逆向自 GoGoGo 的 C0.j 实现）。
 *
 * 系统 LocationManager 使用的是 WGS84 坐标系；
 * 百度地图使用 BD09LL，高德/腾讯使用 GCJ02。
 * 因此把用户选定的 BD09/GCJ02 坐标转成 WGS84 后再注入系统，
 * 其它 APP 读到的位置才与地图上显示的位置一致。
 */
object CoordTransform {

    private const val PI = 3.1415926535897932384626
    private const val A = 6378245.0                       // 长半轴
    private const val EE = 0.00669342162296594323        // 偏心率平方
    private const val X_PI = PI * 3000.0 / 180.0

    /** 是否在中国境外（境外不做偏移纠偏） */
    private fun outOfChina(lat: Double, lon: Double): Boolean {
        if (lon < 72.004 || lon > 137.8347) return true
        if (lat < 0.8293 || lat > 55.8271) return true
        return false
    }

    private fun transformLat(lon: Double, lat: Double): Double {
        var ret = -100.0 + 2.0 * lon + 3.0 * lat + 0.2 * lat * lat +
                0.1 * lon * lat + 0.2 * sqrt(kotlin.math.abs(lon))
        ret += (20.0 * sin(6.0 * lon * PI) + 20.0 * sin(2.0 * lon * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(lat * PI) + 40.0 * sin(lat / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(lat / 12.0 * PI) + 320 * sin(lat * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(lon: Double, lat: Double): Double {
        var ret = 300.0 + lon + 2.0 * lat + 0.1 * lon * lon +
                0.1 * lon * lat + 0.1 * sqrt(kotlin.math.abs(lon))
        ret += (20.0 * sin(6.0 * lon * PI) + 20.0 * sin(2.0 * lon * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(lon * PI) + 40.0 * sin(lon / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(lon / 12.0 * PI) + 300.0 * sin(lon / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    /** GCJ-02(火星坐标) -> WGS-84 */
    fun gcj02ToWgs84(lat: Double, lon: Double): DoubleArray {
        if (outOfChina(lat, lon)) return doubleArrayOf(lat, lon)
        var dLat = transformLat(lon - 105.0, lat - 35.0)
        var dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        dLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        val mgLat = lat + dLat
        val mgLon = lon + dLon
        return doubleArrayOf(lat * 2 - mgLat, lon * 2 - mgLon)
    }

    /** BD-09(百度) -> GCJ-02 */
    fun bd09ToGcj02(bdLat: Double, bdLon: Double): DoubleArray {
        val x = bdLon - 0.0065
        val y = bdLat - 0.006
        val z = sqrt(x * x + y * y) - 0.00002 * sin(y * X_PI)
        val theta = atan2(y, x) - 0.000003 * cos(x * X_PI)
        val ggLon = z * cos(theta)
        val ggLat = z * sin(theta)
        return doubleArrayOf(ggLat, ggLon)
    }

    /** BD-09(百度) -> WGS-84（逆向自 C0.j.b） */
    fun bd09ToWgs84(bdLat: Double, bdLon: Double): DoubleArray {
        val gcj = bd09ToGcj02(bdLat, bdLon)
        return gcj02ToWgs84(gcj[0], gcj[1])
    }
}
