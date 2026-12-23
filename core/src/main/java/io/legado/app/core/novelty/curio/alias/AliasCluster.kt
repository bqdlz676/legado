package io.legado.app.core.novelty.curio.alias

/**
 * 别称归并数据模型（不可变纯数据；不持线程、不碰 IO）。
 *
 * 为什么归 core：同物异名聚类是纯规则归并，可在纯 JVM 下单测；本件只承载字段，
 * 聚类规则在 [AliasGrouper]，登记流水在 [AliasRegistry]，三者职责不重叠。
 */

/**
 * 一条别称登记记录。
 *
 * @param alias 归并前的原始别称字形（调用方传入的表面形态，留痕展示用）。
 * @param canonicalKey 规范化主键：同物异名聚类的对齐键，同族成员同键；与表面字形解耦。
 * @param sourceOrder 入列次序（0 起始）；主名平局打破与确定性排序用，不随录入时间漂移。
 * @param notedAt 登记时刻毫秒戳；由调用方以 `nowMs` 入参，本件与本包不读系统钟。
 */
data class AliasEntry(
    val alias: String,
    val canonicalKey: String,
    val sourceOrder: Int,
    val notedAt: Long,
)

/**
 * 一个同物异名簇：主名 + 全部成员。
 *
 * @param primary 簇主名（由确定性规则选出，见 [AliasGrouper]）；对外展示与挂接分类用。
 * @param members 簇成员；首位即主名对应条目，其余按确定性次序排列。
 */
data class Cluster(
    val primary: String,
    val members: List<AliasEntry>,
) {

    /** 簇内全部别称（含主名）；只读派生视图，不另存副本。 */
    val aliases: List<String> get() = members.map { it.alias }

    /** 簇主键；成员非空，首条主键即簇主键。 */
    val canonicalKey: String get() = members.first().canonicalKey

    /** 簇成员条数；空簇不允许构造，见 [AliasGrouper] 与 [AliasRegistry]。 */
    val size: Int get() = members.size
}
