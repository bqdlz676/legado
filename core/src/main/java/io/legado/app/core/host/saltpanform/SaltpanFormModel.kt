package io.legado.app.core.host.saltpanform

/**
 * 盐田形制模块的数据模型。
 * 为什么单独建模：形制输入（面积/水深/蒸发量）与计算结果（存量/出盐/周期）
 * 分离后，Host 只负责校验与套公式，Stats 只负责汇总，三者互不串职责。
 * 适用条件：近海晒盐的近饱和卤水；淡化卤水、老卤与岩盐不在本模型口径内。
 */

// 卤水密度 t/m³：近饱和晒盐卤水约 1.16–1.20，取中值 1.18；
// 为什么取中值：密度随浓缩程度上浮，单池建模用均值可避免逐池化验密度的成本。
const val BRINE_DENSITY_T_PER_M3 = 1.18

// 卤水含盐质量分数：析出阶段卤水含盐约 22%–26%，取 24%；
// 用途：把每日蒸发水量折算成析出盐量，含盐率偏低时出盐量会被高估，需按池修正。
const val BRINE_SALT_RATIO = 0.24

// 起盐残留水深 m：结晶面降到 2 cm 以下无法维持完整盐层，周期以此深度为终点；
// 为什么不是零：见底之前池底盐晶已可起，残留深度是留给护池换水的缓冲。
const val HARVEST_RESIDUAL_DEPTH_M = 0.02

// 面积合法区间 ㎡：小于 0.01 ㎡ 视为试验浅盘，不按盐田登记；
// 大于 100 万 ㎡ 超出单池丈量口径，连片滩涂应分池登记后再入模。
const val AREA_MIN_M2 = 0.01
const val AREA_MAX_M2 = 1_000_000.0

// 水深合法区间 m：晒盐卤深通常 0.1–1.5 m，上限取 2.0 m；
// 负值无物理意义，零水深由兜底模块另作空池处理，本模块只判非法。
const val DEPTH_MIN_M = 0.0
const val DEPTH_MAX_M = 2.0

// 日蒸发量合法区间 mm/日：低于 0 不可能发生；高于 50 mm/日 超过暴晒极端纪录；
// 适用条件：晴热季露天蒸发，盖膜保卤场景需扣除膜面蒸发后再入模。
const val EVAP_MIN_MM = 0.0
const val EVAP_MAX_MM = 50.0

// 毫米折米基准：日蒸发量 mm/日 折算 m/日 统一除以该基准，避免三处各写 1000 漂移。
const val MM_PER_M = 1000.0

// 错误码口径：0 成功；1 面积越界；2 水深越界；3 蒸发量越界；
// 4 出现 NaN/Inf；5 零面积防除零。错误码只做判读，不抛异常。
const val ERR_OK = 0
const val ERR_AREA = 1
const val ERR_DEPTH = 2
const val ERR_EVAP = 3
const val ERR_NUMERIC = 4
const val ERR_ZERO_AREA = 5

/** 盐田形制输入：面积 ㎡、卤水深 m、日蒸发量 mm/日。 */
data class SaltpanFormInput(
    val area: Double,
    val depth: Double,
    val evapMmPerDay: Double
)

/**
 * 盐田形制结果：出盐/存量/周期全部给确定数值；
 * 非法时错误码非 0 且计算字段置零，调用方按错误码分流，不依赖异常栈。
 */
data class SaltpanFormResult(
    val area: Double,
    val depth: Double,
    val evapMmPerDay: Double,
    val yieldPerAreaKgPerDay: Double,
    val brineVolumeM3: Double,
    val brineMassT: Double,
    val cycleDays: Double,
    val errorCode: Int,
    val message: String
)

/**
 * 汇总条目：Stats 层按合法田块聚合时保留口径；
 * 为什么保留明细计数：非法池混入平均周期会拉低可信均值，复盘时要能单独点出拖累池。
 */
data class SaltpanFormSummary(
    val fieldCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val totalAreaM2: Double,
    val totalBrineVolumeM3: Double,
    val totalDailyYieldKg: Double,
    val avgDepthM: Double,
    val maxCycleDays: Double,
    val minCycleDays: Double,
    val overallYieldPerAreaKg: Double
)

// 单位出盐量分档阈值 kg/㎡·日：低于 0.5 为低产，0.5–1.5 为中产，以上为高产；
// 阈值按晴热季露天晒盐经验值划定，盖膜与多雨季节应另标定。
const val YIELD_BAND_LOW = 0.5
const val YIELD_BAND_MID = 1.5

/** 出盐档位：供 Stats 分档计数，标签只做注记。 */
enum class YieldBand(val label: String) {
    LOW("低产"),
    MID("中产"),
    HIGH("高产")
}

/** 存量估算视图：体积、卤水质量、折存盐量三个口径并列，避免把卤水质量当盐量。 */
data class ReserveView(
    val volumeM3: Double,
    val brineMassT: Double,
    val saltReserveT: Double
)

/** 出盐档位计数行：档位、条数、占比（0–1）。 */
data class BandRow(
    val band: YieldBand,
    val count: Int,
    val ratio: Double
)

/** 水深分档：浅池便于快结晶，深池蓄卤稳，但周期偏长。 */
enum class DepthBand(val label: String, val low: Double, val high: Double) {
    SHALLOW("浅池", 0.0, 0.15),
    MID("中池", 0.15, 0.35),
    DEEP("深池", 0.35, DEPTH_MAX_M)
}
