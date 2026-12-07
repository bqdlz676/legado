package io.legado.app.core.host.canalform

/**
 * 梯形渠道断面归因码：READY 断面可算；其余码各对应一项越界，越界只给码、不抛异常。
 *
 * 为什么先判 NaN：NaN 参与任何大小比较恒为 false，若先比负值会把 NaN 漏成合法，
 * 故有限性检查排在每一维负值检查之前，测试用 NaN 用例逐条锁死顺位。
 */
enum class CanalFormReason {
    READY,
    WIDTH_NAN,
    WIDTH_NEG,
    SIDE_NAN,
    SIDE_NEG,
    SLOPE_NAN,
    SLOPE_NON_POSITIVE,
    DEPTH_NAN,
    DEPTH_NEG,
    ROUGH_NAN,
    ROUGH_NON_POSITIVE,
    DEGENERATE,
}

/**
 * 断面与过流结论；全部字段非空，失败态以哨兵 0.0 兜底，禁 null 出壳。
 *
 * @property reason 归因码，壳层按码分流提示。
 * @property resolved 是否成功算出过流能力。
 * @property bottomWidth 渠底宽 b（米，入参原值）。
 * @property sideSlope 边坡 m（水平:竖直，入参原值）。
 * @property slope 纵坡 i（入参原值）。
 * @property depth 水深 h（米，入参原值）。
 * @property roughness 糙率 n（曼宁糙率，入参原值）。
 * @property area 过水断面面积 A（平方米）。
 * @property wetPerimeter 湿周 P（米）。
 * @property hydraulicRadius 水力半径 R=A/P（米）。
 * @property velocity 断面平均流速 v（米每秒）。
 * @property discharge 过流能力 Q=A·v（立方米每秒）。
 * @property messageKey 文案键，供壳层取提示语。
 */
data class CanalFormResolution(
    val reason: CanalFormReason,
    val resolved: Boolean,
    val bottomWidth: Double,
    val sideSlope: Double,
    val slope: Double,
    val depth: Double,
    val roughness: Double,
    val area: Double,
    val wetPerimeter: Double,
    val hydraulicRadius: Double,
    val velocity: Double,
    val discharge: Double,
    val messageKey: String,
)

/**
 * 壳层事件封闭集合：算断面走 Inspect，复位走 Reset。
 * nowMs 仅作入参透传，实现内不取系统时钟，保证同输入同输出可复算。
 */
sealed interface CanalFormEvent {

    /** 按渠底宽、边坡、纵坡、水深、糙率推断面要素与过流能力。 */
    data class Inspect(
        val bottomWidth: Double,
        val sideSlope: Double,
        val slope: Double,
        val depth: Double,
        val roughness: Double,
        val nowMs: Long,
    ) : CanalFormEvent

    /** 复位：结论回空态，累计台账不清零。 */
    data object Reset : CanalFormEvent
}
