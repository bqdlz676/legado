package io.legado.app.core.host.peonyblank

/**
 * 牡丹纹压印·空态收口包：瓣数为零、花径非法、层数为零三种空态，各自给出文案键与兜底建议。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 空态收口结果（全部字段非空，禁 null 兜底）。
 *
 * @property emptyKind 空态类别：0 非空态，1 瓣数为零，2 花径非法，3 层数为零。
 * @property copyKey 文案键，供壳层 i18n 查表；非空态为空串。
 * @property suggestion 兜底建议文案；非空态为空串。
 * @property petalCount 入参瓣数原值。
 * @property flowerDiameter 入参花径原值。
 * @property layerCount 入参层数原值。
 */
data class BlankResult(
    val emptyKind: Int,
    val copyKey: String,
    val suggestion: String,
    val petalCount: Int,
    val flowerDiameter: Int,
    val layerCount: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [PeonyblankHost]。 */
sealed interface BlankEvent {

    /** 按瓣数、花径、层数巡检；任一为负落 Failed。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val layerCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空巡检结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 参数齐备；SINGLE 单瓣不成纹；PETAL_ZERO 瓣数为零；DIAMETER_INVALID 花径非法；LAYER_ZERO 层数为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    SINGLE,
    PETAL_ZERO,
    DIAMETER_INVALID,
    LAYER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 参数齐备；Degraded 单瓣不成纹；Empty 三种空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
