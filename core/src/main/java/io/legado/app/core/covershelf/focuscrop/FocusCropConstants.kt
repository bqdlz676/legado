package io.legado.app.core.covershelf.focuscrop

/**
 * 封面裁切 · 焦点偏移常量档（纯 JVM，零 Android / ui / 时间依赖）。
 * 为什么集中在本件：人像上移份额、焦点边距余量都是可调观感口径，集中一处便于单测
 * 反例回源；本件只载不可变数值，不做计算、不读配置表。
 */
object FocusCropConstants {

    /** 人像焦点上移份额：识别人像时焦点纵轴向上挪此份额；人眼多居上半幅，下压会裁掉面部。 */
    const val PERSON_BIAS_UP: Double = 0.12

    /** 焦点边距余量（相对画幅）：偏上 / 偏侧后的焦点仍须离边 ≥ 此余量，避免裁窗贴边切空。 */
    const val FOCUS_MARGIN: Double = 0.08

    /** 焦点合法区间下界：相对坐标不得低于此值；与 [FOCUS_MARGIN] 区分，后者是偏移后余量。 */
    const val FOCUS_MIN: Double = 0.0

    /** 焦点合法区间上界：相对坐标不得高于此值。 */
    const val FOCUS_MAX: Double = 1.0
}
