package io.legado.app.core.host.anvilweight

/**
 * 投料条目：投料量、热容与温升三要素。
 *
 * 耗能按 质量 × 热容 × 温升 估算；为什么三项都收进条目：缺一项就拆不出
 * 「投料量贡献」与「热容贡献」两条分解支路，排序只能退化成单因素排名。
 */
data class AnvilWeightItem(
    val name: String,
    val massKg: Double,
    val capacityKJ: Double,
    val riseK: Double
)

/**
 * 双权重模式：热容优先 / 投料量优先。
 *
 * 两套权重可切：同一批条目只换系数，不重算归一化，便于对照两种口径的排序差。
 */
enum class AnvilWeightMode {
    CAPACITY_FIRST,
    MASS_FIRST
}

/**
 * 耗能排序输入模型：条目序列、权重模式与取回条数 K。
 *
 * 适用条件：条目按原始送入顺序排列，平局时保留原序；nowMs 由外层注入，
 * 本包不读系统钟。
 */
data class AnvilWeightModel(
    val items: List<AnvilWeightItem>,
    val mode: AnvilWeightMode,
    val k: Int,
    val nowMs: Long
) {

    /** 条目条数：空态与 TopK 截断先读此数，避免各处分写 size 判断。 */
    fun size(): Int = items.size

    /** 是否空序列：空态分支唯一入口，语义比 `size() == 0` 直白。 */
    fun isEmpty(): Boolean = items.isEmpty()

    /** 条目名清单：查重与展示用，回传副本避免内部表被改写。 */
    fun names(): List<String> = items.map { it.name }

    /** 按下标取条目：空列表返回 null；非空时越界回退到最近端点，不抛出越界异常。 */
    fun at(index: Int): AnvilWeightItem? {
        if (items.isEmpty()) return null
        val safe = index.coerceIn(0, items.size - 1)
        return items[safe]
    }

    /** 名称是否已存在：查重支路用，避免同一名目重复入榜。 */
    fun hasName(name: String): Boolean = items.any { it.name == name }
}

/**
 * 耗能排序三态：就绪 / 空态 / 失败。
 *
 * 为什么不设降级态：条目合法即可算归一化与排序；失败态带错误码，不借异常传值，
 * 上层取态后必须覆盖全部支路。
 */
sealed class AnvilWeightState {

    /** 序列合法，排名、TopK 与贡献分解齐备。 */
    data class Ready(val stats: AnvilWeightStats) : AnvilWeightState()

    /** 条目序列为空，没有可排序对象。 */
    data class Empty(val reason: String) : AnvilWeightState()

    /** 非法输入：错误码落在 stats.errorCode，分支可读码定位问题。 */
    data class Failed(val stats: AnvilWeightStats, val reason: String) : AnvilWeightState()
}
