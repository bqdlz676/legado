package io.legado.app.core.host.potterybowlform

import kotlin.math.isNaN

/**
 * 陶碗身形制注记（potterybowlform）。
 * 把口径、底径、高三个外廓尺寸换算成母口周长、碗腔容积与需泥量。
 * 适用条件：仅用于手工陶碗成形前的用料估算；窑烧收缩、釉层增重、烧成后变形不在本件结算。
 * 口径与底径指碗口、碗足的直径，单位毫米；高指口沿至圈足底的垂直高度，单位毫米。
 */

/** 形制输入规格：三个外廓尺寸均以毫米计；NaN、负值、越界由宿主层判错，模型自身不抛异常。 */
data class PotterybowlformSpec(
    val rimDiameterMm: Double,
    val footDiameterMm: Double,
    val heightMm: Double
) {
    /**
     * 空规格判定：三尺寸全为零或全为 NaN 视为尚未录入。
     * 为什么单独判空：零尺寸在物理上不成立，但录入界面常以 0 占位，需要与"故意输错"区分开。
     */
    fun isBlank(): Boolean {
        val allZero = rimDiameterMm == 0.0 && footDiameterMm == 0.0 && heightMm == 0.0
        val allNan = rimDiameterMm.isNaN() && footDiameterMm.isNaN() && heightMm.isNaN()
        return allZero || allNan
    }

    /** 任一尺寸为 NaN 即非法：NaN 参与四则运算会污染周长与容积，必须在换算前拦截。 */
    fun hasNan(): Boolean =
        rimDiameterMm.isNaN() || footDiameterMm.isNaN() || heightMm.isNaN()

    /** 三尺寸均为正：非正尺寸没有物理器形，先于区间检查拦截。 */
    fun allPositive(): Boolean =
        rimDiameterMm > 0.0 && footDiameterMm > 0.0 && heightMm > 0.0

    /** 口径是否落在允许区间；NaN 比较结果为 false，交给 NaN 分支统一报错。 */
    fun rimInRange(): Boolean =
        rimDiameterMm >= PotterybowlformBounds.RIM_MIN_MM &&
            rimDiameterMm <= PotterybowlformBounds.RIM_MAX_MM

    /** 底径是否落在允许区间。 */
    fun footInRange(): Boolean =
        footDiameterMm >= PotterybowlformBounds.FOOT_MIN_MM &&
            footDiameterMm <= PotterybowlformBounds.FOOT_MAX_MM

    /** 高度是否落在允许区间。 */
    fun heightInRange(): Boolean =
        heightMm >= PotterybowlformBounds.HEIGHT_MIN_MM &&
            heightMm <= PotterybowlformBounds.HEIGHT_MAX_MM

    /** 口径与底径之差：收分量，负值说明口径小于底径，供校验前快速预判。 */
    fun diameterSpreadMm(): Double = rimDiameterMm - footDiameterMm

    /** 高口径比：碗型高矮的直观指标；口径非正时返回零，避免除零。 */
    fun heightToRimRatio(): Double =
        if (rimDiameterMm > 0.0) heightMm / rimDiameterMm else 0.0

    /**
     * 器型小名：按口径粗分盏、碗、盆三档，只作界面归类，不参与用料计算。
     * 分界取日常茶器常见口径：小于 60 毫米为盏，60–120 为碗，更大为盆；NaN 归未知。
     */
    fun sizeLabel(): String = when {
        rimDiameterMm.isNaN() -> "未知"
        rimDiameterMm < 60.0 -> "盏"
        rimDiameterMm < 120.0 -> "碗"
        else -> "盆"
    }
}

/** 错误码：越界与非法入参统一枚举表达，宿主层按码分流，不向上抛异常。label 供统计与日志直接回显。 */
enum class PotterybowlformErrorCode(val label: String) {
    /** 三尺寸全空或全 NaN，未录入 */
    EMPTY_INPUT("空规格"),

    /** 口径非正 */
    RIM_NON_POSITIVE("口径非正"),

    /** 底径非正 */
    FOOT_NON_POSITIVE("底径非正"),

    /** 高度非正 */
    HEIGHT_NON_POSITIVE("高度非正"),

    /** 口径未严格大于底径，碗身无法收分 */
    RIM_NOT_LARGER_THAN_FOOT("收分不足"),

    /** 口径超出允许区间 */
    RIM_OUT_OF_RANGE("口径越界"),

    /** 底径超出允许区间 */
    FOOT_OUT_OF_RANGE("底径越界"),

