package io.legado.app.core.host.thumb.cache

import kotlin.math.floor

/**
 * 磁盘预算分配档位：均分到每本书，或按热度加权倾斜。
 */
enum class BudgetMode {
    /** 按书数均分：新书冷书也有保底份额，不被热门挤光。 */
    EVEN,

    /** 按热度加权：常读书多分，冷书少分；权重缺失 / 非正按 1.0 兜底。 */
    WEIGHTED,
}

/**
 * 缩略图磁盘预算：把总字节数切到每本书头上，带单书下限保护。
 *
 * 为什么要下限：纯加权会让冷门书分到 0 字节，下次翻到又得重解码；下限保证每本在册书
 * 都有一小块缓存。为什么纯算数字节：真实磁盘写入在 android 层，本件只给分配方案。
 *
 * @property totalBytes 可分配总预算（字节），必须为正。
 * @property minPerBook 单书下限（字节）；分配结果任何一本都不低于它。
 * @property mode 均分 / 加权档位。
 */
class ThumbBudget(
    private val totalBytes: Long,
    private val minPerBook: Long,
    private val mode: BudgetMode = BudgetMode.EVEN,
) {
    init {
        require(totalBytes > 0) { "totalBytes must be positive, got $totalBytes" }
        require(minPerBook >= 0) { "minPerBook must be non-negative, got $minPerBook" }
    }

    /**
     * 按 [bookCount] 本书分配预算；[heats] 为各书热度（仅加权档取用），长度不足按 1.0 补。
     *
     * @return 与书序对齐的字节数表；每本 ≥ [minPerBook]。总预算小于下限总额时，
     *         下限优先，分配合计可能超过 [totalBytes]（上层再决定是否缩下限）。
     */
    fun allocate(bookCount: Int, heats: List<Double>? = null): List<Long> {
        if (bookCount <= 0) return emptyList()

        val weights = weights(heats, bookCount)
        val rawShare: List<Double> = when (mode) {
            BudgetMode.EVEN -> List(bookCount) { totalBytes.toDouble() / bookCount }
            BudgetMode.WEIGHTED -> {
                val sum = weights.sum()
                weights.map { totalBytes * it / sum }
            }
        }

        val floors = rawShare.map { maxOf(minPerBook, floor(it).toLong()) }.toMutableList()
        val leftover = totalBytes - floors.sum()
        if (leftover > 0) {
            distribute(floors, leftover, rawShare)
        }
        return floors
    }

    private fun weights(heats: List<Double>?, count: Int): List<Double> {
        val list = heats ?: emptyList()
        return List(count) { i ->
            val h = list.getOrElse(i) { 1.0 }
            // 非有限（含 +Inf）与非正热度一并回 1.0：否则 Inf 权重进 sum，分子分母同脏出 Inf/Inf=NaN。
            if (h.isFinite() && h > 0) h else 1.0
        }
    }

    /** 余数逐本 +1：加权档按小数部分从大到小，均分档按书序轮给。 */
    private fun distribute(floors: MutableList<Long>, leftover: Long, raw: List<Double>) {
        val order = if (mode == BudgetMode.WEIGHTED) {
            raw.indices.sortedByDescending { raw[it] - floor(raw[it]) }
        } else {
            raw.indices.sorted()
        }
        var rest = leftover
        var i = 0
        while (rest > 0) {
            floors[order[i % order.size]] += 1
            rest -= 1
            i += 1
        }
    }
}
