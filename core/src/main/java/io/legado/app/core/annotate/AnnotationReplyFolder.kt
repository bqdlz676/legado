package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.CycleRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.DuplicateFloorRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.Expanded
import io.legado.app.core.annotate.AnnotationReplyState.MAX_DEPTH
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.MissingParentRejected
import io.legado.app.core.annotate.AnnotationReplyState.MissingParentRef
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.NegativeCountRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.OverDepthRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState
import io.legado.app.core.annotate.AnnotationReplyState.ReplyInput
import io.legado.app.core.annotate.AnnotationReplyState.ReplyNode
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.RootOnly
import io.legado.app.core.annotate.AnnotationReplyState.VISIBLE_LEVELS
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.DuplicateFloorRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.Expanded
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.MissingParentRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.NegativeCountRejected

/**
 * 批注回复楼层折叠器：按楼层构树、末 N 层全显、更早层折叠并回报折叠条数的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与阈值见 [AnnotationReplyState]。
 * 本件只做楼层校验、挂树与层级带折叠；拓扑装配归 `AnnotationThreadAssembler`，同作者连发合并归
 * `AnnotationThread`，列表分组归 `AnnotationListGrouper`，相邻区间合并归 `AnnotationMerger`，
 * 交互与回显归接线层。
 *
 * 〔折叠口径〕
 * - 可见层 = 树内最深 [VISIBLE_LEVELS] 层；更早层回复进折叠清单，条数显式回报，禁静默丢弃。
 * - 同级按楼层号升序；输出全部按楼层号升序稳定；同输入两次调用结果一致，不依赖输入原序或 hash 序。
 * - 父楼层悬空 / 楼层重复 / 成环 / 超深 / 负条数均整树拒绝，涉事楼层与原因随拒绝态带回。
 */
object AnnotationReplyFolder {

    /**
     * 折叠入口：负条数闸 → 空树闸 → 重复楼层闸 → 悬空父闸 → 成环闸 → 超深闸 → 构树分层。
     *
     * @param replies 回复原始列表（顺序任意，入口内重排；不就地改动）
     * @param declaredCount 声明回复条数；默认取 [replies] 条数，小于 0 落负条数拒绝
     */
    fun fold(replies: List<ReplyInput>, declaredCount: Int = replies.size): ReplyFoldState {
        if (declaredCount < 0) {
            return NegativeCountRejected(
                declaredCount = declaredCount,
                reason = "声明回复数 $declaredCount 为负，回复口径非法",
            )
        }
        if (replies.isEmpty()) {
            return RootOnly
        }

        duplicateFloors(replies)?.let { return it }
        missingParents(replies)?.let { return it }
        findCycle(replies)?.let { return it }

        val byFloor = replies.associateBy { it.floor }
        findOverDepth(replies, byFloor)?.let { return it }

        val roots = buildRoots(replies)
        val allNodes = flatten(roots)
        val maxDepth = roots.maxOfOrNull { subtreeMaxLevel(it) } ?: -1
        val visibleLevelStart = maxDepth - VISIBLE_LEVELS + 1
        val visible = allNodes.filter { it.level >= visibleLevelStart }
        val collapsed = allNodes.filter { it.level < visibleLevelStart }

        return Expanded(
            roots = roots,
            visibleFloors = visible.map { it.floor }.sorted(),
            collapsedCount = collapsed.size,
            visibleReplies = visible.sortedBy { it.floor },
            collapsedReplies = collapsed.sortedBy { it.floor },
            maxDepth = maxDepth,
        )
    }

    /** 重复楼层闸：同一楼层号出现多次即拒绝，重复号按升序列出；无重复返回 null。 */
    private fun duplicateFloors(replies: List<ReplyInput>): DuplicateFloorRejected? {
        val duplicate = replies.groupingBy { it.floor }.eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        if (duplicate.isEmpty()) return null
        return DuplicateFloorRejected(
            duplicateFloors = duplicate,
            reason = "楼层 ${duplicate.joinToString("、")} 重复，同一楼层号无法区分两条回复",
        )
    }

