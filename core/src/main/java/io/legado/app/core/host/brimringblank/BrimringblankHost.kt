package io.legado.app.core.host.brimringblank

import kotlin.math.isFinite

/**
 * 六类兜底 Host：按场景把坏输入折算成安全确定值。
 * 兜底原则：能钳制的向最近边界钳制，不能钳制的（全 NaN）回中性默认；
 * 全程不碰可空类型，不抛异常，产物字段全部有确定取值。
 */
class BrimringblankHost {

    /** 单条兜底入口：按 [BlankKind] 分派到对应折算逻辑。 */
    fun handle(request: BlankRequest): BlankOutcome {
        return when (request.kind) {
            BlankKind.EMPTY_SURFACE -> handleEmpty()
            BlankKind.ZERO_DIAMETER -> handleZeroDiameter(request)
            BlankKind.NEGATIVE_RIBS -> handleNegativeRibs(request)
            BlankKind.ALL_NAN -> handleAllNan()
            BlankKind.OVERSIZED -> handleOversized(request)
            BlankKind.UNDERSIZED -> handleUndersized(request)
        }
    }

    /** 只取兜底码：日志/埋点用，不构造完整产物；码值与 [handle] 保持同源。 */
    fun fallbackCodeOf(request: BlankRequest): Int {
        return when (request.kind) {
            BlankKind.EMPTY_SURFACE -> BlankLimits.CODE_EMPTY
            BlankKind.ZERO_DIAMETER -> BlankLimits.CODE_ZERO_DIAMETER
            BlankKind.NEGATIVE_RIBS -> BlankLimits.CODE_NEGATIVE_RIBS
            BlankKind.ALL_NAN -> BlankLimits.CODE_ALL_NAN
            BlankKind.OVERSIZED -> BlankLimits.CODE_OVERSIZED
            BlankKind.UNDERSIZED -> BlankLimits.CODE_UNDERSIZED
        }
    }

    /** 场景名直取：展示层不用读枚举本体即可拿到中文标签，空名兜底为空笠面。 */
    fun labelOf(kind: BlankKind): String = kind.label

    /** 批量兜底：逐条独立，结果与入参同序；单条兜底失败也由内部钳制兜住。 */
    fun handleAll(requests: List<BlankRequest>): List<BlankOutcome> {
        return requests.map { handle(it) }
    }

    /** 空笠面：无任何可用骨架，整体回中性默认值，备注说明是空白态兜底。 */
    private fun handleEmpty(): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_EMPTY,
            kindLabel = BlankKind.EMPTY_SURFACE.label,
            note = "笠面为空，按中性默认笠面落值，等待后续补料",
            safeDiameter = BlankLimits.DEFAULT_DIAMETER,
            safeHeight = BlankLimits.DEFAULT_HEIGHT,
            safeRibs = BlankLimits.DEFAULT_RIBS
        )
    }

    /** 零笠径：笠径不可为零，抬到最小可行径；高与骨数沿用请求，非法部分另行钳制。 */
    private fun handleZeroDiameter(request: BlankRequest): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_ZERO_DIAMETER,
            kindLabel = BlankKind.ZERO_DIAMETER.label,
            note = "笠径为零，钳制到最小可行笠径",
            safeDiameter = BlankLimits.DIAMETER_MIN,
            safeHeight = safeHeight(request.height),
            safeRibs = safeRibs(request.ribs)
        )
    }

    /** 负竹骨数：根数不可为负，抬到最小骨数；径与高沿用并钳制。 */
    private fun handleNegativeRibs(request: BlankRequest): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_NEGATIVE_RIBS,
            kindLabel = BlankKind.NEGATIVE_RIBS.label,
            note = "竹骨数为负，钳制到最小骨数",
            safeDiameter = safeDiameter(request.diameter),
            safeHeight = safeHeight(request.height),
            safeRibs = BlankLimits.RIBS_MIN
        )
    }

    /** 全 NaN：三项都不可信，整体回中性默认；不做局部钳制，避免混合出矛盾骨架。 */
    private fun handleAllNan(): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_ALL_NAN,
            kindLabel = BlankKind.ALL_NAN.label,
            note = "参数全为非有限值，整体回中性默认笠面",
            safeDiameter = BlankLimits.DEFAULT_DIAMETER,
            safeHeight = BlankLimits.DEFAULT_HEIGHT,
            safeRibs = BlankLimits.DEFAULT_RIBS
        )
    }

    /** 极巨：三项分别压到上限，保留大笠的量级观感，不触发几何溢出。 */
    private fun handleOversized(request: BlankRequest): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_OVERSIZED,
            kindLabel = BlankKind.OVERSIZED.label,
            note = "输入超上限，钳制到最大可行尺度",
            safeDiameter = BlankLimits.DIAMETER_MAX,
            safeHeight = BlankLimits.HEIGHT_MAX,
            safeRibs = BlankLimits.RIBS_MAX
        )
    }

    /** 极微：三项分别压到下限，保留小笠的量级观感。 */
    private fun handleUndersized(request: BlankRequest): BlankOutcome {
        return BlankOutcome(
            handled = true,
            fallbackCode = BlankLimits.CODE_UNDERSIZED,
            kindLabel = BlankKind.UNDERSIZED.label,
            note = "输入低于下限，钳制到最小可行尺度",
            safeDiameter = BlankLimits.DIAMETER_MIN,
            safeHeight = BlankLimits.HEIGHT_MIN,
            safeRibs = BlankLimits.RIBS_MIN
        )
    }

    /** 笠径钳制：非有限值回默认，有限值夹在上下限之间。 */
    private fun safeDiameter(diameter: Double): Double {
        if (!diameter.isFinite()) {
            return BlankLimits.DEFAULT_DIAMETER
        }
        return diameter.coerceIn(BlankLimits.DIAMETER_MIN, BlankLimits.DIAMETER_MAX)
    }

    /** 笠高钳制：口径同笠径。 */
    private fun safeHeight(height: Double): Double {
        if (!height.isFinite()) {
            return BlankLimits.DEFAULT_HEIGHT
        }
        return height.coerceIn(BlankLimits.HEIGHT_MIN, BlankLimits.HEIGHT_MAX)
    }

    /** 骨数钳制：非有限不可能（Int 入参），只夹上下限。 */
    private fun safeRibs(ribs: Int): Int {
        return ribs.coerceIn(BlankLimits.RIBS_MIN, BlankLimits.RIBS_MAX)
    }
}
