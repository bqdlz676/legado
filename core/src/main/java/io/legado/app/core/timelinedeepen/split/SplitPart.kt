package io.legado.app.core.timelinedeepen.split

/**
 * 逐年切开后的单片（不可变纯数据；一片只覆盖一个公历年）。
 *
 * 为什么一片一年：跨年事件按年份边界切开后，每片归属唯一朝代、年份唯一，回查与标签
 * 都不用再做年内二次切分；相邻同年同朝的合并归视觉侧，本层保留最细粒度以便核对时长
 * 守恒。
 *
 * 〔口径〕
 * - [partIndex] 为片在原事件内的序号，从 0 起按年序递增；同事件内不跳号。
 * - [dynastyName] 取数值区间命中的朝代名；无朝代覆盖时取 [UNMATCHED]，不捏造归属。
 * - [yearCount] 恒为 1；同事件各片 [yearCount] 之和 = 原事件闭区间年数（时长守恒）。
 */
data class SplitPart(
    /** 回查所属事件的 id。 */
    val eventId: String,
    /** 片在原事件内的序号（0 起，年序递增）。 */
    val partIndex: Int,
    /** 本片覆盖的公历年（带符号数值）。 */
    val year: Int,
    /** 命中朝代名；未覆盖为 [UNMATCHED]。 */
    val dynastyName: String,
) {

    /** 本片年数；单片一年，恒为 1。 */
    val yearCount: Int
        get() = 1

    /** 是否未被任何朝代覆盖；供回执统计与视觉侧留白标记。 */
    val isUnmatched: Boolean
        get() = dynastyName == UNMATCHED

    companion object {
        /** 无朝代覆盖时的归属名；固定常量，避免散落字面量。 */
        const val UNMATCHED: String = "未系朝代"
    }
}
