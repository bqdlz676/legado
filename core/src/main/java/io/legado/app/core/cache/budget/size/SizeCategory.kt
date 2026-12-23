package io.legado.app.core.cache.budget.size

/**
 * 一类缓存的份额规格（不可变纯数据，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么拆成独立件：份额分配器要同时读「权重」与「下限」两份口径，规格值在件内复制后
 * 参与推演；本件只承载输入契约，不做计算，便于接线层按类组装快照。
 *
 * @param key 类别键：非空非空白；同权重取整补偿时作为字典序确定性兜底键（不依赖哈希序）
 * @param weight 分配权重：正整数；只决定相对比例，权重和不要求等于任何定值，不取负
 * @param floorBytes 单类下限字节：≥0；保底份额，分配结果不低于此值
 */
data class SizeCategory(
    val key: String,
    val weight: Int,
    val floorBytes: Long,
)
