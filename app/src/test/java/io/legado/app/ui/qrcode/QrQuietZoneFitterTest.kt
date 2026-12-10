package io.legado.app.ui.qrcode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB274 · 二维码静区与最小可扫边长裁决状态机单测（纯 JVM，不拉起 Compose / Android 运行时）。
 *
 * 覆盖：常规放行；总模块数 = 矩阵 + 两侧静区；最小可扫边长推算；模块数为零 / 为负拒绝；
 * 静区非 4（3 / 0）拒绝；边长为负拒绝；边长为零拒绝；边长低于最小值拒绝；
 * 边长恰好等于最小值放行；模块数超上限夹取且记夹取标记；模块数恰好等于上限不夹取；
 * 超上限后按夹取模块数重算最小边长；超上限但边长仍不足拒绝；事件归约与直裁一致；
 * 幂等；拒绝态带非空原因说明；放行态回传请求快照。
 * 夹具数值按同口径算术预演锁定（W23 参考实现预验），未据此声称编译 / 单测通过。
 */
class QrQuietZoneFitterTest {

    private val fitter = QrQuietZoneFitter

    private fun fit(
        moduleCount: Int,
        quietZoneModules: Int,
        targetEdgePx: Int,
    ): QrQuietZoneState = fitter.decide(
        QrQuietZoneRequest(
            moduleCount = moduleCount,
            quietZoneModules = quietZoneModules,
            targetEdgePx = targetEdgePx,
        ),
    )

    private fun resolved(state: QrQuietZoneState): QrQuietZoneState.Resolved =
        state as QrQuietZoneState.Resolved

    private fun rejected(state: QrQuietZoneState): QrQuietZoneState.Rejected =
        state as QrQuietZoneState.Rejected

    // ─────────────────────────── 主路径：常规放行 ───────────────────────────

    @Test
    fun `plain valid request resolves without clamp`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val ok = resolved(state)
        assertFalse(ok.clamped)
        assertEquals(21, ok.effectiveModuleCount)
        assertEquals(QrQuietZoneBudget.QUIET_ZONE_MODULES, ok.quietZoneModules)
    }

    @Test
    fun `total modules per side counts matrix plus both quiet zones`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val ok = resolved(state)
        // 21 矩阵 + 左右各 4 静区 = 29
        assertEquals(29, ok.totalModulesPerSide)
    }

    @Test
    fun `minimal edge is total modules times min module px`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val ok = resolved(state)
        // 29 × 4px = 116px
        assertEquals(116, ok.minimalEdgePx)
    }

    @Test
    fun `requested edge is carried back on resolved`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val ok = resolved(state)
        assertEquals(300, ok.requestedEdgePx)
        assertEquals(21, ok.request.moduleCount)
        assertEquals(4, ok.request.quietZoneModules)
        assertEquals(300, ok.request.targetEdgePx)
    }

    // ─────────────────────────── 拒绝态：模块数非正 ───────────────────────────

    @Test
    fun `zero module count is rejected as not positive`() {
        val state = fit(0, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.MODULE_COUNT_NOT_POSITIVE, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    @Test
    fun `negative module count is rejected as not positive`() {
        val state = fit(-8, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.MODULE_COUNT_NOT_POSITIVE, bad.reason)
    }

    // ─────────────────────────── 拒绝态：静区宽非标准 ───────────────────────────

    @Test
    fun `quiet zone of three modules is rejected`() {
        val state = fit(21, 3, 300)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.QUIET_ZONE_NOT_STANDARD, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    @Test
    fun `quiet zone of zero modules is rejected`() {
        val state = fit(21, 0, 300)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.QUIET_ZONE_NOT_STANDARD, bad.reason)
    }

    // ─────────────────────────── 拒绝态：边长非法 ───────────────────────────

    @Test
    fun `negative edge is rejected before zero check`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, -1)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.TARGET_EDGE_NEGATIVE, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    @Test
    fun `zero edge is rejected`() {
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 0)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.TARGET_EDGE_ZERO, bad.reason)
    }

    @Test
    fun `edge below minimum is rejected`() {
        // 21 + 8 = 29 模块，最小边长 116px；100px 不足。
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 100)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.EDGE_BELOW_MINIMUM, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    @Test
    fun `edge exactly at minimum resolves`() {
        // 恰好 116px：贴边放行，不判不足。
        val state = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 116)

        val ok = resolved(state)
        assertEquals(116, ok.minimalEdgePx)
        assertEquals(116, ok.requestedEdgePx)
    }

    // ─────────────────────────── 模块数上限：夹取确定序 ───────────────────────────

    @Test
    fun `over-limit module count is clamped to max`() {
        val state = fit(200, QrQuietZoneBudget.QUIET_ZONE_MODULES, 2000)

        val ok = resolved(state)
        assertTrue(ok.clamped)
        assertEquals(QrQuietZoneBudget.MAX_MODULES, ok.effectiveModuleCount)
    }

    @Test
    fun `max module count resolves without clamp`() {
        val state = fit(QrQuietZoneBudget.MAX_MODULES, QrQuietZoneBudget.QUIET_ZONE_MODULES, 740)

        val ok = resolved(state)
        assertFalse(ok.clamped)
        assertEquals(QrQuietZoneBudget.MAX_MODULES, ok.effectiveModuleCount)
    }

    @Test
    fun `clamped minimum edge uses clamped module count`() {
        // 200 夹取到 177：总模块 177 + 8 = 185，最小边长 185 × 4 = 740px。
        val state = fit(200, QrQuietZoneBudget.QUIET_ZONE_MODULES, 2000)

        val ok = resolved(state)
        assertEquals(185, ok.totalModulesPerSide)
        assertEquals(740, ok.minimalEdgePx)
    }

    @Test
    fun `over-limit count but edge still short rejects`() {
        // 300 夹取到 177，最小边长 740px；100px 仍不足。
        val state = fit(300, QrQuietZoneBudget.QUIET_ZONE_MODULES, 100)

        val bad = rejected(state)
        assertEquals(QrQuietZoneRejectReason.EDGE_BELOW_MINIMUM, bad.reason)
    }

    @Test
    fun `max count edge exactly at minimum resolves`() {
        val state = fit(QrQuietZoneBudget.MAX_MODULES, QrQuietZoneBudget.QUIET_ZONE_MODULES, 740)

        val ok = resolved(state)
        assertEquals(740, ok.minimalEdgePx)
        assertEquals(740, ok.requestedEdgePx)
    }

    // ─────────────────────────── 状态机：事件归约 / 幂等 ───────────────────────────

    @Test
    fun `event reduce agrees with direct decide`() {
        val request = QrQuietZoneRequest(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)
        val direct = fitter.decide(request)
        val viaEvent = fitter.reduce(
            QrQuietZoneState.Rejected(
                QrQuietZoneRejectReason.QUIET_ZONE_NOT_STANDARD,
                "stale",
            ),
            QrQuietZoneEvent.Decide(request),
        )

        assertEquals(direct, viaEvent)
    }

    @Test
    fun `decide is idempotent for same request`() {
        val first = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)
        val second = fit(21, QrQuietZoneBudget.QUIET_ZONE_MODULES, 300)

        assertEquals(first, second)
    }

    @Test
    fun `rejected reason detail is never blank across reject branches`() {
        val cases = listOf(
            fit(0, 4, 300),
            fit(21, 3, 300),
            fit(21, 4, -1),
            fit(21, 4, 0),
            fit(21, 4, 100),
        )

        cases.forEach { state ->
            val bad = rejected(state)
            assertTrue(bad.detail.isNotBlank())
        }
    }
}
