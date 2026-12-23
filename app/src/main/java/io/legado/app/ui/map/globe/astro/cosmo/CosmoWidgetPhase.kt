package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 道相三挂件的四态表（纯 JVM，无 Compose 依赖：状态判定要能在单测里断言，
 * 若把枚举塞进 composable 文件，纯 JVM 测试就得拖 Compose 运行时进来，边界会糊）。
 *
 * 〔为什么是四态〕验收要求“三挂件悬停/按下/禁用三态各有可见差异且禁用不响应点击”，
 * 加上默认的空闲态共四态。[CosmoWidgetPhase.isDistinguishable] 把“有可见差异”变成可计算判据，
 * 否则这条验收只能靠人眼看，二十条线各写一遍就各不相同。
 */
enum class CosmoWidgetPhase {
    IDLE,
    HOVER,
    PRESSED,
    DISABLED,
    ;

    /**
     * 三态是否两两可区分：alpha 至少要出现 3 个不同值才算。
     * 为什么以 3 而非 4 为界：空闲与悬停允许共用同一 alpha（悬停靠辉光半径 / 底面色区分），
     * 但按下与禁用必须各自独占一个值，否则“按下没反馈”“禁用看不出”就会同时出现。
     */
    companion object {
        fun isDistinguishable(): Boolean = entries.map { alphaOf(it) }.toSet().size >= 3
    }
}

/**
 * 各态的可见差异（同一 token 的 alpha 乘子，不新增颜色）。
 *
 * 禁用态为什么引用 [CosmoParams.DISABLED_OPACITY] 而不是自己写一个数：规格 §4.3 第 10 条给的禁用 alpha
 * 只有一个值（0.30），本文件旧版写死 0.38f——同一语义两个数，UI 半按 0.30 半按 0.38 就是「部分件禁用得浅」。
 * 同值必须同源，不许并列。
 */
fun alphaOf(phase: CosmoWidgetPhase): Float = when (phase) {
    CosmoWidgetPhase.IDLE -> 1f
    CosmoWidgetPhase.HOVER -> 1f
    // 0.86 是自选值（规格未定「按下」的 alpha）：比禁用 0.30 亮得多（按下不是不可用），
    // 又比 IDLE 1.0 略沉，给出「被压住」的即时触感。只此一处，不要别处再写 0.85/0.9。
    CosmoWidgetPhase.PRESSED -> 0.86f
    CosmoWidgetPhase.DISABLED -> CosmoParams.DISABLED_OPACITY
}

/** 悬停时辉光半径放大比例：只在有辉光的件上生效（节气盘），别处无辉光即无差。 */
const val HOVER_GLOW_SCALE: Float = 1.08f

/**
 * 纯函数状态判定：禁用优先于一切（禁用手势后不该再出现按下 / 悬停态）；
 * 按下优先于悬停（按压是更短促、更需要即时反馈的意图）。
 */
fun phaseOf(enabled: Boolean, pressed: Boolean, hovered: Boolean): CosmoWidgetPhase = when {
    !enabled -> CosmoWidgetPhase.DISABLED
    pressed -> CosmoWidgetPhase.PRESSED
    hovered -> CosmoWidgetPhase.HOVER
    else -> CosmoWidgetPhase.IDLE
}

/** 读屏可念的态名：三态必须有语义差异，否则视障用户只能靠猜（辅助功能要求）。 */
fun textOf(phase: CosmoWidgetPhase): String = when (phase) {
    CosmoWidgetPhase.IDLE -> "可操作"
    CosmoWidgetPhase.HOVER -> "悬停"
    CosmoWidgetPhase.PRESSED -> "按下"
    CosmoWidgetPhase.DISABLED -> "不可操作"
}
