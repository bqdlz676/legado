package io.legado.app.core.text.layout.readpos

/**
 * 阅读位置槽：归属书号 + 章序号 + 页序号 + 章内字偏移 + 记账时间戳。
 *
 * 〔口径〕
 * - [invalid]：bookKey 空白（没书号无法归属）或 chapterIndex <0；上层应先过滤再记账。
 * - [noPage]：pageIndex <0 允许保留（只知章不知页也算有效位置），取回落章首并由界面明示。
 * - [assumed]：stampMs ≤0 归 0，时间不可信但位置仍可用。
 *
 * @property bookKey 书号；空白即无法归属。
 * @property chapterIndex 章序号；<0 判非法。
 * @property pageIndex 页序号；<0 标 [noPage]，不判非法。
 * @property charOffset 章内字偏移；本层只存不校验。
 * @property stampMs 记账时间戳（毫秒）；≤0 归 0 并标 [assumed]。
 */
data class Slot(
    val bookKey: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val charOffset: Int,
    val stampMs: Long,
) {

    /** 无书号或章序号为负：无法归属，记账跳过。 */
    val invalid: Boolean get() = bookKey.isBlank() || chapterIndex < 0

    /** 只知章不知页；仍属有效位置，取回时落章首。 */
    val noPage: Boolean get() = !invalid && pageIndex < 0

    /** 时间戳不可信（≤0 已归 0）；位置本身仍可用。 */
    val assumed: Boolean get() = !invalid && stampMs <= 0L

    companion object {
        /** 组装位置槽；stampMs ≤0 归 0，由 [assumed] 标出时间不可信。 */
        fun of(
            bookKey: String,
            chapterIndex: Int,
            pageIndex: Int,
            charOffset: Int,
            stampMs: Long,
        ): Slot = Slot(
            bookKey = bookKey,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            charOffset = charOffset,
            stampMs = if (stampMs <= 0L) 0L else stampMs,
        )
    }
}
