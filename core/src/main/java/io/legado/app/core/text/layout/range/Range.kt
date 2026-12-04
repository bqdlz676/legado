package io.legado.app.core.text.layout.range

/**
 * 选区区间：半开 [start, end)，含首字、不含尾字；归一化后 start ≤ end。
 *
 * 〔反向选〕触点顺序不保证先左后右（回拖、竖排反拖都可能颠倒）：[of] 构造时
 * start 晚于 end 即自动交换并标 [reversed]，反向选不许丢选区；交换后两端内容不变。
 *
 * 〔点选〕两端锚点重合标 [collapsed]，长度 0，对应落点尚未拖开的点选态。
 *
 * 〔无效〕任一端锚点 invalid 时整区间标 [invalid]，不交换、不裁段，交由上游兜底；
 * 此类区间豁免 start ≤ end 断言。其余区间构造后恒满足 start ≤ end。
 */
data class Range(
    val start: Anchor,
    val end: Anchor,
    val reversed: Boolean = false,
    val collapsed: Boolean = false,
    val invalid: Boolean = false,
) {

    init {
        // 输出恒 start ≤ end：主构造器留给反序列化等已保序场景；
        // invalid 区间不参与序比较，豁免此断言。
        if (!invalid) {
            require(start.before(end) || start.equal(end)) {
                "range start must be before or equal end"
            }
        }
    }

    companion object {

        /**
         * 安全构造：归一化起止方向。
         * 两端皆有效时，颠倒换位标 [reversed]；重合标 [collapsed]；
         * 任一端无效时标 [invalid]，原样挂锚点不交换。
         */
        fun of(start: Anchor, end: Anchor): Range {
            if (start.invalid || end.invalid) {
                return Range(start = start, end = end, invalid = true)
            }
            val reversed = start.after(end)
            val lo = if (reversed) end else start
            val hi = if (reversed) start else end
            return Range(
                start = lo,
                end = hi,
                reversed = reversed,
                collapsed = lo.equal(hi),
            )
        }
    }
}
