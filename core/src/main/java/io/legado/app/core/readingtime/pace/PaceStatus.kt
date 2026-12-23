package io.legado.app.core.readingtime.pace

/**
 * 效率估算的样本充分性标记。
 *
 * 为什么单列标记而不是给假速率：样本不足时硬算一个字数 / 分钟会被上层当成真实阅读速度
 * 展示；显式 [Insufficient] 让界面走「样本不足」占位分支，而不是渲染一个不可信的假值。
 */
sealed interface PaceStatus {

    /** 有效样本数达到下限，速率可信可展示。 */
    data object Enough : PaceStatus

    /** 有效样本不足；速率字段恒为 0，上层必须展示样本不足占位，不得当成真实速度。 */
    data object Insufficient : PaceStatus
}
