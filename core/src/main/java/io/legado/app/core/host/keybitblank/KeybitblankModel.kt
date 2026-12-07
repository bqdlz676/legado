package io.legado.app.core.host.keybitblank

/**
 * 空锁形制归注模型：空锁体、零簧片、负齿数、尺寸 NaN、极巨、极微六种输入各返回确定对象。
 *
 * 为什么不抛异常：形制注记层面向脏数据兜底，任何缺值/越界都要落成一条带归因的结论，
 * 由壳层按归因码取提示；本层不允许出现 null 结论或运行时异常。
 */

/** 归注归因：READY 齐备；EMPTY_BODY 空锁体；ZERO_SPRING 零簧片；NEGATIVE_TOOTH 负齿数；
 *  DIM_NAN 尺寸 NaN；OVERSIZE 极巨超上限；UNDERSIZE 极微低于下限；INVALID 其余非法。 */
enum class BlankReason {
    READY,
    EMPTY_BODY,
    ZERO_SPRING,
    NEGATIVE_TOOTH,
    DIM_NAN,
    OVERSIZE,
    UNDERSIZE,
    INVALID,
}

/**
 * 归注结论（禁 null 兜底；原值原样带回，NaN 也保留在字段里供壳层辨识）。
 *
 * @property reason 归注归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否形制齐备。
 * @property bodyLength 锁体长（入参原值，毫米）。
 * @property bodyWidth 锁体宽（入参原值，毫米）。
 * @property springCount 簧片数（入参原值）。
 * @property toothCount 匙齿数（入参原值）。
 * @property detectedCase 命中的空态/越界情形注记。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val bodyLength: Double,
    val bodyWidth: Double,
    val springCount: Int,
    val toothCount: Int,
    val detectedCase: String,
)

/** 事件封闭集合：壳层发动作，归注规则收口在 [KeybitblankHost]。 */
sealed interface BlankEvent {

    /** 按锁体尺寸、簧片数、匙齿数归注；六种空态/越界各落确定结论。 */
    data class Inspect(
        val bodyLength: Double,
        val bodyWidth: Double,
        val springCount: Int,
        val toothCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归注结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：与归因一一对应。 */
enum class BlankMark {
    READY,
    EMPTY_BODY,
    ZERO_SPRING,
    NEGATIVE_TOOTH,
    DIM_NAN,
    OVERSIZE,
    UNDERSIZE,
    INVALID,
}

/** 宿主显式四态：Ready 齐备；Empty 零值；Degraded 空态/越界；Failed 非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Empty : BlankStage

    data object Degraded : BlankStage

    data object Failed : BlankStage
}
