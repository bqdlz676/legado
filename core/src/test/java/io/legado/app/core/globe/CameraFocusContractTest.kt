package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镜头推近契约单测：三段贝塞尔控制点、起速缓 / 落定缓、LOD 临界点、锚定偏移与在屏判定、
 * 偏航锁定、最小跨度钳制、超远先跳后推、跨度 0 / 经纬越界 / 时长 0 / 非有限 / 下限越界 /
 * W70 提示越界拒绝、跨 180° 经线短弧偏移、同输入确定性。
 */
class CameraFocusContractTest {

    private fun viewport(
        lat: Double = 0.0,
        lng: Double = 0.0,
        span: Double = 40.0,
    ) = FocusViewport(centerLat = lat, centerLng = lng, spanDeg = span)

    private fun target(
        lat: Double = 30.0,
        lng: Double = 12.0,
        span: Double = 8.0,
    ) = FocusTarget(lat = lat, lng = lng, spanDeg = span)

    private fun request(
        duration: Long = 800L,
        minSpan: Double = 0.5,
        hint: Int? = null,
        margin: Double = CameraFocusContract.DEFAULT_SAFE_MARGIN_RATIO,
    ) = FocusRequest(
        durationMs = duration,
        minSpanDeg = minSpan,
        safeMarginRatio = margin,
        zoomHint = hint,
    )

    private fun focused(result: FocusPlanResult): FocusPlanResult.Focused {
        val r = result as? FocusPlanResult.Focused
        assertNotNull("应 Focused，实得 $result", r)
        return r!!
    }

    /** 取路径：纵深比超远时生产件先跳（Jumped），两种分支都携带同一条推近路径。 */
    private fun pathOf(result: FocusPlanResult): FocusPath = when (result) {
        is FocusPlanResult.Focused -> result.path
        is FocusPlanResult.Jumped -> result.path
        else -> {
            assertNotNull("应 Focused/Jumped，实得 $result", null)
            error("不可能到达")
        }
    }

