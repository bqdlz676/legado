package io.legado.app.ui.qrcode

/**
 * WB274 · 二维码静区与最小可扫边长纯裁决器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 校验序（确定序，先命中先拒绝，不回退、不静默降级）：
 *    模块数非正 → 静区宽非 4 → 边长为负 → 边长为零；
 *  - 模块数超上限：不拒绝，夹取到 [QrQuietZoneBudget.MAX_MODULES] 并记夹取标记；
 *  - 推算：单边总模块数 = 矩阵模块数 + 两侧静区；最小可扫边长 = 总模块数 ×
 *    [QrQuietZoneBudget.MIN_MODULE_PX]；目标边长低于最小值落边长不足拒绝；
 *  - 确定性：同输入同结论，幂等，不依赖集合遍历序与 hashCode 序；
 *  - 本件只做静区 / 边长算术裁决，不构造 Bitmap、不编码码流、不接相机。
 *
 * 职责边界（W22）：扫码相机页 / 相册解码归同包 [QrCodeActivity] / [QrCodeFragment]；
 * 码流生成与位图落盘归 `io.legado.app.utils.QRCodeUtils`；卡片导出位图尺寸归
 * ui/card 的 `CardExportSizer`；地图光针 / 方钉标记归 ui/map 各 marker 件。
 */
object QrQuietZoneFitter {

    /**
     * 纯函数裁决：[QrQuietZoneRequest] → [QrQuietZoneState] 封闭结论；
     * 不碰平台 / 网络 / Compose，不抛业务异常，不返回 `null`。
     *
     * @param request 静区 / 边长裁决输入。
     * @return 已裁决结论或拒绝态之一。
     */
    fun decide(request: QrQuietZoneRequest): QrQuietZoneState {
        validate(request)?.let { return it }
        return resolveInternally(request)
    }

    /**
     * 事件归约：[QrQuietZoneEvent.Decide] 触发一次裁决；纯函数，同输入同结论，
     * 重复裁决幂等。
     */
    fun reduce(state: QrQuietZoneState, event: QrQuietZoneEvent): QrQuietZoneState =
        when (event) {
            is QrQuietZoneEvent.Decide -> decide(event.request)
        }

    // ---- 内部实现 ----

    /** 输入校验：模块数非正 → 静区非标准 → 边长为负 → 边长为零；通过返回 `null`。 */
    private fun validate(request: QrQuietZoneRequest): QrQuietZoneState.Rejected? {
        val modules = request.moduleCount
        if (modules <= 0) {
            return QrQuietZoneState.Rejected(
                reason = QrQuietZoneRejectReason.MODULE_COUNT_NOT_POSITIVE,
                detail = "矩阵单边模块数 $modules 非正；模块数须为正整数，不进入静区与边长推算",
            )
        }
        if (request.quietZoneModules != QrQuietZoneBudget.QUIET_ZONE_MODULES) {
            return QrQuietZoneState.Rejected(
                reason = QrQuietZoneRejectReason.QUIET_ZONE_NOT_STANDARD,
                detail = "静区宽 ${request.quietZoneModules} 模块不合规；标准静区恒为 " +
                    "${QrQuietZoneBudget.QUIET_ZONE_MODULES} 模块（上下左右各 4）",
            )
        }
        val edge = request.targetEdgePx
        if (edge < 0) {
            return QrQuietZoneState.Rejected(
                reason = QrQuietZoneRejectReason.TARGET_EDGE_NEGATIVE,
                detail = "目标边长 ${edge}px 为负；边长须为非负整数，不进入最小边长复核",
            )
        }
        if (edge == 0) {
            return QrQuietZoneState.Rejected(
                reason = QrQuietZoneRejectReason.TARGET_EDGE_ZERO,
                detail = "目标边长 0px 无渲染面；边长须为正且不小于最小可扫边长",
            )
        }
        return null
    }

    /** 校验通过后的定档：模块数超上限夹取，再按总模块数推算最小可扫边长复核。 */
    private fun resolveInternally(request: QrQuietZoneRequest): QrQuietZoneState {
        val rawModules = request.moduleCount
        val clamped = rawModules > QrQuietZoneBudget.MAX_MODULES
        val effectiveModules = if (clamped) QrQuietZoneBudget.MAX_MODULES else rawModules

        val totalModules = effectiveModules + 2 * request.quietZoneModules
        val minimalEdge = totalModules * QrQuietZoneBudget.MIN_MODULE_PX

        if (request.targetEdgePx < minimalEdge) {
            return QrQuietZoneState.Rejected(
                reason = QrQuietZoneRejectReason.EDGE_BELOW_MINIMUM,
                detail = "目标边长 ${request.targetEdgePx}px 低于最小可扫边长 ${minimalEdge}px" +
                    "（单边 $totalModules 模块 × 单模块 ${QrQuietZoneBudget.MIN_MODULE_PX}px）；" +
                    "须放大出图边长或减少矩阵模块数",
            )
        }

        return QrQuietZoneState.Resolved(
            effectiveModuleCount = effectiveModules,
            clamped = clamped,
            quietZoneModules = request.quietZoneModules,
            totalModulesPerSide = totalModules,
            minimalEdgePx = minimalEdge,
            requestedEdgePx = request.targetEdgePx,
            request = request,
        )
    }
}
