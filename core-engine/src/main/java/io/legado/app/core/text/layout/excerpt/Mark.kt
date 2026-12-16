package io.legado.app.core.text.layout.excerpt

/**
 * 一条读者划线批注：回源到「第几章第几字」，半开区间 `[charStart, charEnd)`，与 Kotlin `until` 同口径。
 *
 * 为什么独立成值对象：导出书摘要能逐条回源定位章节与字位，区间、批注、时刻三者必须打包成
 * 不可变记录，散在调用方就会出现「批注挂错段、时刻取成导出时间」的对账事故。
 *
 * @property chapterIndex 章节序号（全书章序，0 起；跨章划线归起点所在章，跨章拆分归上层）。
 * @property charStart 起始字序号（含）。
 * @property charEnd 结束字序号（不含）。
 * @property note 批注文本；纯划线无批注为 `null`，纯空白串按无批注处理。
 * @property createdAt 划线时刻（epoch 毫秒，入参长整型；本层不读系统时钟）。
 */
data class Mark(
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val note: String? = null,
    val createdAt: Long,
) {

    /** 覆盖字数：半开区间长度；非法区间不回退成正数，交由 [invalid] 判废。 */
    val length: Int get() = charEnd - charStart

    /** 非法区间：`end ≤ start`，不含任何字；归并 / 去重 / 排序不得当成有效摘录。 */
    val invalid: Boolean get() = charEnd <= charStart

    /** 是否带批注：`null` 与纯空白都算无批注，避免「打了一串空格」抢占去重保留位。 */
    val hasNote: Boolean get() = !note.isNullOrBlank()

    /** 归一化较小端（含）：反向拖选导致起止颠倒时，比较与合并一律以归一化端为准。 */
    private val lo: Int get() = minOf(charStart, charEnd)

    /** 归一化较大端（不含）。 */
    private val hi: Int get() = maxOf(charStart, charEnd)

    /**
     * 与另一划线是否同章同区间。
     *
     * 为什么按归一化端比较：同一处被反复划到，第二次可能反向拖选，起止颠倒；只比裸字段会把
     * 同一段误判成两条，去重就漏不掉重复。
     */
    fun sameRangeAs(other: Mark): Boolean =
        chapterIndex == other.chapterIndex && lo == other.lo && hi == other.hi
}
