package io.legado.app.core.readpace.pace

/**
 * 每千字耗时估计的样本充分性标记。
 *
 * 为什么单列封闭标记而不是给假耗时：样本不足时硬算一个毫秒 / 千字会被上层当成真实阅读节奏
 * 展示；显式 [Insufficient] 让界面走「样本不足、使用默认节奏」分支，不渲染不可信的假值。
 */
sealed interface PaceThousandStatus {

    /** 有效样本（剔除离群后）达到下限，耗时估计可信可展示。 */
    data object Enough : PaceThousandStatus

    /** 有效样本不足；耗时字段回落到默认值，上层必须标注默认节奏，不得当成实测速度。 */
    data object Insufficient : PaceThousandStatus
}
