package io.legado.app.core.shelfpin.order

/**
 * 排序权重重排。
 */
object OrderRebalance {

    // 均匀重排 primary：按 step 递增编号，给后续插入留出差额；step<=0 按 10 兜底，避免步长为零导致同级挤压
    fun reindex(keys: List<OrderKey>, step: Int): List<OrderKey> {
        val safeStep = if (step <= 0) 10 else step
        return keys.mapIndexed { index, key ->
            key.copy(primary = index * safeStep)
        }
    }
}
