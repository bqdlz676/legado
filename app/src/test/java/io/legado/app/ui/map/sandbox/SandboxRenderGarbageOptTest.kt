package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-20 垃圾点清理的回归锚：每个零装箱 / 缓存改造都必须与旧口径数值一致，
 * 且缓存随 year 切换正确失效。纯 JVM，不挂 Compose 运行时。
 */
class SandboxRenderGarbageOptTest {

    @Test
    fun `手写三角深度排序与升序口径一致且处理重复值`() {
        val scratch = SandboxRenderScratch()
        val n = 40
        scratch.ensureTerrain(4, n)
        for (i in 0 until n) {
            scratch.order[i] = i
            scratch.triDepth[i] = ((i * 37) % n).toDouble()
        }
        scratch.sortTriOrder(n)
        for (i in 1 until n) {
            assertTrue(
                "order[$i] 应 >= order[${i - 1}]",
                scratch.triDepth[scratch.order[i - 1]] <= scratch.triDepth[scratch.order[i]],
            )
        }
        // 全等键：重复值不得丢元素 / 越界，排序后仍是同一组下标
        for (i in 0 until n) {
            scratch.order[i] = i
            scratch.triDepth[i] = 5.0
        }
        scratch.sortTriOrder(n)
        assertEquals((0 until n).toSet(), scratch.order.take(n).toSet())
    }

    @Test
    fun `投影缓冲写法与旧 project 数值完全一致`() {
        val rig = CameraRig(focus = LatLng(35.0, 112.0)).apply {
            yawDeg = 33.0
            tiltDeg = 41.0
            distance = 300.0
            panEastKm = 12.0
            panNorthKm = -7.0
        }
        val proj = SandboxRigProjection(1080f, 1920f, rig)
        val buf = ProjectedPointBuf()
        proj.projectInto(12.5, -8.25, 3.5, buf)
        val ref = proj.project(12.5, -8.25, 3.5)
        assertEquals(ref.x, buf.x, 1e-6f)
        assertEquals(ref.y, buf.y, 1e-6f)
        assertEquals(ref.depth, buf.depth, 1e-9)
    }

    @Test
    fun `零装箱局部坐标写入与 toLocalKm 一致`() {
        val focus = LatLng(33.5, 117.2)
        val out = DoubleArray(2)
        writeLocalKm(35.6, 112.0, focus, out)
        val ref = LatLng(35.6, 112.0).toLocalKm(focus)
        assertEquals(ref.first, out[0], 1e-12)
        assertEquals(ref.second, out[1], 1e-12)
    }

    @Test
    fun `墨粒零装箱采样与 InkSample 字段一致`() {
        val out = FloatArray(3)
        for (p in listOf(0f, 0.1f, 0.15f, 0.5f, 0.8f, 1f)) {
            for (layer in InkLayer.values()) {
                SandboxInkCurve.sampleInto(p, 7, layer, out)
                val ref = SandboxInkCurve.sample(p, 7, layer)
                assertEquals(ref.alpha, out[0], 1e-6f)
                assertEquals(ref.radiusScale, out[1], 1e-6f)
                assertEquals(ref.jitter, out[2], 1e-6f)
            }
        }
    }

    @Test
    fun `手势仲裁标量重载与 Fact 一致`() {
        val durations = listOf(0L, 120L, 300L, 399L, 400L, 900L)
        val deltas = listOf(0f to 0f, 3f to 4f, 6f to 6f, Float.NaN to 1f)
        for (d in durations) for ((dx, dy) in deltas) for (key in listOf(false, true)) {
            val fact = SandboxGestureArbiter.Fact(d, dx, dy, key)
            assertEquals(
                SandboxGestureArbiter.resolve(fact),
                SandboxGestureArbiter.resolve(d, dx, dy, key),
            )
            assertEquals(SandboxGestureArbiter.moved(fact), SandboxGestureArbiter.moved(dx, dy))
        }
    }

    @Test
    fun `剧场退出热区零分配判定与 bounds 矩形一致`() {
        val w = 320f
        val h = 640f
        val b = theaterExitHitBounds(w, h)
        val samples = listOf(
            b[0] to b[1], b[2] to b[3], (b[0] + b[2]) / 2 to (b[1] + b[3]) / 2,
            b[0] - 0.1f to b[1], b[2] + 0.1f to b[3], b[0] to b[3] + 0.1f,
            0f to 0f, w to h,
        )
        for ((x, y) in samples) {
            val inside = x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]
            assertEquals(inside, inTheaterExitHitRect(x, y, h))
        }
        assertFalse(inTheaterExitHitRect(0f, 0f, h))
    }

    @Test
    fun `场景缓存命中且 year 切换后失效`() {
        val scene = SandboxScene(
            powers = PowerLayer(SeedSandbox.powers),
            cities = SeedSandbox.cities,
            rivers = SeedSandbox.rivers,
            sites = SeedSandbox.sites,
            chokes = SeedSandbox.chokes,
            trails = emptyList(),
            elevation = TerrainElevation.Flat,
        )
        scene.year = -700
        val render = scene.cityRender()
        assertSame(render, scene.cityRender())
        assertSame(scene.cityIds(), scene.cityIds())
        val preqin = scene.visibleRivers().first { it.name == "黄河" }.version
        assertSame(scene.visibleRivers(), scene.visibleRivers())
        // 非光柱城池（郡邑）不占粒子预算：旧兜底会误发 1 粒，现为 0
        val county = SeedSandbox.cities.first { it.tier == CityTier.COUNTY }
        assertEquals(0, scene.budgetedParticles(county))
        // 年代切换必须让缓存失效（否则黄河改道版本卡在唐前）
        scene.year = 700
        val tang = scene.visibleRivers().first { it.name == "黄河" }.version
        assertTrue("year 切换后河流缓存未失效：$preqin -> $tang", preqin != tang)
        assertSame(scene.visibleRivers(), scene.visibleRivers())
    }
}