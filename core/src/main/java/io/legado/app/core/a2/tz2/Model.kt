package io.legado.app.core.a2.tz2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 偏移合法、换算正常，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：跨夏令时边界只拿到两端偏移，区间内部转换点按端点口径推定。
 * - [CLAMPED] 越界钳制态：偏移秒数超出 ±18:00 合法带，夹回合法端点。
 * - [INVALID] 非法输入态：偏移文本不可解析、时区标识未知、区间端点反转；回执留痕不参与强结论。
 */
enum class TzMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 固定偏移回执。
 *
 * @param totalSeconds 相对 UTC 的偏移秒数；东正西负
 * @param label 归一化后的偏移标签（`Z` / `±HH:mm`）；非法时回写原始文本
 * @param mark 三态标记
 */
data class FixedOffset2(
    val totalSeconds: Int,
    val label: String,
    val mark: TzMark2,
)

/**
 * 某一时区在某一时刻的偏移回执。
 *
 * @param zoneId 原始时区标识；未知标识原样回写
 * @param offsetSeconds 该时刻相对 UTC 的偏移秒数
 * @param dst 该时刻是否处于夏令时规则区间内
 * @param mark 三态标记；未知时区标 [TzMark2.INVALID]
 */
data class ZoneStamp2(
    val zoneId: String,
    val offsetSeconds: Int,
    val dst: Boolean,
    val mark: TzMark2,
)

/**
 * 本地钟点与 UTC 的成对换算回执。
 *
 * @param wallEpochSecond 本地墙钟口径的纪元秒（本地钟点减 UTC 前的口径）
 * @param utcEpochSecond UTC 口径的纪元秒
 * @param offsetSeconds 换算所用偏移秒数；非法偏移时回 0 并标 [TzMark2.INVALID]
 * @param mark 三态标记
 */
data class ClockPair2(
    val wallEpochSecond: Long,
    val utcEpochSecond: Long,
    val offsetSeconds: Int,
    val mark: TzMark2,
)

/**
 * 时区区间回执：两端偏移与夏令时跨越判定。
 *
 * @param zoneId 原始时区标识
 * @param startEpoch 区间起点纪元秒（UTC 口径）
 * @param endEpoch 区间终点纪元秒（UTC 口径）
 * @param startOffset 起点偏移秒数
 * @param endOffset 终点偏移秒数
 * @param crossedDst 两端偏移不同即判定跨越了规则转换点
 * @param mark 三态标记；端点反转或未知时区标 [TzMark2.INVALID]，跨越转换点标 [TzMark2.ASSUMED]
 */
data class ZoneSpan2(
    val zoneId: String,
    val startEpoch: Long,
    val endEpoch: Long,
    val startOffset: Int,
    val endOffset: Int,
    val crossedDst: Boolean,
    val mark: TzMark2,
)
