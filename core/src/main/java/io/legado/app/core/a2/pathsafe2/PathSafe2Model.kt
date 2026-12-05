package io.legado.app.core.a2.pathsafe2

/**
 * 路径安全内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 a2 下其他任何包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 相对路径安全归一完成，无推定、钳制、非法情形。
 * - [ASSUMED] 空路径推定态：入参空白，回执 "." 占位，不冒充有效路径。
 * - [CLAMPED] 最长路径夹取态：段数或总字符越界，截断到上限后出结果。
 * - [INVALID] 非法输入态：检出越界 `..` 逃逸，回执空串并标注 escaped。
 *
 * 优先级：INVALID > ASSUMED > CLAMPED > PLAIN；一趟回执只记一个标记。
 */
enum class PathSafeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 路径归一回执只读快照：供统计画像件与上层对账使用。
 *
 * @param normalized 归一后的相对路径（`/` 连接）；INVALID 时为空串
 * @param segments 归一后的路径段序；INVALID 时为空表
 * @param escaped 是否检出越界 `..` 逃逸
 * @param absoluteStripped 是否剥掉过前导斜杠或盘符前缀
 * @param reservedCleaned 按保留设备名改名的段数
 * @param trailingTrimmed 逐段剥掉的尾部点 / 空白字符个数
 * @param mark 三态标记
 */
data class PathSafeOutcome(
    val normalized: String,
    val segments: List<String>,
    val escaped: Boolean,
    val absoluteStripped: Boolean,
    val reservedCleaned: Int,
    val trailingTrimmed: Int,
    val mark: PathSafeMark2,
)
