package io.legado.app.core.host.rungbreakblank

import kotlin.math.floor

/**
 * 六种兜底宿主（RungBreakBlankHost）。
 *
 * 职责：任何畸形入参都转成确定的 BlankSpec，不返回 null、不抛异常；
 * 兜底件回填通用梯默认规格，附处置建议，保证台账拿到的对象自洽可用。
 *
 * 收口取舍：判定顺序先 NaN、再全零特例、再零径、负向、大小分档，多重毛病归属唯一可复测；闭区间端点等号归正常，贴线合法口径不被误收；兜底件回填固定默认规格并留原始脏值快照，台账可回溯；毛病参数按项计数，单毛病与多毛病处置优先级分开。
 */
class RungBreakBlankHost {

    /**
     * 主入口：判定入参类别并出兜底规格。
     *
     * @param riseMm 梯长（毫米）
     * @param stileDiameterMm 梃径（毫米）
     * @param stepSpacingMm 步距（毫米）
     * @param nowMs 调用时刻（毫秒），调用方带入留痕
     * @return BlankState.Guarded，spec 永不为 null
     */
    fun guard(
        riseMm: Double,
        stileDiameterMm: Double,
        stepSpacingMm: Double,
        nowMs: Long,
    ): BlankState {
        val kind = classify(riseMm, stileDiameterMm, stepSpacingMm)
        val safeRise = if (kind == FallbackKind.Normal) riseMm else BlankCraft.DEFAULT_RISE_MM
        val safeDiam = if (kind == FallbackKind.Normal) stileDiameterMm else BlankCraft.DEFAULT_DIAM_MM
        val safeSpacing = if (kind == FallbackKind.Normal) stepSpacingMm else BlankCraft.DEFAULT_SPACING_MM
        val rungCount = countRungs(safeRise, safeSpacing)
        val advice = adviceOf(kind)
        val recoverable = kind != FallbackKind.Normal
        val filledDefault = kind != FallbackKind.Normal
        val issueCount = countIssues(kind, riseMm, stileDiameterMm, stepSpacingMm)
        val spec = BlankSpec(
            kind = kind,
            riseMm = safeRise,
            stileDiameterMm = safeDiam,
            stepSpacingMm = safeSpacing,
            rungCount = rungCount,
            errorCode = kind.errorCode,
            issueCount = issueCount,
            recoverable = recoverable,
            filledDefault = filledDefault,
            rawRiseMm = riseMm,
            rawDiamMm = stileDiameterMm,
            rawSpacingMm = stepSpacingMm,
            advice = advice,
            note = describe(kind, riseMm, stileDiameterMm, stepSpacingMm, nowMs),
        )
        return BlankState.Guarded(spec)
    }

    /**
     * 分类判定（顺序即兜底优先级）：
     * 先 NaN，再全零空梯形，再零梃径，再负向，再极巨，再极微，最后正常。
     * 理由：NaN 比较恒 false，必须最先单独判；全零是零梃径的特例，先摘出去避免误标。
     */
    private fun classify(riseMm: Double, diamMm: Double, spacingMm: Double): FallbackKind {
        if (riseMm.isNaN() || diamMm.isNaN() || spacingMm.isNaN()) {
            return FallbackKind.AllNan
        }
        if (riseMm == 0.0 && diamMm == 0.0 && spacingMm == 0.0) {
            return FallbackKind.EmptyShape
        }
        if (diamMm == 0.0) {
            return FallbackKind.ZeroStile
        }
        if (riseMm < 0.0 || diamMm < 0.0 || spacingMm < 0.0) {
            return FallbackKind.NegativeSpacing
        }
        if (isOversize(riseMm, diamMm, spacingMm)) {
            return FallbackKind.Oversize
        }
        if (isUndersize(riseMm, diamMm, spacingMm)) {
            return FallbackKind.Undersize
        }
        return FallbackKind.Normal
    }

    /** 极巨：任一项超工艺上限。 */
    private fun isOversize(riseMm: Double, diamMm: Double, spacingMm: Double): Boolean {
        return riseMm > BlankCraft.RISE_MAX_MM ||
            diamMm > BlankCraft.DIAM_MAX_MM ||
            spacingMm > BlankCraft.SPACING_MAX_MM
    }

    /** 极微：任一项正数低于工艺下限。 */
    private fun isUndersize(riseMm: Double, diamMm: Double, spacingMm: Double): Boolean {
        return riseMm < BlankCraft.RISE_MIN_MM ||
            diamMm < BlankCraft.DIAM_MIN_MM ||
            spacingMm < BlankCraft.SPACING_MIN_MM
    }

    /** 兜底踏步数：默认规格下 floor(L/s)+1；spacing 已回填正数，不会除零。 */
    private fun countRungs(riseMm: Double, spacingMm: Double): Int {
        val segments = floor(riseMm / spacingMm).toInt()
        return segments + 1
    }

