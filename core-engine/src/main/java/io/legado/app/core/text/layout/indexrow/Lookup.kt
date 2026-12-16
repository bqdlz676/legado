package io.legado.app.core.text.layout.indexrow

/**
 * 反查命中：组号 + 组内序号（均 0 基），命中种类留痕。
 *
 * @property groupIndex 命中所在组的 0 基序号。
 * @property rowIndex 命中在组内的 0 基序号，与归组后顺序一致。
 * @property workHit 命中项为 WORK 层级（全书头）。
 * @property orphanHit 命中项落在孤儿卷组。
 */
data class Lookup(
    val groupIndex: Int,
    val rowIndex: Int,
    val workHit: Boolean,
    val orphanHit: Boolean,
) {

    companion object {

        /**
         * 按 id 反查所在组与组内序号。
         *
         * @param grouped 归组结果。
         * @param id 待查索引项 id；不存在返 null，miss 由调用方计入统计。
         * @return 命中返回 [Lookup]；id 不存在返 null。
         */
        fun lookup(grouped: Grouped, id: String): Lookup? {
            grouped.groups.forEachIndexed { groupIndex, group ->
                group.rows.forEachIndexed { rowIndex, row ->
                    if (row.entry.id == id) {
                        return Lookup(
                            groupIndex = groupIndex,
                            rowIndex = rowIndex,
                            workHit = row.entry.level == RowLevel.WORK,
                            orphanHit = row.orphan,
                        )
                    }
                }
            }
            return null
        }
    }
}
