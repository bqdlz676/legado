package io.legado.app.core.dictgroup.order

/**
 * 排序输入模型：单条待排序语料，纯 JVM 不可变值。
 *
 * @param originalIndex 原始序列下标；重复剔除 / 空白留痕凭它回源，重排后不许丢
 * @param word 词面；null 或纯空白在排序时剔入留痕、不占位
 * @param sourceId 来源字典标识；同名条目来源次序与去重键之一
 * @param sourceRank 来源优先级码：数字小者排前；显式来源序未覆盖时的兜底键
 */
data class OrderItem(
    val originalIndex: Int,
    val word: String?,
    val sourceId: String,
    val sourceRank: Int,
)

/**
 * 待排序桶输入：组键 + 桶内条目；排序逐桶独立进行，不跨桶合并条目。
 *
 * @param groupKey 所属分组键；回传快照时原样带回，供上层对齐分组归属
 * @param items 桶内待排序条目序列
 */
data class OrderBucketInput(
    val groupKey: String,
    val items: List<OrderItem>,
)