    /** 高度超出允许区间 */
    HEIGHT_OUT_OF_RANGE("高度越界"),

    /** 存在 NaN 尺寸 */
    NAN_INPUT("含NaN")
}

/**
 * 形制换算结果。
 * 周长毫米；容积毫升；需泥量克；半径为宿主复算时保留的中间量，供统计件溯源。
 */
data class PotterybowlformMetrics(
    val rimCircumferenceMm: Double,
    val cavityVolumeMl: Double,
    val clayNeededGram: Double,
    val rimRadiusMm: Double,
    val footRadiusMm: Double,
    val heightMm: Double
) {
    /**
     * 每毫升碗腔占用的泥料克数。
     * 为什么单独出这个比值：备料时按容积估泥，比单看总克数更容易在不同碗型之间横向比较；
     * 容积为零（理论上不会进入 Ready 态）时返回零，杜绝除零。
     */
    val clayPerMl: Double
        get() = if (cavityVolumeMl > 0.0) clayNeededGram / cavityVolumeMl else 0.0

    /** 口径与底径的收分比：大于 1 表示碗身外敞，越接近 1 越接近直壁。 */
    val flareRatio: Double
        get() = if (footRadiusMm > 0.0) rimRadiusMm / footRadiusMm else 0.0

    /** 单位高度容积：碗腔肥瘦的对比指标；高度非正时返回零，避免除零。 */
    val volumePerHeightMm: Double
        get() = if (heightMm > 0.0) cavityVolumeMl / heightMm else 0.0
}

/** 宿主状态：Ready 出换算结果，Invalid 带错误码与说明，Empty 表示尚未录入规格。 */
sealed class PotterybowlformState {
    /** 换算成功：规格与结果一并保留，便于界面回显与统计件累加。 */
    data class Ready(
        val spec: PotterybowlformSpec,
        val metrics: PotterybowlformMetrics
    ) : PotterybowlformState()

    /** 换算失败：错误码定位问题尺寸，message 为给操作员看的中文短说明。 */
    data class Invalid(
        val code: PotterybowlformErrorCode,
        val message: String
    ) : PotterybowlformState()

    /** 初始空态：尚未收到任何规格。 */
    data object Empty : PotterybowlformState()
}

/** 宿主事件：Measure 触发一次换算，Reset 回到空态。 */
sealed class PotterybowlformEvent {
    /** 携带待换算规格。 */
    data class Measure(val spec: PotterybowlformSpec) : PotterybowlformEvent()

    /** 清空当前状态与累计统计。 */
    data object Reset : PotterybowlformEvent()
}

/**
 * 形制常量集中处。
 * 为什么写成伴生常量而不是散落字面量：边界值在校验、注释、测试三处必须逐字一致，集中定义防止漂移。
 */
object PotterybowlformBounds {
    /** 口径允许区间（毫米）：小于日常茶碗下限按录入错误处理，大于陶轮可成形上限按超规格处理。 */
    const val RIM_MIN_MM: Double = 30.0
    const val RIM_MAX_MM: Double = 400.0

    /** 底径允许区间（毫米）：圈足不能细到无法承托碗身，也不能接近口径失去收分。 */
    const val FOOT_MIN_MM: Double = 10.0
    const val FOOT_MAX_MM: Double = 300.0

    /** 高度允许区间（毫米）：扁碟与高瓶两端都不在本件口径内。 */
    const val HEIGHT_MIN_MM: Double = 10.0
    const val HEIGHT_MAX_MM: Double = 250.0

    /** 湿陶泥密度（克每毫升）：取手工练泥后的常见区间中值，仅作用料估算，不代烧成实测。 */
    const val CLAY_DENSITY_G_PER_ML: Double = 1.8

    /** 修坯与壁厚冗余系数：外壁刮削、口沿修整会损耗一部分泥料，备泥时按系数放大。 */
    const val CLAY_WASTE_FACTOR: Double = 1.18

    /** 立方毫米换算毫升的系数：1 毫升 = 1000 立方毫米。 */
    const val MM3_PER_ML: Double = 1000.0

    /** 口径区间说明，供校验报错与界面参考直接取用。 */
    fun rimRangeText(): String = "[$RIM_MIN_MM, $RIM_MAX_MM] 毫米"

    /** 底径区间说明。 */
    fun footRangeText(): String = "[$FOOT_MIN_MM, $FOOT_MAX_MM] 毫米"

    /** 高度区间说明。 */
    fun heightRangeText(): String = "[$HEIGHT_MIN_MM, $HEIGHT_MAX_MM] 毫米"
}
