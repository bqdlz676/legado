package io.legado.app.core.a2.autoname2

/**
 * 自动命名内核算件 · 数据模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 a2 下其他任何包互不 import。
 */

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 书名作者正常成候选，无兜底、无截断、无非法情形。
 * - [ASSUMED] 空名兜底态：书名作者归一后为空，改用兜底名成候选，不冒充原始书名。
 * - [CLAMPED] 长度钳制态：候选长度超过字符上限，截断到上限后成候选。
 * - [INVALID] 非法输入态：书名作者与兜底名归一后皆空，回执空串，不产出可用文件名。
 *
 * 优先级：INVALID > ASSUMED > CLAMPED > PLAIN；一趟回执只记一个标记。
 */
enum class AutoNameMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 命名入参（不可变）。
 *
 * @param title 书名原始串
 * @param author 作者原始串
 * @param maxNameLength 文件名字符上限；≤0 按 64 兜底，不在此抛错
 * @param fallback 书名作者皆空时的兜底名
 * @param separator 书名与作者之间的连接符
 */
data class AutoNameInput(
    val title: String,
    val author: String,
    val maxNameLength: Int = 64,
    val fallback: String = "未命名",
    val separator: String = " - ",
)

/**
 * 命名回执只读快照：供统计画像件与上层对账使用。
 *
 * @param finalName 含序号避让后的最终候选名；[mark] 为 INVALID 时为空串
 * @param baseName 清洗截断后的主名（未加序号）；INVALID 时为空串
 * @param mark 三态标记
 * @param replacedIllegal 被替换为下划线的非法文件名字符个数
 * @param truncated 是否发生过长度截断
 * @param suffixed 是否因避让既有名追加过 ` (n)` 序号
 */
data class AutoNameOutcome(
    val finalName: String,
    val baseName: String,
    val mark: AutoNameMark2,
    val replacedIllegal: Int,
    val truncated: Boolean,
    val suffixed: Boolean,
)
