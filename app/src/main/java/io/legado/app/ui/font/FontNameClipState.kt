package io.legado.app.ui.font

/**
 * 字体名显示宽度裁剪状态机 · 状态 / 事件 / 拒绝原因契约（WB254，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明 sealed 状态、事件、拒绝原因码、输入快照与裁剪结果数据模型；
 * 按可用宽度与逐字宽累加、省略位落位、零宽字符不占宽的规则收口在 [FontNameClamper] 的 reduce 内。
 * 本层不持有可变状态、不接平台 `Paint` / `Typeface`、不读全局配置、不做 sp→px 换算。
 *
 * 〔分域 · W22〕本件只算「字体显示名称在给定可用宽度下的逐字裁剪与省略位」：
 *  - 不做注册表缓存编排（归 [FontRegistry]）；
 *  - 不算预览行框几何度量（归 [PreviewMetricCalculator]）；
 *  - 不推网格列数与分页（归 [FontPreviewGridLayout]）；
 *  - 不裁字体子集体积预算（归 [FontSubsetBudgeter]）。
 *
 * 〔边界口径〕六类入口情形各落显式分支：可用宽非正、可见字宽非正、名称为空、
 * 省略号宽超可用宽、名称长度超上限五类非法入参落 [FontNameClipState.Rejected]，
 * 携带结构化原因与原始快照；全角 / 零宽字符混排走确定序成功分支。
 * 不存在 `null` 兜底、不存在静默降级、不存在空白成功态。
 */

/** 裁剪阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。 */
object FontNameClipSpec {

    /**
     * 截断时追加在保留名称后的省略标记。
     *
     * 沿用仓内既有单字符省略号口径：
     * `app/src/main/java/io/legado/app/ui/card/CardMetaState.kt:52`
     * `CardMetaBudget.ELLIPSIS = "…"`（U+2026）；本件不另造省略字形。
     */
    const val ELLIPSIS: String = "…"

    /**
     * 省略记号默认占位宽度单位（兜底：规格未给名称标签省略号字形宽）。
     *
     * 单位口径锚 `app/src/main/java/io/legado/app/ui/card/CardMetaState.kt:26`
     * `CardMetaBudget.UNIT_PER_CHAR = 1`（一字符槽 = 1 单位，真实字形宽由接线层回填）；
     * 省略号按一个字符槽计 = 1 单位。调用方可在事件入参覆盖本默认值。
     */
    const val DEFAULT_ELLIPSIS_UNITS: Float = 1f

    /**
     * 名称长度上限（含）：同域先例锚
     * `app/src/main/java/io/legado/app/ui/font/FontPreviewState.kt:167`
     * `FontPreviewSpec.MAX_SAMPLE_CHARS = 20`（预览格一行标签样文同档 20 字符）。
     *
     * 兜底理由：`docs/落文-规格切片/切片-14-字体系统.md:7` 只载子集体积 ≤200KB 与字号档，
     * 无字体显示名称字数条文；名称标签与预览样文共用同一行展示通道，沿用 20 字符上限。
     * 超出即疑名称串号，整条拒绝，不静默截断到上限。调参只改本常量与对应单测。
     */
    const val MAX_NAME_CHARS: Int = 20
}

/**
 * 状态机拒绝原因码：五类非法分支各一枚显式码；不存在裸字符串原因、不存在 `null` 兜底。
 */
enum class ClipRejectReason {

    /** 可用宽度非正：可用宽 ≤ 0，名称占格无定义，交调用方修正宽度入参。 */
    NON_POSITIVE_AVAILABLE_WIDTH,

    /** 可见字宽非正：可见字符探针宽 ≤ 0，或字宽清单与名称长度不齐，交调用方修正字宽入参。 */
    NON_POSITIVE_CHAR_WIDTH,

    /** 名称为空：名称长度为零，无可裁剪对象，交调用方回传有效名称。 */
    EMPTY_NAME,

    /** 省略记号宽超可用宽：省略号本身放不下，保留区无从落位；交调用方放宽宽度或换窄记号。 */
    ELLIPSIS_WIDER_THAN_AVAILABLE,

    /** 名称长度超上限：字符数超过 [FontNameClipSpec.MAX_NAME_CHARS]，疑名称串号；交接线层核对来源。 */
    NAME_ABOVE_UPPER_BOUND,
}

/**
 * 单次裁剪输入快照（不可变）。
 *
 * @param name 字体显示名称原串；不就地改动。
 * @param availableWidth 可用宽度（单位与字宽清单同口径；本件不做 sp→px 换算）。
 * @param ellipsisWidth 省略记号占位宽度；默认 [FontNameClipSpec.DEFAULT_ELLIPSIS_UNITS]。
 * @param charWidths 逐字宽清单，按下标与 [name] 一一对齐；零宽字符的探针值不参与占宽。
 */
