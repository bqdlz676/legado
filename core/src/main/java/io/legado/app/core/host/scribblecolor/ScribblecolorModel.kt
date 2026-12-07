package io.legado.app.core.host.scribblecolor

/**
 * 笔色纸色判定模型（纯 JVM 纯数据：ARGB 打包为 Int，亮度只做整数加权，不持有任何 UI 类型；
 * 本包独立声明色调、判定标记与事件，不引用其他 host 包）。
 *
 * 颜色一律按 32 位 ARGB Int 打包：最高 8 位 alpha，其后 R、G、B 各 8 位；
 * 亮度近似用 30/59/11 加权，量程 0–1000，全程无浮点。
 */

/** 色调：LIGHT 偏亮；DARK 偏暗；NEUTRAL 居中过渡带。 */
enum class Tone {

    LIGHT,
    DARK,
    NEUTRAL,
}

/** 颜色判定标记：OK 对比充足；LOW_CONTRAST 对比不足需描边；INVALID 输入非法。 */
enum class ColorMark {

    OK,
    LOW_CONTRAST,
    INVALID,
}

/**
 * 宿主显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么用 sealed 而非裸布尔：上层按状态分流，四态穷尽可查，
 * 不允许用 null 兜底掩盖未覆盖的分支。
 */
sealed interface ColorStage {

    /** 笔纸对比充足，无需描边。 */
    data object Ready : ColorStage

    /** 对比不足，需要附加描边保证可读。 */
    data object Degraded : ColorStage

    /** 尚未喂入颜色现场。 */
    data object Empty : ColorStage

    /** 输入被判定非法，报告归零位。 */
    data object Failed : ColorStage
}

/**
 * 一次颜色判定的只读报告：笔 / 纸色调、对比近似值、是否需描边、描边色。
 *
 * @property penArgb 笔色 ARGB 打包值。
 * @property paperArgb 纸色 ARGB 打包值。
 * @property penTone 笔色色调。
 * @property paperTone 纸色色调。
 * @property contrastApprox 笔纸亮度差近似（0–1000，越大越分明）。
 * @property needsOutline 是否需要描边。
 * @property outlineArgb 建议描边色 ARGB 打包值。
 * @property nowMs 入参时间戳，不取系统钟。
 */
data class ColorReport(
    val penArgb: Int,
    val paperArgb: Int,
    val penTone: Tone,
    val paperTone: Tone,
    val contrastApprox: Int,
    val needsOutline: Boolean,
    val outlineArgb: Int,
    val nowMs: Long,
)

/**
 * 一次颜色判定回执：报告 + 标记 + 可读原因；非法时报告归零位，原因非空。
 *
 * @property report 计算出的颜色快照。
 * @property mark 判定标记。
 * @property reason 拦截原因；正常通过为空串。
 */
data class ColorOutcome(
    val report: ColorReport,
    val mark: ColorMark,
    val reason: String,
)

/**
 * 颜色状态机输入事件封闭集合。
 *
 * 视觉层只把「笔色 + 纸色 + 时间戳」翻译成这些事件；
 * 亮度、对比、描边色口径全部收口在 [ScribblecolorHost]，外部不得就地改调色规则。
 */
sealed interface ColorEvent {

    /** 喂入一次配色现场，请求判定；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Inspect(
        val penArgb: Int,
        val paperArgb: Int,
        val nowMs: Long,
    ) : ColorEvent

    /** 复位：回到无现场初始态；累计统计不清零。 */
    data object Reset : ColorEvent
}
