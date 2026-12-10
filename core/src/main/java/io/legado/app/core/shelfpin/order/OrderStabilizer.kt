package io.legado.app.core.shelfpin.order

/**
 * 稳定排序：相等键保持输入序。
 */
object OrderStabilizer {

    // 自行带上标排序，不依赖系统排序的稳定性假设；OrderComparator 判定相等时再按原始下标定序
    fun stableSort(keys: List<OrderKey>): List<OrderKey> {
        return keys
            .mapIndexed { index, key -> index to key }
            .sortedWith(Comparator { x, y ->
                val byKey = OrderComparator.compare(x.second, y.second)
                if (byKey != 0) return@Comparator byKey
                x.first.compareTo(y.first)
            })
            .map { it.second }
    }
}