    /**
     * 处置建议：按类别给下一步动作。
     * 理由：兜底不能只标错就完事，台账要能顺着建议回到可下料状态，
     * 故每类毛病都对应一条可执行的改参/换料方向。
     */
    private fun adviceOf(kind: FallbackKind): String = when (kind) {
        FallbackKind.Normal -> "参数在区间内，可直接下料"
        FallbackKind.EmptyShape -> "补登梯长、梃径、步距三项后重算"
        FallbackKind.ZeroStile -> "更换有直径的梃料，零径无法立梃"
        FallbackKind.NegativeSpacing -> "复核间距方向，步距与梯长取正值"
        FallbackKind.AllNan -> "检查数据源是否串入非数，清洗后重算"
        FallbackKind.Oversize -> "拆分梯段或下调规格，超出手工竹梃承力范围"
        FallbackKind.Undersize -> "补足料长或并入矮梯，低于最小工艺尺寸"
    }

    /** 触发参数定位：极巨/极微时点出越界项，其余类别只写类别与留痕时刻。 */
    private fun describe(
        kind: FallbackKind,
        riseMm: Double,
        diamMm: Double,
        spacingMm: Double,
        nowMs: Long,
    ): String {
        val offender = offenderText(kind, riseMm, diamMm, spacingMm)
        val fill = if (kind == FallbackKind.Normal) "参数在区间内" else "回填默认规格 3000/30/250"
        val raw = rawSnapshotText(riseMm, diamMm, spacingMm)
        return "${kind.label}$offender；$fill；$raw；留痕时刻 $nowMs"
    }

    /**
     * 原始入参快照文本：把脏值原样写进注记，便于回溯数据源；
     * NaN 无法参与数值比较，这里只做文本留档，不据此再判定。
     */
    private fun rawSnapshotText(riseMm: Double, diamMm: Double, spacingMm: Double): String {
        return "原始值 梯长 $riseMm / 梃径 $diamMm / 步距 $spacingMm"
    }

    /**
     * 毛病参数计数：按类别数出有几项入参出问题，正常件记 0。
     * 理由：单毛病与多毛病的处置优先级不同，台账先看计数再看类别。
     */
    private fun countIssues(kind: FallbackKind, riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        return when (kind) {
            FallbackKind.Normal -> 0
            FallbackKind.EmptyShape -> 3
            FallbackKind.ZeroStile -> 1
            FallbackKind.NegativeSpacing -> countNegative(riseMm, diamMm, spacingMm)
            FallbackKind.AllNan -> countNan(riseMm, diamMm, spacingMm)
            FallbackKind.Oversize -> countOutOfRange(riseMm, diamMm, spacingMm, above = true)
            FallbackKind.Undersize -> countOutOfRange(riseMm, diamMm, spacingMm, above = false)
        }
    }

    /** 统计负值项数。 */
    private fun countNegative(riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        var count = 0
        if (riseMm < 0.0) count += 1
        if (diamMm < 0.0) count += 1
        if (spacingMm < 0.0) count += 1
        return count
    }

    /** 统计 NaN 项数。 */
    private fun countNan(riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        var count = 0
        if (riseMm.isNaN()) count += 1
        if (diamMm.isNaN()) count += 1
        if (spacingMm.isNaN()) count += 1
        return count
    }

    /** 统计越界项数：above 为真数超上限，为假数低于下限。 */
    private fun countOutOfRange(riseMm: Double, diamMm: Double, spacingMm: Double, above: Boolean): Int {
        var count = 0
        if (above) {
            if (riseMm > BlankCraft.RISE_MAX_MM) count += 1
            if (diamMm > BlankCraft.DIAM_MAX_MM) count += 1
            if (spacingMm > BlankCraft.SPACING_MAX_MM) count += 1
        } else {
            if (riseMm < BlankCraft.RISE_MIN_MM) count += 1
            if (diamMm < BlankCraft.DIAM_MIN_MM) count += 1
            if (spacingMm < BlankCraft.SPACING_MIN_MM) count += 1
        }
        return count
    }

    /** 定位越界参数名，便于台账直接找到要改的那一列。 */
    private fun offenderText(
        kind: FallbackKind,
        riseMm: Double,
        diamMm: Double,
        spacingMm: Double,
    ): String {
        if (kind != FallbackKind.Oversize && kind != FallbackKind.Undersize) {
            return ""
        }
        val parts = mutableListOf<String>()
        if (riseMm < BlankCraft.RISE_MIN_MM || riseMm > BlankCraft.RISE_MAX_MM) {
            parts.add("梯长")
        }
        if (diamMm < BlankCraft.DIAM_MIN_MM || diamMm > BlankCraft.DIAM_MAX_MM) {
            parts.add("梃径")
        }
        if (spacingMm < BlankCraft.SPACING_MIN_MM || spacingMm > BlankCraft.SPACING_MAX_MM) {
            parts.add("步距")
        }
        return "（越界项：${parts.joinToString("、")}）"
    }
}
