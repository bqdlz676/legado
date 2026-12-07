package io.legado.app.core.host.soundboardweight

/**
 * 琴器排序条目：共鸣容积与漆灰工时两要素。
 * 为什么两项都收进条目：缺容积拆不出「共鸣段贡献」，缺工时拆不出「工时段贡献」，
 * 排序只能退化成单因素排名，对照两套权重方案就失去意义。
 */
data class SoundboardWeightItem(
    val name: String,
    val resonanceVolumeCm3: Double,
    val lacquerHours: Double
)

/**
 * 双权重模式：均衡 / 共鸣优先。
 * 两套权重可切：同一批条目只换系数，不重算归一化，便于对照两种口径的排序差。
 */
enum class SoundboardWeightMode {
    BALANCED,
    RESONANCE_FIRST
}

/**
 * 排序输入模型：条目序列、权重模式与取回条数 K。
 * 适用条件：条目按原始送入顺序排列，平局时保留原序；nowMs 由外层注入，本包不读系统钟。
 */
data class SoundboardWeightModel(
    val items: List<SoundboardWeightItem>,
    val mode: SoundboardWeightMode,
    val k: Int,
    val nowMs: Long
) {

    /** 条目条数：空态与 TopK 截断先读此数，避免各处分写 size 判断。 */
    fun size(): Int = items.size

    /** 是否空序列：空态分支唯一入口，语义比 `size() == 0` 直白。 */
    fun isEmpty(): Boolean = items.isEmpty()

    /** 条目名清单：查重与展示用，回传副本避免内部表被改写。 */
    fun names(): List<String> = items.map { it.name }

    /** 按下标取条目：越界回退到最近端点，Host 内部抽查用，不抛出越界异常。 */
    fun at(index: Int): SoundboardWeightItem {
        val safe = index.coerceIn(0, items.size - 1)
        return items[safe]
    }

    /** 名称是否已存在：查重支路用，避免同一名目重复入榜。 */
    fun hasName(name: String): Boolean = items.any { it.name == name }
}

/**
 * 排序四态：Ready 排名与分解齐备；Degraded K 截不满但结果可用；Empty 无条目；Failed 非法输入。
 * 为什么保留 Degraded：K 大于条目数不是数据错误，只是 TopK 凑不齐，降级态把这一情形单独标出。
 */
sealed class SoundboardWeightState {

    /** 序列合法且 K 不超条目数，排名、TopK 与贡献分解齐备。 */
    data class Ready(val stats: SoundboardWeightStats) : SoundboardWeightState()

    /** K 大于条目数，结果保留全部条目，附注截不满理由。 */
    data class Degraded(val stats: SoundboardWeightStats, val reason: String) : SoundboardWeightState()

    /** 条目序列为空，没有可排序对象。 */
    data class Empty(val reason: String) : SoundboardWeightState()

    /** 非法输入：错误码落在 stats.errorCode，分支可读码定位问题。 */
    data class Failed(val stats: SoundboardWeightStats, val reason: String) : SoundboardWeightState()
}