    /** 悬空父闸：父楼层号不在输入楼层集即拒绝，逐条列出涉事回复楼层与其悬空父楼层；无悬空返回 null。 */
    private fun missingParents(replies: List<ReplyInput>): MissingParentRejected? {
        val floors = replies.map { it.floor }.toSet()
        val missing = replies
            .filter { it.parentFloor != null && it.parentFloor !in floors }
            .map { MissingParentRef(floor = it.floor, parentFloor = it.parentFloor!!) }
            .sortedBy { it.floor }
        if (missing.isEmpty()) return null
        val refs = missing.joinToString("、") { "${it.floor}→父${it.parentFloor}" }
        return MissingParentRejected(
            missing = missing,
            reason = "回复楼层 $refs 的父楼层不存在，无法挂入回复树",
        )
    }

    /**
     * 成环闸：从每条回复沿父楼层回溯，再次遇到已访问楼层即成环；返回含首尾重复楼层的环路径。
     * 自指返回 `[floor, floor]`；无环返回 null。
     */
    private fun findCycle(replies: List<ReplyInput>): CycleRejected? {
        val byFloor = replies.associateBy { it.floor }
        for (start in replies) {
            val path = mutableListOf<Int>()
            val visited = mutableSetOf<Int>()
            var cursor: ReplyInput? = start
            while (cursor != null) {
                if (!visited.add(cursor.floor)) {
                    val repeatIndex = path.indexOf(cursor.floor)
                    val cycle = path.subList(repeatIndex, path.size) + cursor.floor
                    return CycleRejected(
                        cyclePath = cycle,
                        reason = "父楼层链成环：${cycle.joinToString(" → ")}，无法排成回复树",
                    )
                }
                path += cursor.floor
                cursor = cursor.parentFloor?.let { byFloor[it] }
            }
        }
        return null
    }

    /** 超深闸：沿父楼层链逐级计层，返回首个超过 [MAX_DEPTH] 的回复及其实测层级；未超深返回 null。 */
    private fun findOverDepth(
        replies: List<ReplyInput>,
        byFloor: Map<Int, ReplyInput>,
    ): OverDepthRejected? {
        replies.firstOrNull { levelOf(it, byFloor) > MAX_DEPTH }?.let { offending ->
            val depth = levelOf(offending, byFloor)
            return OverDepthRejected(
                offendingFloor = offending.floor,
                depth = depth,
                limit = MAX_DEPTH,
                reason = "回复楼层 ${offending.floor} 层级 $depth 超过上限 $MAX_DEPTH，整树退回",
            )
        }
        return null
    }

    /** 单条回复层级：根为 0，每向上走一层 +1；父链已排除成环，必终止。 */
    private fun levelOf(node: ReplyInput, byFloor: Map<Int, ReplyInput>): Int {
        var level = 0
        var cursor = node
        while (true) {
            val parent = cursor.parentFloor?.let { byFloor[it] } ?: return level
            level += 1
            cursor = parent
        }
    }

    /** 根节点（parentFloor 为 null）列表，按楼层号升序。 */
    private fun buildRoots(replies: List<ReplyInput>): List<ReplyNode> = replies
        .filter { it.parentFloor == null }
        .sortedBy { it.floor }
        .map { buildNode(it, replies, level = 0) }

    /** 递归挂子节点；子级同样按楼层号升序，层级 = 父层级 + 1。 */
    private fun buildNode(
        input: ReplyInput,
        replies: List<ReplyInput>,
        level: Int,
    ): ReplyNode {
        val children = replies
            .filter { it.parentFloor == input.floor }
            .sortedBy { it.floor }
            .map { buildNode(it, replies, level + 1) }
        return ReplyNode(
            floor = input.floor,
            parentFloor = input.parentFloor,
            author = input.author,
            text = input.text,
            timestamp = input.timestamp,
            level = level,
            children = children,
        )
    }

    /** 前序摊平整树节点序列，用于分层与输出定序。 */
    private fun flatten(node: ReplyNode): List<ReplyNode> =
        listOf(node) + node.children.flatMap { flatten(it) }

    /** 摊平多棵根树的节点序列。 */
    private fun flatten(roots: List<ReplyNode>): List<ReplyNode> =
        roots.flatMap { flatten(it) }

    /** 子树内最大层级：自身层级与其全部子节点层级取大。 */
    private fun subtreeMaxLevel(node: ReplyNode): Int =
        maxOf(node.level, node.children.maxOfOrNull { subtreeMaxLevel(it) } ?: node.level)
}
