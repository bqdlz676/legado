package io.legado.app.core.tagboard.tree

/**
 * 树节点：标签路径归并后的一层；[children] 按子标签首见序去重保序，不依赖哈希遍历次序。
 *
 * 为什么不可变：归并结论要交接线层反复渲染而不被回写；子列表在出树时冻结，后续
 * 累计不再改动本节点。
 *
 * @param label 归一 / 别名收敛后的节点标签名
 * @param children 下一层子节点；叶子节点为空列表，不写 `null` 兜底
 */
data class TagTreeNode(
    val label: String,
    val children: List<TagTreeNode>,
)

/**
 * 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是哪一条脏数据被跳过。
 *
 * 〔DUP 说明〕简单名 `BlankDropped` 在 tree / column / heat 三包内各自声明，靠 FQN
 * 隔离，包间互不 import；详见批单 §DUP。
 */
data class BlankDropped(
    val originalIndex: Int,
    val rawPath: String?,
)

/**
 * 过深路径留痕：路径级数超过 [TagTreeMerger.MAX_DEPTH]，截断到上限后仍入树，
 * 原路径与保留级数一并回传，便于回源核对截断口径。
 *
 * @param originalIndex 原始序列下标，与 [TagInput.originalIndex] 对齐
 * @param rawPath 截断前的归一后路径串
 * @param keptDepth 实际入树保留的级数（等于上限值）
 */
data class DeepPath(
    val originalIndex: Int,
    val rawPath: String,
    val keptDepth: Int,
)

/**
 * 归并留痕汇总：空白剔除、过深截断、别名合并逐条可回源；成功态必带本对象，
 * 字段为 0 或空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 tree / column / heat 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 §DUP。
 */
data class Trace(
    /** 折叠后为空白、未占位的原始条目清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 超过深度上限、被截断入树的路径清单（保序）。 */
    val deepPaths: List<DeepPath>,

    /** 经别名表收敛到正式名的条目条数；未走别名的条目不计入。 */
    val mergedAliasCount: Int,

    /** 剔除空白后存活的条目条数；与空白条数相加即本轮喂入总数。 */
    val aliveCount: Int,
)

/**
 * 归并结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空树兜底）。
 */
sealed interface TreeOutcome {

    /**
     * 成树态：无别名成环、存活条目归并完成。[root] 为虚拟根，其 [TagTreeNode.children]
     * 即顶层标签首见序；标签名本身不入根的 `label`。
     */
    data class Built(
        val root: TagTreeNode,
        val trace: Trace,
    ) : TreeOutcome

    /**
     * 成环态：别名表存在 A→B→A 的闭合环，正式名无法收敛，整版拒绝归并。
     *
     * @param cycle 成环的别名链（环上节点依次排列，首尾相接）
     * @param reason 人读原因，说明环无法收敛
     */
    data class Cyclic(
        val cycle: List<String>,
        val reason: String,
    ) : TreeOutcome

    /**
     * 空态：入参序列为空，或剔除空白后无任何存活条目。带原因与空白留痕交上层提示，
     * 不返回空树让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : TreeOutcome
}
