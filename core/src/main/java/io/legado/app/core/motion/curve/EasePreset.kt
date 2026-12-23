package io.legado.app.core.motion.curve

/**
 * 六条标准缓动预设：标准 / 入场 / 出场 / 强调 / 缓停 / 回弹前段。
 *
 * 〔为什么需要本件〕常见动效手感收敛成六条命名曲线，上层按场景取枚举，不在代码里散落
 * 控制点魔法数。前五条为单调曲线（y∈[0,1]）；回弹前段允许 y 轻微冲高，用于弹簧动效的
 * 前段预演，不参与单调校验口径。
 *
 * 〔分工边界〕本件只产出 [EaseCurve] 与用途注释；不缓存采样、不消毒控制点。
 *
 * @property curve 贝塞尔缓动曲线
 * @property label 曲线中文名（留痕与调试用）
 * @property usage 适用场景与手感说明
 */
enum class EasePreset(
    val curve: EaseCurve,
    val label: String,
    val usage: String,
) {
    /** 标准：Material 标准缓动，起手稍快、末尾收稳，通用过渡。 */
    STANDARD(
        EaseCurve(x1 = 0.4, y1 = 0.0, x2 = 0.2, y2 = 1.0),
        "标准",
        "通用过渡：起手稍快、末尾收稳，面板 / 浮层换位默认取此条。",
    ),

    /** 入场：进场加速快、末尾收稳，元素由远及近落入画面。 */
    ENTER(
        EaseCurve(x1 = 0.0, y1 = 0.0, x2 = 0.2, y2 = 1.0),
        "入场",
        "进场入画：起步即加速、末段压稳，卡片 / 条目浮现取此条。",
    ),

    /** 出场：起步缓、末段加速离开，元素退走不拖沓。 */
    EXIT(
        EaseCurve(x1 = 0.4, y1 = 0.0, x2 = 1.0, y2 = 1.0),
        "出场",
        "退场离开：起步缓、末段加速，浮层 / 提示收起取此条。",
    ),

    /** 强调：先快后稳的重点强调，短程突出关键元素。 */
    EMPHASIZE(
        EaseCurve(x1 = 0.2, y1 = 0.0, x2 = 0.0, y2 = 1.0),
        "强调",
        "重点强调：短程先快后稳，按钮按压、标记点亮取此条。",
    ),

    /** 缓停：渐入渐出，两端都柔，长距离平移不突兀。 */
    SLOW_STOP(
        EaseCurve(x1 = 0.25, y1 = 0.1, x2 = 0.25, y2 = 1.0),
        "缓停",
        "渐入渐出：两端都柔，长距离位移 / 绢帛飘动取此条。",
    ),

    /** 回弹前段：y 轻微冲高后回落，模拟弹簧回弹的前段走势。 */
    SPRING_PREVIEW(
        EaseCurve(x1 = 0.175, y1 = 0.885, x2 = 0.32, y2 = 1.275),
        "回弹前段",
        "弹簧预演：进度轻微冲高再回落，配欠阻尼弹簧前段使用。",
    ),
    ;

    companion object {
        /** 按中文名取预设；未知名回落 [STANDARD]，不抛异常。 */
        fun byLabel(label: String): EasePreset =
            values().firstOrNull { it.label == label } ?: STANDARD
    }
}
