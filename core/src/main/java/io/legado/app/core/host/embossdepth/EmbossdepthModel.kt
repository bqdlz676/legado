package io.legado.app.core.host.embossdepth

/** 封面压花深度与光照方向包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 压花装配输入。
 *
 * @property depth 压花深度 0–10；小于 0 落 Failed，大于 10 夹紧到 10 并记 Degraded。
 * @property direction 光照方向 0–7 八方位；越界落 Failed。
 * @property nowMs 事件时间戳（外部传入的毫秒数，本包不读系统时钟）。
 */
data class DepthInput(
    val depth: Int,
    val direction: Int,
    val nowMs: Long,
)

/**
 * 压花光影结果（全部整数，禁 null）。
 *
 * @property highlightTop 顶部高光宽 0–100。
 * @property shadowBottom 底部暗边宽 0–100。
 * @property paperHurt 是否过深伤纸。
 * @property hurtMargin 伤纸余量；未触阈恒为 0。
 * @property sector 方位分组：0 顶光 / 1 侧光 / 2 底光。
 */
data class DepthResult(
    val highlightTop: Int,
    val shadowBottom: Int,
    val paperHurt: Boolean,
    val hurtMargin: Int,
    val sector: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [EmbossdepthHost]。 */
sealed interface DepthEvent {

    /** 给定深度、方向与时间戳做一次压花装配；非法入参落 Failed。 */
    data class Define(
        val depth: Int,
        val direction: Int,
        val nowMs: Long,
    ) : DepthEvent

    /** 复位：清空装配结果（累计统计不清零）。 */
    data object Reset : DepthEvent
}

/** 本包内收口标记：PLAIN 无压花；SHALLOW 浅压；MEDIUM 中压；DEEP 深压；HURT 伤纸阈；DEPTH_CLAMP 深度被夹紧；INVALID 参数非法。 */
enum class DepthMark {
    PLAIN,
    SHALLOW,
    MEDIUM,
    DEEP,
    HURT,
    DEPTH_CLAMP,
    INVALID,
}

/** 方位分组编码：TOP 顶光；SIDE 侧光；BOTTOM 底光。 */
enum class DepthSector(val code: Int) {
    TOP(0),
    SIDE(1),
    BOTTOM(2),
}

/**
 * 宿主显式四态：[Ready] 常规装配；[Degraded] 发生过深度夹紧；[Empty] 尚未装配；[Failed] 入参非法。
 */
sealed interface DepthStage {

    data object Ready : DepthStage

    data object Degraded : DepthStage

    data object Empty : DepthStage

    data object Failed : DepthStage
}
