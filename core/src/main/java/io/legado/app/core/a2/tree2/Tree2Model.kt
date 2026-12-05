package io.legado.app.core.a2.tree2

/**
 * 目录树组装内核算件 · 模型（辅助件）。
 *
 * 纯算口径：不持线程、不做 IO、不读系统时钟、无可变全局；三态全部用枚举，不散字符串。
 * 本包与 tree2 之外的任何 a2 包互不 import。
 *
 * 分隔符口径：只认 `/`；输入输出均为字符串，不碰 `File` / `Path` 实现。
 */

/**
 * 回执标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 路径列表合法，建树完成，无推定、截断、非法情形。
 * - [ASSUMED] 推定态：空路径列表，回执空树基线，不冒充有效目录结构。
 * - [CLAMPED] 截断态：路径段数越过深度上限，超出部分不再下挂，按条计数留痕。
 * - [INVALID] 非法条目态：整条路径含 NUL 控制符或段名为空白；不入树并计数。
 */
enum class Tree2Mark { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 目录树节点（装配完成后的只读快照）。
 *
 * @param name 段名；空白段在装配层判 invalid
 * @param path 节点完整路径（`/` 拼接）
 * @param depth 节点深度；根下第一层为 1
 * @param children 同级顺序子节点，排序后冻结
 * @param duplicate 同一路径重复出现
 * @param invalid 节点来自含空白段的非法条目
 */
data class Tree2Node(
    val name: String,
    val path: String,
    val depth: Int,
    val children: List<Tree2Node>,
    val duplicate: Boolean = false,
    val invalid: Boolean = false,
)

/**
 * 组装结果只读快照：根清单 + 四类边界计数。
 *
 * @param roots 根节点清单，同层排序后冻结
 * @param nodeCount 入树节点总数（含自动补挂的中间目录）
 * @param duplicateCount 重复路径条数
 * @param invalidCount 非法条目条数（NUL / 空白段）
 * @param truncatedCount 越过深度上限被截断的条目条数
 * @param mark 回执标记
 */
data class Tree2Result(
    val roots: List<Tree2Node>,
    val nodeCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int,
    val truncatedCount: Int,
    val mark: Tree2Mark,
)
