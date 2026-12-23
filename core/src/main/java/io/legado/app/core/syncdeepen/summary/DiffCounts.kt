package io.legado.app.core.syncdeepen.summary

/**
 * 差异计数画像：本地 / 远端条目总数差 + 按类别的新增 / 更新 / 删除计数。
 * 不可变；缺类别按 0 计，不抛缺键异常。
 *
 * @param localTotal 本地侧条目总数。
 * @param remoteTotal 远端侧条目总数。
 * @param byCategory 类别 → 计数映射；未出现的类别取 0。
 */
data class DiffCounts(
    val localTotal: Int,
    val remoteTotal: Int,
    val byCategory: Map<DiffCategory, Int>,
) {
    /** 取某类别计数；映射缺项归 0，避免调用方逐条判空。 */
    fun countOf(category: DiffCategory): Int = byCategory[category] ?: 0

    val added: Int get() = countOf(DiffCategory.Added)
    val updated: Int get() = countOf(DiffCategory.Updated)
    val deleted: Int get() = countOf(DiffCategory.Deleted)

    /** 三类变更合计；只反映条目级变更条数，不含两侧总数差。 */
    val totalChanged: Int get() = added + updated + deleted

    /** 远端减本地：正为远端多，负为本地多，0 为两侧条目数一致。 */
    val localRemoteDelta: Int get() = remoteTotal - localTotal

    /**
     * 是否已是最新：三类变更全 0 且两侧条目数一致。
     * 为什么两个条件都要判：一侧删除另一侧新增可使总数不变，但仍有变更，不能算最新。
     */
    val upToDate: Boolean get() = totalChanged == 0 && localRemoteDelta == 0
}
