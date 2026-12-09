package io.legado.app.ui.map.globe.astro.proj

import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.astro.contract.CameraYawPitch
import io.legado.app.ui.map.globe.astro.contract.ObserverLatLon
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 兜底观测点单一来源验收（纯 JVM，不碰 Android / Canvas / 资产 / 网络）。
 *
 * 口径：渲染层与投影引擎拿不到观测点时的兜底经纬度，只许取门面
 * [GlobeController.defaultObserver]（长安示意）；引擎层不反向 import 门面，兜底观测点由
 * 宿主注入。本测试三件事：
 *  1. 门面默认值与其伴生常量逐位相等，确认唯一源本体未被改坏；
 *  2. [StarProjectionSource.fromFrame] 在快照缺观测点时取注入兜底、快照自带观测点时以快照为准，
 *     注入门面默认值时回读值与门面逐位相等；
 *  3. 源码级扫描：三处生产兜底不再残留独立经纬度字面量，引擎不反向依赖门面具体类。
 *
 * 每条用例注释写明「改坏会红在哪一行」。
 */
class ObserverFallbackSingleSourceTest {

    private companion object {
        /** 注入兜底夹具：与门面默认值不同且有限，便于区分「快照值」与「兜底值」。 */
        val FIXTURE_FALLBACK = ObserverLatLon(31.23, 121.47)

        /** 视口口径：540×960，与既有投影测试同画幅。 */
        const val VIEW_W = 540f
        const val VIEW_H = 960f

        const val RENDERER_CANVAS = "io/legado/app/ui/map/globe/host/SkyCanvasRenderer.kt"
        const val RENDERER_BACKDROP = "io/legado/app/ui/map/globe/host/SkyBackdropRenderer.kt"
        const val PROJECTION_SOURCE = "io/legado/app/ui/map/globe/astro/proj/StarProjectionSource.kt"
    }

    private fun sourceRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    private fun read(relative: String): String = File(sourceRoot(), relative).readText()

    private fun frame(observer: ObserverLatLon?): SkyFrame = SkyFrame(
        mode = SkyViewMode.SKY_EARTH,
        cameraYawPitch = CameraYawPitch(0.0, 0.0),
        observerLatLon = observer,
        siderealTimeDeg = 0.0,
        magLimit = SkyParams.MAG_BRIGHT_ENTITY,
    )

    // ── 用例①：门面默认值与伴生常量同源逐位相等 ──────────────────────────────────

    @Test
    fun `门面默认观测点与伴生常量经纬度逐位相等`() {
        val default = GlobeController.defaultObserver
        // 改坏推演：常量被改成另一套示意值 → 下面两条等值断言红。
        assertEquals(GlobeController.DEFAULT_OBSERVER_LAT_DEG, default.latDeg, 1e-12)
        assertEquals(GlobeController.DEFAULT_OBSERVER_LON_DEG, default.lonDeg, 1e-12)
        assertTrue("兜底纬度必须有限", default.latDeg.isFinite())
        assertTrue("兜底经度必须有限", default.lonDeg.isFinite())
    }

    // ── 用例②：快照缺观测点 → 取注入兜底；快照自带 → 以快照为准 ──────────────────

    @Test
    fun `快照缺观测点时投影源取注入的兜底观测点`() {
        val source = StarProjectionSource.fromFrame(frame(null), VIEW_W, VIEW_H, FIXTURE_FALLBACK)
        // 改坏推演：引擎内又自造字面量兜底 → 回读值不等于夹具兜底，下面两条断言红。
        assertEquals(FIXTURE_FALLBACK.latDeg, source.latDeg, 1e-12)
        assertEquals(FIXTURE_FALLBACK.lonDeg, source.lonDeg, 1e-12)
    }

    @Test
    fun `快照自带观测点时投影源以快照为准不被注入兜底覆盖`() {
        val snapshotObserver = ObserverLatLon(35.68, 139.76)
        val source = StarProjectionSource.fromFrame(frame(snapshotObserver), VIEW_W, VIEW_H, FIXTURE_FALLBACK)
        // 改坏推演：装配时误取兜底覆盖快照值 → 回读值落到夹具兜底，下面两条断言红。
        assertEquals(snapshotObserver.latDeg, source.latDeg, 1e-12)
        assertEquals(snapshotObserver.lonDeg, source.lonDeg, 1e-12)
    }

    @Test
    fun `注入门面默认观测点时投影源回读值与门面逐位相等`() {
        val default = GlobeController.defaultObserver
        val source = StarProjectionSource.fromFrame(frame(null), VIEW_W, VIEW_H, default)
        // 改坏推演：兜底链路与门面脱节（两套默认值）→ 回读值不等于门面默认，下面两条断言红。
        assertEquals(default.latDeg, source.latDeg, 1e-12)
        assertEquals(default.lonDeg, source.lonDeg, 1e-12)
    }

    // ── 用例③：源码级扫描——兜底路径无独立字面量、引擎不反向依赖门面 ─────────────

    @Test
    fun `渲染器与投影源不再残留兜底经纬度字面量`() {
        val canvas = read(RENDERER_CANVAS)
        val backdrop = read(RENDERER_BACKDROP)
        val source = read(PROJECTION_SOURCE)
        // 改坏推演：任一兜底回退又写成裸字面量 34.34 / 108.94 → 对应 indexOf 命中，断言红。
        assertTrue("SkyCanvasRenderer 不得残留 34.34 字面量", canvas.indexOf("34.34") < 0)
        assertTrue("SkyCanvasRenderer 不得残留 108.94 字面量", canvas.indexOf("108.94") < 0)
        assertTrue("SkyBackdropRenderer 不得残留 34.34 字面量", backdrop.indexOf("34.34") < 0)
        assertTrue("SkyBackdropRenderer 不得残留 108.94 字面量", backdrop.indexOf("108.94") < 0)
        assertTrue("StarProjectionSource 不得残留 34.34 字面量", source.indexOf("34.34") < 0)
        assertTrue("StarProjectionSource 不得残留 108.94 字面量", source.indexOf("108.94") < 0)
    }

    @Test
    fun `宿主渲染器兜底引用门面 defaultObserver 引擎走注入不直连门面`() {
        val canvas = read(RENDERER_CANVAS)
        val backdrop = read(RENDERER_BACKDROP)
        val source = read(PROJECTION_SOURCE)
        // 宿主层（globe/host）允许引用门面：两处渲染兜底必须挂到 defaultObserver 同一来源。
        assertTrue("SkyCanvasRenderer 兜底应引用 GlobeController.defaultObserver",
            canvas.contains("GlobeController.defaultObserver"))
        assertTrue("SkyBackdropRenderer 兜底应引用 GlobeController.defaultObserver",
            backdrop.contains("GlobeController.defaultObserver"))
        // 引擎层（globe/astro）保持解耦：兜底观测点走形参注入，不 import 门面具体类。
        assertTrue("投影源应声明 fallbackObserver 注入形参", source.contains("fallbackObserver"))
        assertFalse("投影引擎不得反向 import GlobeController",
            source.contains("import io.legado.app.ui.map.globe.GlobeController"))
    }
}
