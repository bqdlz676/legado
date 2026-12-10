package io.legado.app.core.host.koiweight

/**
 * 群组特质：个体数与轨迹长度是群量排序的两个原始维度。
 * 为什么两个维度分开存：它们量纲不同（只数 vs 距离），必须各自归一化后再加权，不能直接相加。
 */
data class GroupTraits(
    val groupId: String,
    val memberCount: Int,
    val trackLength: Double
)

/** 权重模式：偏个体数、偏轨迹长度、两者均衡；两套权重可在调用处切换。 */
enum class WeightMode(val key: String) {
    COUNT_DOMINANT("count"),
    LENGTH_DOMINANT("length"),
    BALANCED("balanced");

    companion object {
        /** 按 key 反查模式；未知 key 兜底 BALANCED，避免展示层拿到空模式。 */
        fun fromKey(key: String): WeightMode = values().firstOrNull { it.key == key } ?: BALANCED
    }
}

/** 错误码：0 正常；1 空群组；2 数值为负；3 含 NaN/Inf 非有限值。 */
object WeightCode {
    const val OK = 0
    const val EMPTY = 1
    const val INVALID = 2
    const val NON_FINITE = 3
}

/** 排序条目：归一化后的双维分量、综合得分与两套贡献分解一并透出。 */
data class WeightedEntry(
    val groupId: String,
    val score: Double,
    val countNorm: Double,
    val lengthNorm: Double,
    val contributionCount: Double,
    val contributionLength: Double,
    val memberCount: Int,
    val trackLength: Double
)

/** 群量排序结果：TopK 条目、所用模式、群组总数与错误码。 */
data class WeightRank(
    val topK: List<WeightedEntry>,
    val mode: WeightMode,
    val totalGroups: Int,
    val errorCode: Int,
    val message: String
)

/** 排序汇总：总个体数、总轨迹长度、平均分与榜首群组。 */
data class WeightStats(
    val totalMembers: Int,
    val totalLength: Double,
    val averageScore: Double,
    val topGroup: String,
    val mode: WeightMode,
    val errorCode: Int
)

/** 权重分量表：countWeight 配个体数，lengthWeight 配轨迹长度；同模式内两者之和为 1。 */
object WeightPair {
    /** 偏个体数：个体数占七成，轨迹长度占三成。 */
    val COUNT_DOMINANT = Pair(0.7, 0.3)
    /** 偏轨迹长度：轨迹长度占七成，个体数占三成。 */
    val LENGTH_DOMINANT = Pair(0.3, 0.7)
    /** 均衡：两个维度各半，用于默认口径与对照基线。 */
    val BALANCED = Pair(0.5, 0.5)
}

/** 归一化与得分默认常量：区间全同与分母为 0 时的兜底值统一在这里定义。 */
object WeightDefault {
    /** 区间全同时归一化分量记 0，表示该维度不贡献区分度。 */
    const val NORM_FLAT = 0.0
    /** 贡献分解分母为 0 时占比记 0，不允许出现除零 NaN。 */
    const val CONTRIB_ZERO = 0.0
    /** 空榜得分兜底值；与空榜单对象配套，保证字段非空非 NaN。 */
    const val EMPTY_SCORE = 0.0
}

/** 模式说明表：每种权重模式的口径描述，供设置页与对照报告展示。 */
object WeightDesc {
    /** 按模式取中文说明；三种模式与 WeightMode 一一对应。 */
    fun of(mode: WeightMode): String = when (mode) {
        WeightMode.COUNT_DOMINANT -> "偏个体数"
        WeightMode.LENGTH_DOMINANT -> "偏轨迹长度"
        WeightMode.BALANCED -> "双维均衡"
    }
}
