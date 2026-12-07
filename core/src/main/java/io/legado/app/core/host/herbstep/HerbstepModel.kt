package io.legado.app.core.host.herbstep

// 五阶峻缓：rank 越大越峻；标签只作古籍注记，本包不输出任何用药建议
enum class HerbStepTier(val label: String, val rank: Int) {
    JUN("峻", 4),
    MENG("猛", 3),
    PING("平", 2),
    HUAN("缓", 1),
    HE("和", 0),
}

// 单味药力：intensity 为峻烈指数 0.0..100.0；name 仅作注记名，不参与排序
data class HerbIntensity(val name: String, val intensity: Double)

// 逐条落阶结果：保留原指数与所落阶，便于注记回溯每一味的归类依据
data class TierEntry(
    val name: String,
    val intensity: Double,
    val tier: HerbStepTier,
)

// 阶边界表：lower 闭、upper 开（最高阶上界闭）；等值归属写死在 Host.tierOf
data class TierBand(
    val tier: HerbStepTier,
    val lower: Double,
    val upper: Double,
    val label: String,
)

// 阶剖面：某一阶内的味数与阶内平均指数；空阶不出条目，避免注记里留零剖面
data class TierProfile(
    val tier: HerbStepTier,
    val count: Int,
    val meanIntensity: Double,
)

// 逐条校验报告：留原名、有效标记与错误码，供注记回溯哪一味未过校验
data class HerbValidationReport(
    val name: String,
    val valid: Boolean,
    val error: HerbStepError,
)

// 方剂规格：一份药力清单就是一次注记；校验在 Host 做，规格本身不判错
data class HerbStepSpec(val items: List<HerbIntensity>)

// 错误码：空序列、非有限值、越界三类；落阶本身不会失败，故不设阶内错误
enum class HerbStepError {
    OK,
    EMPTY_SEQUENCE,
    NON_FINITE_VALUE,
    OUT_OF_RANGE,
}

// 状态：itemCount 为味数；meanIntensity 为全方均值；spread 为极差；tier 为均值所落阶
// entries 逐条留档，bands 留边界表，tierCounts 按五阶各留一份计数
data class HerbStepState(
    val itemCount: Int,
    val meanIntensity: Double,
    val minIntensity: Double,
    val maxIntensity: Double,
    val spread: Double,
    val tier: HerbStepTier,
    val meanRank: Double,
    val entries: List<TierEntry>,
    val tierProfiles: List<TierProfile>,
    val bands: List<TierBand>,
    val reports: List<HerbValidationReport>,
    val invalidCount: Int,
    val tierCounts: Map<HerbStepTier, Int>,
    val error: HerbStepError,
)

// 结果载体：state 恒非空，error=OK 时有效
data class HerbStepResult(val state: HerbStepState, val error: HerbStepError)

// 宿主动作：Classify 走切阶，Reset 回空；无参 Reset 用 data object
sealed class HerbStepAction {
    data class Classify(val spec: HerbStepSpec) : HerbStepAction()
    data object Reset : HerbStepAction()
}
