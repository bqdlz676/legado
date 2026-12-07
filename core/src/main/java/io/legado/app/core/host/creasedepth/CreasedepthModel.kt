package io.legado.app.core.host.creasedepth

/** 折痕强度与纸张厚度包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 折痕判定输入。
 *
 * @property strength 折痕强度 0–1000；越界落 Failed。
 * @property thickness 纸张厚度档位 1–10；小于 1 落 Failed，大于 10 夹紧到 10 并记 Degraded。
 */
data class DepthInput(
    val strength: Int,
    val thickness: Int,
)

/**
 * 折痕深浅装配结果（全部整数，禁 null）。
 *
 * @property depth 折痕深浅 0–1000，直接取强度。
 * @property shadeDiff 明暗差 0–1000，按厚度档位放大后夹紧。
 * @property pressInk 是否影响字压：强度达到阈值 700 为 true。
 * @property pressure 字压余量；未触阈恒为 0，触阈为强度减阈值。
 */
data class DepthResult(
    val depth: Int,
    val shadeDiff: Int,
    val pressInk: Boolean,
    val pressure: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CreasedepthHost]。 */
sealed interface DepthEvent {
    /** 给定强度与厚度做一次折痕装配；非法入参落 Failed。 */
    data class Define(
        val strength: Int,
        val thickness: Int,
    ) : DepthEvent

    /** 复位：清空装配结果（累计统计不清零）。 */
    data object Reset : DepthEvent
}

/** 本包内收口标记：PLAIN 无折痕；SHALLOW 浅痕；MEDIUM 中痕；DEEP 深痕；PRESS 触字压阈；THICK_CLAMP 厚度被夹紧；INVALID 参数非法。 */
enum class DepthMark {
    PLAIN,
    SHALLOW,
    MEDIUM,
    DEEP,
    PRESS,
    THICK_CLAMP,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规装配；[Degraded] 发生过厚度夹紧；[Empty] 尚未装配；[Failed] 入参非法。
 */
sealed interface DepthStage {

    data object Ready : DepthStage

    data object Degraded : DepthStage

    data object Empty : DepthStage

    data object Failed : DepthStage
}
