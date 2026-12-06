package io.legado.app.core.cache.budget.size

/**
 * 一类缓存的分配结果行（不可变纯数据）。
 *
 * 为什么单独留痕 [remainderGranted]：取整补偿（最大余数法）把除不尽的剩余字节逐字节
 * 补给小数部分最大的类别；留痕后接线层可回源复核「这一类多拿的 1 字节来自余数补偿」，
 * 而不是权重被改大。
 *
 * @param key 类别键，与 [SizeCategory.key] 一一对应
 * @param allocatedBytes 最终分配字节：下限 + 权重份额（含余数补偿），≥ [floorBytes]
 * @param weight 分配权重，回显输入便于复核
 * @param floorBytes 单类下限字节，回显输入便于复核
 * @param remainderGranted 是否拿到取整补偿的那 1 字节；false = 份额恰好取整无余数
 */
data class SizeRow(
    val key: String,
    val allocatedBytes: Long,
    val weight: Int,
    val floorBytes: Long,
    val remainderGranted: Boolean,
)
