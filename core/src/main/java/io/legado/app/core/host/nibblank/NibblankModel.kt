package io.legado.app.core.host.nibblank

/**
 * 笔毫兜底注记模型：六种边界输入各返回一个确定对象，禁 null、禁抛异常，纯 JVM 纯双精度。
 *
 * 为什么单列兜底包：形制与排序包对非法入参落 Failed，但壳层在冷启动、脏数据、断网回填时
 * 仍需要一个可展示的确定对象；本包把空杆、零径、负毫、全 NaN、极巨、极微六种口子逐一收口，
 * 每一种都有固定归因码与固定回填值，界面不会拿到 null 或崩溃栈。
 */

/** 兜底归因：NORMAL 正常；EMPTY_SHAFT 空笔杆；ZERO_DIAMETER 零杆径；NEGATIVE_TIP 负笔头长；ALL_NAN 参数全 NaN；OVERSIZE 极巨；UNDERSIZE 极微。 */
enum class BlankKind {
    NORMAL,
    EMPTY_SHAFT,
    ZERO_DIAMETER,
    NEGATIVE_TIP,
    ALL_NAN,
    OVERSIZE,
    UNDERSIZE,
}

/**
 * 兜底结论（全部确定值，禁 null 兜底）。
 *
 * @property kind 兜底归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 是否为正常可注记状态。
 * @property recovered 是否可经钳制回填挽救（极巨/极微为 true，其余为 false）。
 * @property shaftLength 入参杆长回显。
 * @property shaftDiameter 入参杆径回显。
 * @property tipLength 入参笔头长回显。
 * @property fallbackGrip 回填握位长度（非正常态记 0）。
 * @property fallbackTaper 回填锥度（非正常态记 0）。
 * @property fallbackCapacity 回填含墨容量（非正常态记 0）。
 * @property reasonCode 归因码：常规为 0。
 */
data class BlankResolution(
    val kind: BlankKind,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val recovered: Boolean,
    val shaftLength: Double,
    val shaftDiameter: Double,
    val tipLength: Double,
    val fallbackGrip: Double,
    val fallbackTaper: Double,
    val fallbackCapacity: Double,
    val reasonCode: Int,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [NibblankHost]。 */
sealed interface BlankEvent {

    /** 按三项入参收口；任何边界输入都返回确定对象，不抛异常。 */
    data class Inspect(
        val shaftLength: Double,
        val shaftDiameter: Double,
        val tipLength: Double,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记与 [BlankKind] 一一对应，便于壳层按标记取处置文案。 */
enum class BlankMark {
    NORMAL,
    EMPTY_SHAFT,
    ZERO_DIAMETER,
    NEGATIVE_TIP,
    ALL_NAN,
    OVERSIZE,
    UNDERSIZE,
}

/** 宿主显式四态：Ready 正常；Degraded 极巨/极微；Empty 空杆/零径；Failed 负毫/NaN。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
