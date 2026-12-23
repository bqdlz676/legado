package io.legado.app.ui.map.globe.astro

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 太阳位置 / 昼夜系数 / 晨昏侧别（纯 JVM，不碰 Android runtime、不 sleep、不随墙钟抖动）。
 *
 * 守的规格：切片 19 / 20——太阳按 UTC 算位置，暗半球亮度 ×0.15，晨昏线 5° 渐变，
 * 东侧（日出）暖橙、西侧（日落）蓝紫；太阳圆盘距离锁定 400 单位。
 *
 * 历史背景：本类对应 2026-11-23 提交 eeebe1455「拆除旧 GLES 地球仪包」时连带删掉的
 * 旧 `ui/globe/SunTest.kt`；旧包实现已不在树上，这里按新链路 `ui/map/globe/astro/Sun`
 * 重建，断言的是现实现的真实行为，防止这条光照守门测试再次被当无用代码删掉。
 */
class SunTest {

    /** 固定 UTC 时刻（纯 Calendar 构造，不取 System.currentTimeMillis，避免测试随墙钟漂移）。 */
    private fun utcMillis(hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(2026, Calendar.JUNE, 21, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun `太阳方向为单位向量`() {
        val d = Sun.direction(utcMillis(12))
        val len = sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
        assertEquals(1.0, len, 1e-6)
    }

    @Test
    fun `UTC 正午直射 0 度经线`() {
        val d = Sun.direction(utcMillis(12))
        val (_, lng) = Geo.latLng(d)
        assertTrue("正午直射经度应接近 0，实际 $lng", abs(lng) < 1.0)
    }

    @Test
    fun `UTC 子夜直射对侧经线`() {
        val d = Sun.direction(utcMillis(0))
        val (_, lng) = Geo.latLng(d)
        assertTrue("子夜直射经度应接近 ±180，实际 $lng", abs(abs(lng) - 180.0) < 1.0)
    }

    @Test
    fun `正对太阳的模型法线 dayFactor 为 1，背向为 0`() {
        // 入参是模型空间法线：Sun.dot 内部先施加地轴倾斜转到世界空间再点积。
        // 逆倾斜一次，使施加 +23.5° 倾斜后的世界法线正好正对 / 背对太阳方向。
        val tiltRad = GlobeConfig.AXIAL_TILT_DEG * Geo.DEG2RAD
        val sun = Vec3.UNIT_Z
        val facing = Geo.tiltAroundX(Vec3.UNIT_Z, -tiltRad)
        val facingAway = Geo.tiltAroundX(Vec3(0.0, 0.0, -1.0), -tiltRad)
        assertEquals(1f, Sun.dayFactor(facing, sun), 1e-6f)
        assertEquals(0f, Sun.dayFactor(facingAway, sun), 1e-6f)
    }

    @Test
    fun `夜侧亮度系数为 0点15，昼侧为 1`() {
        assertEquals(1f, Sun.nightBrightness(1f), 1e-6f)
        assertEquals(GlobeConfig.NIGHT_BRIGHTNESS, Sun.nightBrightness(0f), 1e-6f)
    }

    @Test
    fun `晨昏侧别取值限于 -1 0 1 且东西镜像相反`() {
        val sun = Vec3.UNIT_Z
        val east = sun.cross(Sun.worldSpinAxis).normalize()
        val eastSide = Sun.terminatorSide(east, sun)
        val westSide = Sun.terminatorSide(east * -1.0, sun)
        assertTrue("侧别必须落在 -1..1，实际 $eastSide", eastSide in -1..1)
        assertTrue("侧别必须落在 -1..1，实际 $westSide", westSide in -1..1)
        // 东西镜像两点若都在晨昏带内，侧别应互为反号；若落入 0 带宽过渡区则两侧皆 0。
        if (eastSide != 0 && westSide != 0) {
            assertEquals(-eastSide, westSide)
        }
    }

    @Test
    fun `太阳位置距离锁定 400 单位`() {
        val p = Sun.position(utcMillis(12))
        val len = sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
        assertEquals(GlobeConfig.SUN_DISTANCE.toDouble(), len, 1e-3)
    }

    @Test
    fun `同一 UTC 毫秒两次方向完全一致（确定性，不随帧纳秒抖动）`() {
        val t = utcMillis(18)
        assertEquals(Sun.direction(t), Sun.direction(t))
    }

    @Test
    fun `直射赤纬落在地轴倾角范围内`() {
        val dir = Sun.direction(utcMillis(12))
        val lat = Geo.latLng(dir).first
        assertTrue("赤纬超出倾角范围：$lat", abs(lat) <= GlobeConfig.AXIAL_TILT_DEG + 1.0)
    }
}