data class FontNameClipInput(
    val name: String,
    val availableWidth: Float,
    val ellipsisWidth: Float,
    val charWidths: List<Float>,
)

/**
 * 放得下结果（不可变纯数据）：整名无需省略即可上屏。
 *
 * @param name 原样回传的完整名称。
 * @param usedWidth 可见字符累加占用宽（零宽字符计 0）。
 * @param visibleCharCount 可见字符个数（不含零宽 / 不可见字符）。
 */
data class FontNameFit(
    val name: String,
    val usedWidth: Float,
    val visibleCharCount: Int,
)

/**
 * 裁剪结果（不可变纯数据）：前缀保留 + 省略号落位。
 *
 * @param clippedName 上屏串 = 保留前缀 + [FontNameClipSpec.ELLIPSIS]。
 * @param keptCount 保留字符个数（含未占宽的零宽字符）。
 * @param droppedCount 被裁掉的字符个数 = 原长 − [keptCount]。
 * @param cutIndex 省略位（保留区右开下标，等于 [keptCount]）。
 * @param keptVisibleWidth 保留区可见字符累加宽（零宽字符计 0）。
 * @param ellipsisWidth 原样回传的省略记号宽。
 * @param usedWidth 上屏总宽 = [keptVisibleWidth] + [ellipsisWidth]。
 */
data class FontNameClip(
    val clippedName: String,
    val keptCount: Int,
    val droppedCount: Int,
    val cutIndex: Int,
    val keptVisibleWidth: Float,
    val ellipsisWidth: Float,
    val usedWidth: Float,
)

/**
 * 状态机状态。三态覆盖：未裁剪 / 放得下 / 已裁剪 / 拒绝。
 * 所有可失败分支都携带原因或明细，不出现静默空白态。
 */
sealed interface FontNameClipState {

    /** 未裁剪：尚无一次有效裁剪请求；首次裁剪由 [FontNameClipEvent.ClipRequested] 迁入。 */
    object Idle : FontNameClipState

    /**
     * 放得下：可见累加宽未超可用宽，整名上屏，不加省略号。
     *
     * @param fit 整名适配结果，见 [FontNameFit]。
     */
    data class Fitted(
        val fit: FontNameFit,
    ) : FontNameClipState

    /**
     * 已裁剪：整名超宽，前缀保留后落省略号；省略位与计数见 [clip]。
     *
     * @param clip 裁剪结果，见 [FontNameClip]。
     */
    data class Clipped(
        val clip: FontNameClip,
    ) : FontNameClipState

    /**
     * 拒绝：入参非法，[reason] 为结构化原因码，[detail] 带回触发分支的关键数值；
     * 原始入参在 [snapshot] 中原样保留，便于上层定位测量问题。
     *
     * @param reason 拒绝原因码，见 [ClipRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值。
     * @param snapshot 触发拒绝时的原始输入快照。
     */
    data class Rejected(
        val reason: ClipRejectReason,
        val detail: String,
        val snapshot: FontNameClipInput,
    ) : FontNameClipState
}

/**
 * 状态机事件。名称、可用宽、省略号宽与逐字宽清单在 [ClipRequested] 内带入；
 * 本层不直接读注册表 / 测量框架，不接平台 `Paint` 度量。
 */
sealed interface FontNameClipEvent {

    /**
     * 请求按给定可用宽与逐字宽清单裁剪字体名。
     *
     * @param name 字体显示名称；为空落 [ClipRejectReason.EMPTY_NAME]，
     *   长于 [FontNameClipSpec.MAX_NAME_CHARS] 落 [ClipRejectReason.NAME_ABOVE_UPPER_BOUND]。
     * @param availableWidth 可用宽度；≤ 0 落 [ClipRejectReason.NON_POSITIVE_AVAILABLE_WIDTH]。
     * @param ellipsisWidth 省略记号宽；≤ 0 或大于可用宽落
     *   [ClipRejectReason.ELLIPSIS_WIDER_THAN_AVAILABLE]，默认
     *   [FontNameClipSpec.DEFAULT_ELLIPSIS_UNITS]。
     * @param charWidths 逐字宽清单，按下标对齐 [name]；长度不齐或可见字宽 ≤ 0 落
     *   [ClipRejectReason.NON_POSITIVE_CHAR_WIDTH]。
     */
    data class ClipRequested(
        val name: String,
        val availableWidth: Float,
        val ellipsisWidth: Float = FontNameClipSpec.DEFAULT_ELLIPSIS_UNITS,
        val charWidths: List<Float>,
    ) : FontNameClipEvent
}
