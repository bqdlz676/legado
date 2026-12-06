package io.legado.app.core.motion.spring

/**
 * 四档弹簧预设：清墨、涟漪、坠石、绢颤，各带物理参数与用途注释。
 *
 * 〔为什么需要本件〕东方美学动效按手感分四类：落定要稳、荡开要柔、沉坠要沉、轻颤要灵。
 * 把四类手感固化成预设，上层只选枚举，不散落魔法刚度 / 阻尼 / 质量。
 *
 * 〔分工边界〕本件只产出 [SpringSpec] 与用途说明；不积分、不判定静止。参数取值对齐
 * [SpringSpec.state] 三态：涟漪 / 绢颤欠阻尼，坠石过阻尼，清墨近临界。
 *
 * @property spec 弹簧物理规格
 * @property label 预设中文名（留痕与调试用）
 * @property usage 用途与手感说明
 */
enum class SpringPreset(
    val spec: SpringSpec,
    val label: String,
    val usage: String,
) {
    /**
     * 清墨：轻度欠阻尼（ζ = 26 / (2·√220) ≈ 0.88），面板落定、墨痕收笔，
     * 允许极轻微过冲后归位，不飘不抖。之所以不调到 ζ = 1 的临界档：临界档完全没有过冲，
     * 收笔那一下会显得「硬停」，反而失掉墨痕的余韵。
     */
    INK_SETTLE(
        SpringSpec(stiffness = 220.0, damping = 26.0, mass = 1.0),
        "清墨",
        "面板落定、墨痕收笔：轻度欠阻尼，极轻微过冲后归位，不飘。",
    ),

    /** 涟漪：欠阻尼低刚度，波纹扩散、光点荡开，一圈圈缓慢回弹。 */
    RIPPLE(
        SpringSpec(stiffness = 120.0, damping = 10.0, mass = 0.8),
        "涟漪",
        "波纹扩散、光点荡开：欠阻尼低刚度，一圈圈荡出缓慢回弹。",
    ),

    /** 坠石：过阻尼慢拖，重物沉坠、卡片压落，无回弹，压到底即停。 */
    DROPPED_STONE(
        SpringSpec(stiffness = 90.0, damping = 30.0, mass = 1.6),
        "坠石",
        "重物沉坠、卡片压落：过阻尼慢拖，无回弹，压到底即停。",
    ),

    /** 绢颤：轻质量高频欠阻尼，绢帛轻颤、边角抖动，颤幅小、衰减快。 */
    SILK_TREMBLE(
        SpringSpec(stiffness = 260.0, damping = 8.0, mass = 0.4),
        "绢颤",
        "绢帛轻颤、边角抖动：轻质量高频欠阻尼，颤幅小、衰减快。",
    ),
    ;

    companion object {
        /** 按中文名取预设；未知名回落 [INK_SETTLE]，不抛异常。 */
        fun byLabel(label: String): SpringPreset =
            values().firstOrNull { it.label == label } ?: INK_SETTLE
    }
}