    private fun insufficient(result: FocusPlanResult): FocusInsufficientReason {
        val r = result as? FocusPlanResult.InsufficientData
        assertNotNull("应 InsufficientData，实得 $result", r)
        return r!!.reason
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    @Test
    fun `push path carries cubic bezier control handles`() {
        val result = CameraFocusContract.plan(viewport(), target(), request())
        val path = focused(result).path

        // 三段缓动造型：两个控制点落在贝塞尔标准 ease-in-out 口径上，分量 ∈ [0,1]。
        assertEquals(CameraFocusContract.EASE_HANDLE_X1, path.handles.x1, 1e-9)
        assertEquals(CameraFocusContract.EASE_HANDLE_Y1, path.handles.y1, 1e-9)
        assertEquals(CameraFocusContract.EASE_HANDLE_X2, path.handles.x2, 1e-9)
        assertEquals(CameraFocusContract.EASE_HANDLE_Y2, path.handles.y2, 1e-9)
        assertTrue("控制点 x1 应 ≤ x2，实得 ${path.handles.x1} ${path.handles.x2}", path.handles.x1 <= path.handles.x2)
    }

    @Test
    fun `push starts slow - early eased progress below linear`() {
        // 起速缓：前 1/4 段缓动进度明显低于线性进度，避免镜头一上来就猛冲。
        val early = CameraFocusContract.ease(0.25)
        assertTrue("起速应缓，ease(0.25)=$early 应 < 0.25", early < 0.25)
    }

    @Test
    fun `push settles slow - late eased progress above linear`() {
        // 落定缓：后 1/4 段缓动进度高于线性，收尾减速而不是撞到目标急停。
        val late = CameraFocusContract.ease(0.75)
        assertTrue("落定应缓，ease(0.75)=$late 应 > 0.75", late > 0.75)
    }

    @Test
    fun `lod crossing recorded when span crosses level band`() {
        // 整球级跨度 100° 推到城邑级 5°，途中必跨 LOD0 → LOD1 → LOD2。
        val result = CameraFocusContract.plan(
            viewport(span = 100.0),
            target(lat = 20.0, lng = 10.0, span = 5.0),
            request(),
        )
        val path = pathOf(result)

        assertTrue("纵深推近应产生 LOD 跨越临界点，实得 ${path.crossings}", path.crossings.isNotEmpty())
        val nearCrossing = path.crossings.any { it.toLod == GlobeLodLevel.LOD2 }
        assertTrue("应存在切到 LOD2 的临界点，实得 ${path.crossings}", nearCrossing)
        path.crossings.forEach { crossing ->
            assertTrue("临界点进度应在 (0,1]，实得 ${crossing.atProgress}", crossing.atProgress > 0.0 && crossing.atProgress <= 1.0)
        }
    }

    @Test
    fun `anchor offset equals target minus viewport center`() {
        val result = CameraFocusContract.plan(
            viewport(lat = 10.0, lng = 20.0),
            target(lat = 35.0, lng = 50.0),
            request(),
        )
        val anchor = focused(result).path.anchor

        assertEquals(25.0, anchor.latDelta, 1e-9)
        assertEquals(30.0, anchor.lngDelta, 1e-9)
    }

    @Test
    fun `target inside safe margin marked kept on screen`() {
        // 目标偏离中心 12°，视口跨度 40°（半跨 20°），内缩边距后安全半跨 17°，目标在屏内。
        val result = CameraFocusContract.plan(
            viewport(),
            target(lat = 12.0, lng = 0.0),
            request(),
        )
        val anchor = focused(result).path.anchor
        assertTrue("目标应在安全区内，实得 $anchor", anchor.keptOnScreen)
    }

    @Test
    fun `target outside safe margin marked off screen`() {
        // 目标偏离中心 30°，超过安全半跨 17°，起帧目标在屏外，轨迹先把它纳回。
        val result = CameraFocusContract.plan(
            viewport(),
            target(lat = 30.0, lng = 0.0),
            request(),
        )
        val anchor = focused(result).path.anchor
        assertFalse("目标应在安全区外，实得 $anchor", anchor.keptOnScreen)
    }

    @Test
    fun `yaw locked for the whole push with no rotation`() {
        val result = CameraFocusContract.plan(viewport(), target(), request())
        val path = focused(result).path

        // 偏航抑制：推近全程锁方位，不绕轴旋转，防高速穿越时画面翻滚致晕。
        assertTrue("推近全程应锁定偏航，实得 yawLocked=${path.yawLocked}", path.yawLocked)
    }

    @Test
    fun `target span below readable floor clamps to min span`() {
        // 目标落点 0.5° 低于可读下限 2°，轨迹落点钳到 2°，不继续往里钻到不可读。
        val result = CameraFocusContract.plan(
            viewport(span = 30.0),
            target(lat = 10.0, lng = 8.0, span = 0.5),
            request(minSpan = 2.0),
        )
        val clamped = result as? FocusPlanResult.Clamped
        assertNotNull("应 Clamped，实得 $result", clamped)
        assertEquals(2.0, clamped!!.minSpanDeg, 1e-9)
        assertEquals(2.0, clamped.path.endSpanDeg, 1e-9)
        assertEquals(ClampReason.TARGET_BELOW_MIN_SPAN, clamped.reason)
    }

    @Test
    fun `far target splits into jump segment then push segment`() {
        // 对角距约 170°（超 120° 角距阈）且纵深比 100/5=20（超 8 倍阈）：先跳到粗取景再推近。
        val result = CameraFocusContract.plan(
            viewport(span = 100.0),
            target(lat = 0.0, lng = 170.0, span = 5.0),
            request(),
        )
        val jumped = result as? FocusPlanResult.Jumped
        assertNotNull("应 Jumped，实得 $result", jumped)
        assertEquals(JumpReason.FAR_TARGET_JUMP_FIRST, jumped!!.reason)

        val kinds = jumped.path.stages.map { it.kind }
        assertEquals(FocusStageKind.JUMP, kinds.first())
        assertEquals(FocusStageKind.PUSH, kinds.last())
        assertEquals(2, kinds.size)
    }

    @Test
    fun `lng delta wraps short way across 180 meridian`() {
        // 起 170°E → 目标 170°W：短弧差 20° 向东，不绕 -340° 的远圈。
        val result = CameraFocusContract.plan(
            viewport(lng = 170.0, span = 40.0),
            target(lat = 0.0, lng = -170.0, span = 20.0),
            request(),
        )
        val anchor = focused(result).path.anchor
        assertEquals(20.0, anchor.lngDelta, 1e-9)
    }

    @Test
    fun `close focus returns focused with target lod`() {
        val result = CameraFocusContract.plan(
            viewport(span = 40.0),
            target(lat = 5.0, lng = 5.0, span = 25.0),
            request(),
        )
        val focusedResult = focused(result)
        // 25° 落在 [10°, 90°) 中档区间。
        assertEquals(GlobeLodLevel.LOD1, focusedResult.targetLod)
    }

    @Test
    fun `same input plans identical trajectory deterministically`() {
        val first = CameraFocusContract.plan(viewport(), target(), request())
        val second = CameraFocusContract.plan(viewport(), target(), request())

        val firstPath = focused(first).path
        val secondPath = focused(second).path
        assertEquals("两次规划节点序列应逐位相同", firstPath.nodes, secondPath.nodes)
        assertEquals("两次规划临界点应逐位相同", firstPath.crossings, secondPath.crossings)
    }

    // ─────────────────────────── 边界分支 ───────────────────────────

    @Test
    fun `zero current span rejected`() {
        val result = CameraFocusContract.plan(viewport(span = 0.0), target(), request())
        assertEquals(FocusInsufficientReason.SPAN_NON_POSITIVE, insufficient(result))
    }

    @Test
    fun `target coordinate out of range rejected`() {
        val result = CameraFocusContract.plan(viewport(), target(lat = 95.0, lng = 12.0), request())
        assertEquals(FocusInsufficientReason.TARGET_COORD_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `center coordinate out of range rejected`() {
        val result = CameraFocusContract.plan(viewport(lng = 181.0), target(), request())
        assertEquals(FocusInsufficientReason.CENTER_COORD_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `zero duration rejected`() {
        val result = CameraFocusContract.plan(viewport(), target(), request(duration = 0L))
        assertEquals(FocusInsufficientReason.DURATION_NON_POSITIVE, insufficient(result))
    }

    @Test
    fun `non finite numeric rejected`() {
        val result = CameraFocusContract.plan(
            viewport(span = Double.NaN),
            target(),
            request(),
        )
        assertEquals(FocusInsufficientReason.NONFINITE_NUMERIC, insufficient(result))
    }

    @Test
    fun `min span below hard floor rejected`() {
        // 0.01° 低于硬下界 0.05°，钳制 floor 本身非法，不静默抬到默认值。
        val result = CameraFocusContract.plan(viewport(), target(), request(minSpan = 0.01))
        assertEquals(FocusInsufficientReason.MIN_SPAN_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `zoom hint outside W70 bounds rejected`() {
        val result = CameraFocusContract.plan(viewport(), target(), request(hint = 99))
        assertEquals(FocusInsufficientReason.LOD_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `safe margin outside half range rejected`() {
        val result = CameraFocusContract.plan(
            viewport(),
            target(),
            request(margin = 0.6),
        )
        assertEquals(FocusInsufficientReason.SAFE_MARGIN_OUT_OF_RANGE, insufficient(result))
    }
}
