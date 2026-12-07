package io.legado.app.core.host.fjordweight

// 权重方案：面积优先、承载力优先、面积与承载力混合，三套可切。
// 为什么枚举而不是布尔开关：后续若加第三套权重（如交通可达），扩展枚举即可，不改调用方。
enum class FjordWeightScheme(val code: String, val label: String) {
    AREA_ONLY("area", "面积权重"),
    CAPACITY_ONLY("capacity", "承载力权重"),
    BLENDED("blended", "面积承载力混合")
}

// 参评区域：area 为平面轮廓面积（平方度口径，与 form 包对齐），capacity 为人口承载力估计。
// 两个量纲不同，故排序前在批次内归一化为份额，不直接相加原始值。
data class FjordRegion(
    val id: String,
    val area: Double,
    val capacity: Double
)

// 单条排序结果：同时保留两套原始份额与混合贡献分解，
// 便于注记层解释“为什么这个区域排前面”，而不是只给一个黑盒分数。
data class FjordRanked(
    val id: String,
    val areaShare: Double,
    val capacityShare: Double,
    val blendedScore: Double,
    val areaContribution: Double,
    val capacityContribution: Double,
    val rank: Int
)

// 批次排序结果：带方案、总分母与 TopK 切片。
data class FjordWeightResult(
    val scheme: FjordWeightScheme,
    val totalArea: Double,
    val totalCapacity: Double,
    val ranked: List<FjordRanked>,
    val topK: List<FjordRanked>
)

enum class FjordWeightError {
    E_EMPTY,
    E_BAD_AREA,
    E_BAD_CAPACITY,
    E_BAD_K
}

sealed class FjordWeightResultSealed {
    data class Success(val value: FjordWeightResult) : FjordWeightResultSealed()
    data class Failure(val code: FjordWeightError, val reason: String) : FjordWeightResultSealed()
}

// 混合权重配比：面积与承载力各占一半；集中在模型层，调整只改这一处。
data class FjordMixWeights(val areaWeight: Double, val capacityWeight: Double) {
    companion object {
        val HALF_HALF = FjordMixWeights(0.5, 0.5)
    }
}

// 排行行：名次、标识与总分成对，供列表视图逐行渲染，不直接暴露内部分解字段。
data class FjordRankRow(
    val rank: Int,
    val id: String,
    val score: Double
)

// 方案概览：方案标识与其权重说明，供设置页对照展示三套口径。
data class FjordSchemeOverview(
    val code: String,
    val label: String,
    val usesArea: Boolean,
    val usesCapacity: Boolean
)
