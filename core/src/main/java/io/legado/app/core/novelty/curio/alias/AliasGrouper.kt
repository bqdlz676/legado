package io.legado.app.core.novelty.curio.alias

import io.legado.app.core.text.order.LabelOrder

/**
 * 别称聚类与主名选取（纯规则内核，零平台依赖）。
 *
 * 职责边界：本件只按规范化主键分组、按确定性规则选主名与排序；不做名称清洗
 * （归名称包）、不维护登记流水（归 [AliasRegistry]）。纯函数、确定性：同一组输入
 * 两次产出的簇划分、主名、成员次序逐字段一致。
 */
object AliasGrouper {

    /**
     * 把一批条目按主键聚成簇，簇内选主名，簇间按确定性次序排列。
     *
     * 分组口径：`canonicalKey` 相等即同族；键不同不做模糊相似归并，避免把近义器物
     * 误并为一物。空输入返空表，不造空簇。
     */
    fun group(entries: List<AliasEntry>): List<Cluster> {
        val byKey = entries.groupBy { it.canonicalKey }
        return byKey.values
            .map { members -> buildCluster(members) }
            .sortedWith(ClusterOrder)
    }

    /**
     * 单簇主名选取：成员按 [PrimaryOrder] 排序，首位即主名。
     *
     * 选取规则（顺序即优先级，前一条持平才看下一条）：
     * 1. 别称短者优先——主名取最凝练称谓；
     * 2. 同长取字典序小者——消除录入先后影响；
     * 3. 再持平取先录入者（`sourceOrder` 小者）——保证平局可复现。
     */
    fun pickPrimary(members: List<AliasEntry>): AliasEntry =
        members.sortedWith(PrimaryOrder).first()

    /**
     * 向既有簇追加一条新成员，重算主名与成员次序，返新簇（旧簇不可变，不改原对象）。
     */
    fun mergeInto(existing: Cluster, entry: AliasEntry): Cluster =
        buildCluster(existing.members + entry)

    /** 组簇内部：排序选主名，成员首位为主名条目。 */
    private fun buildCluster(members: List<AliasEntry>): Cluster {
        val ordered = members.sortedWith(PrimaryOrder)
        return Cluster(primary = ordered.first().alias, members = ordered)
    }

    /**
     * 主名 / 成员次序比较器：长度升序 → 别称字典序 → 录入次序升序。
     *
     * 为什么全字段入比较器：只比长度会让同长短名乱序；确定性要求任何平局都有
     * 第三把尺子收口，不依赖哈希迭代顺序。
     */
    private val PrimaryOrder = compareBy<AliasEntry>({ it.alias.length })
        .thenComparator { a, b -> LabelOrder.compare(a.alias, b.alias) }
        .thenBy { it.sourceOrder }

    /** 簇间次序比较器：主名长度 → 主名字典序 → 首成员录入次序，与主名规则同向。 */
    private val ClusterOrder = compareBy<Cluster>({ it.primary.length })
        .thenComparator { a, b -> LabelOrder.compare(a.primary, b.primary) }
        .thenBy { it.members.first().sourceOrder }
}
