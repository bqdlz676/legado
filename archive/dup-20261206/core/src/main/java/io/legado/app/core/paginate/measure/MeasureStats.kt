package io.legado.app.core.paginate.measure

/**
 * 测量计数 monoid：字符数 / 行数 / 换行数三个可加计数的只读快照。
 *
 * 〔结合律〕[merge] 满足结合律：`(a merge b) merge c == a merge (b merge c)`，故多章、
 * 多页的计数可任意分块统计再合并，结果与一次性累计一致；单位元为 [MeasureStats]()
 * （全零），`zero merge x == x`。字段全 `val`、合并返回新实例，不就地累加，便于在
 * 流式分页里分帧留存快照而不污染历史。
 *
 * @param chars 累计字符数（UTF-16 code unit 口径，与 [TextMeasure.widthOf] 同系）
 * @param lines 累计断出的行数
 * @param wraps 累计触发的换行次数（一次断行记一次；与行数差 1 以内）
 */
data class MeasureStats(
    val chars: Int = 0,
    val lines: Int = 0,
    val wraps: Int = 0,
) {

    /**
     * 在本快照上累加增量，返回新快照；增量为负属脏数据，本层不钳制，交调用方校验。
     */
    fun bump(chars: Int, lines: Int, wraps: Int): MeasureStats =
        MeasureStats(
            chars = this.chars + chars,
            lines = this.lines + lines,
            wraps = this.wraps + wraps,
        )

    /** 取当前快照自身（不可变值，直接返回；预留快照语义位，便于日后挂时间戳 / 版本号）。 */
    fun snapshot(): MeasureStats = this

    /**
     * 合并另一快照（monoid 二元运算）：三计数分别相加；交换律同样成立，块序不影响结果。
     */
    fun merge(other: MeasureStats): MeasureStats =
        MeasureStats(
            chars = chars + other.chars,
            lines = lines + other.lines,
            wraps = wraps + other.wraps,
        )
}
