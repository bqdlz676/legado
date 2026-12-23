package io.legado.app.core.bookthumb.slice

/**
 * 书签缩略·切片（slice）子包纯数据模型：锚点定位结果、窗口区间与封闭结论。
 *
 * 为什么单列模型件：模型只承载不可变值与封闭分类，不含分支逻辑；与定位 / 规划 /
 * 门面分件后，单测可直接构造模型断言，不必绕开工况分支。本包全部类型 FQN 落在
 * `core.bookthumb.slice` 下，与既有 `core.text.layout.annotate.BandSlice`（高亮切块）、
 * `core.cache.PrefetchWindowPlanner`（预取窗口规划）近名隔离。
 */

/**
 * 锚点定位结果：进度百分比钳位后落在全文第几个字符（0 起）。
 *
 * @param requestedPercent 原始入参百分比，原样留痕，供上层回源核对是否越界。
 * @param percent 钳到 [0, 100] 后的百分比；定位只认这个值。
 * @param charIndex 锚点字符下标；空文本防御为 0，不抛越界。
 * @param percentClamped 原始百分比是否越界被钳位；true 表示入参 <0 或 >100。
 */
data class SliceAnchor(
    val requestedPercent: Double,
    val percent: Double,
    val charIndex: Int,
    val percentClamped: Boolean,
)

/**
 * 切出的文本窗口：左闭右开区间 [start, end)。
 *
 * @param text 窗口子串；与 start/end 同源于入参全文，不做二次裁切。
 * @param start 左端下标（含），恒在 [0, 全文长度] 内。
 * @param end 右端下标（不含），恒 ≥ start。
 * @param headSnapped 左端是否贴章首；与 [tailSnapped] 可同时为 true（窗口宽于全文）。
 * @param tailSnapped 右端是否贴章尾。
 */
data class SliceWindow(
    val text: String,
    val start: Int,
    val end: Int,
    val headSnapped: Boolean,
    val tailSnapped: Boolean,
)

/**
 * 切片封闭结论：窗口成立 / 空全文 / 窗口参数非法，三态互斥，禁 `null` 兜底。
 */
sealed interface SliceResult {

    /** 切片成立：[anchor] 为定位锚点，[window] 为贴边钳位后的窗口。 */
    data class Decided(val anchor: SliceAnchor, val window: SliceWindow) : SliceResult

    /** 全文为空：无字符可切；不按零长度窗口出空串回执。 */
    data class EmptySource(val reason: String) : SliceResult

    /** 窗口参数非法：窗口字符数 ≤ 0；不静默取默认窗口兜底。 */
    data class InvalidWindow(val reason: String) : SliceResult
}
