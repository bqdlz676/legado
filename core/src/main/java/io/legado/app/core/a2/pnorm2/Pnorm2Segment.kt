package io.legado.app.core.a2.pnorm2

/**
 * 路径归一内核算件 · 模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 pnorm2 之外的任何 a2 包互不 import。
 *
 * 分隔符口径：只认 `/`；不碰 `File` / `Path` 实现，输入输出均为字符串。
 */

/**
 * 回执标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 路径合法，折叠 / 压缩正常完成，未越根。
 * - [ASSUMED] 推定态：空串或纯空白输入，回执空基线，不冒充有效路径。
 * - [CLAMPED] 越根夹取态：`..` 弹出栈空（越过根），夹取到根，越根段丢弃并留痕。
 * - [INVALID] 非法输入态：含 NUL 控制符；回执原串不折叠。
 */
enum class Pnorm2Mark { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 折叠过程的内部出栈结果（辅助件，供核心件与画像件对账）。
 *
 * @param stack 折叠后保留的段栈
 * @param escapedRoot 是否发生越根夹取
 * @param dotCount 被折叠的 `.` 段数
 * @param parentCount 被弹出的 `..` 段数
 * @param blankCount 重复 / 首尾分隔符压出的空段数
 */
data class FoldOutcome(
    val stack: List<String>,
    val escapedRoot: Boolean,
    val dotCount: Int,
    val parentCount: Int,
    val blankCount: Int,
)

/**
 * 归一结果只读快照：供统计画像件与上层对账使用。
 *
 * @param normalized 归一后的路径字符串
 * @param segments 归一后的段序列（不含 `.` / `..` / 空段）
 * @param mark 回执标记
 * @param escapedRoot 是否发生越根夹取
 * @param absolute 是否为绝对路径（前导斜杠保留）
 */
data class Pnorm2Result(
    val normalized: String,
    val segments: List<String>,
    val mark: Pnorm2Mark,
    val escapedRoot: Boolean,
    val absolute: Boolean,
)
