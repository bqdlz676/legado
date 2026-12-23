package io.legado.app.core.host.pomefruit

/**
 * 石榴纹籽格排布模型：果径与籽数推籽格行列、每格径与过密判定，纯 JVM 纯整数。
 *
 * 为什么行列同取整数开方：籽格按方阵铺排，行列数都取籽数的整数平方根（向下取整），
 * 余数落 [FruitResolution.leftover]，不凑整补格。
 */

/** 籽格归因：READY 排布舒展；DENSE 格径过密；EMPTY_ZERO 果径或籽数为零；INVALID 入参非法。 */
enum class FruitReason {
    READY,
    DENSE,
    EMPTY_ZERO,
    INVALID,
}

/**
 * 籽格排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 籽格归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常铺石榴纹。
 * @property fruitDiameter 果径（入参原值）。
 * @property seedCount 籽数（入参原值）。
 * @property rows 籽格行数（开方取整）。
 * @property cols 籽格列数（开方取整）。
 * @property leftover 未入格的余数籽数。
 * @property cellDiameter 每格径 = 果径 / 行列边长（整数商）。
 * @property dense 是否过密（每格径 < 2）。
 */
data class FruitResolution(
    val reason: FruitReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fruitDiameter: Int,
    val seedCount: Int,
    val rows: Int,
    val cols: Int,
    val leftover: Int,
    val cellDiameter: Int,
    val dense: Boolean,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [PomefruitHost]。 */
sealed interface FruitEvent {

    /** 按果径、籽数收口；负值落 Failed，任一为零落 Empty，过密落 Degraded。 */
    data class Inspect(
        val fruitDiameter: Int,
        val seedCount: Int,
        val nowMs: Long,
    ) : FruitEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FruitEvent
}

/** 收口标记：READY 舒展；DENSE 过密；EMPTY_ZERO 零值；INVALID 入参非法。 */
enum class FruitMark {
    READY,
    DENSE,
    EMPTY_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 舒展；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface FruitStage {

    data object Ready : FruitStage

    data object Degraded : FruitStage

    data object Empty : FruitStage

    data object Failed : FruitStage
}
