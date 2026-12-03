package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.Assembled
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.CycleRejected
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.Failed
import io.legado.app.core.annotate.AnnotationThreadState.MAX_DEPTH
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.OverDepthRejected
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState
import io.legado.app.core.annotate.AnnotationThreadState.ThreadInput
import io.legado.app.core.annotate.AnnotationThreadState.ThreadNode
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.WithOrphans
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.Assembled

/**
 * 批注回复线程装配器：给定一批回复输入，按父引用挂树并出六态封闭结果的纯函数内核。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；状态模型与六态定义见
 * [AnnotationThreadState]。本件只做拓扑校验、挂树与排序，回复折叠合并、作者过滤、未读定位归
 * 既有 [AnnotationThread]，交互与回显归接线层。
 *
 * 〔装配口径〕
 * - 同级（同一父节点下）按发言时间升序；同时间按标识升序兜底定序；输入顺序任意，入口内重排。
 * - 父标识在输入中不存在：该回复进孤儿清单保留原值，不丢弃、不猜挂接位置；可挂接部分照常装配。
 * - 父链成环（含自指）：独立拒绝态，携带完整环路径；不把成环节点并入孤儿桶，不静默丢弃。
 * - 任一回复层级超过 [MAX_DEPTH]：整树拒绝，不静默截断深层节点。
 * - 标识空白、标识重复：失败态；空输入返回空树（[Assembled] 根数量 0、最大深度 -1）。
 */
object AnnotationThreadAssembler {

    /**
     * 装配入口：标识闸 → 重复闸 → 环引用闸 → 孤儿分流 → 层级闸 → 挂树排序。
     *
     * @param inputs 回复原始列表（顺序任意，入口内重排；不就地改动）
     */
    fun assemble(inputs: List<ThreadInput>): ThreadAssemblyState {
        if (inputs.isEmpty()) {
            return Assembled(roots = emptyList(), rootCount = 0, maxDepth = -1)
        }

        validateIdentifiers(inputs)?.let { return it }

        val byId = inputs.associateBy { it.id }
        findCyclePath(inputs, byId)?.let { path ->
            return CycleRejected(
                cyclePath = path,
                reason = "父标识链成环：${path.joinToString(" → ")}，无法排成回复树",
            )
        }

        val (resolvable, orphans) = splitByReachability(inputs)

        findOverDepth(resolvable, byId)?.let { (offendingId, depth) ->
            return OverDepthRejected(
                offendingId = offendingId,
                depth = depth,
                limit = MAX_DEPTH,
                reason = "回复「$offendingId」层级 $depth 超过上限 $MAX_DEPTH，整树退回",
            )
        }

        val roots = buildRoots(resolvable)
        val maxDepth = roots.maxOfOrNull { subtreeMaxLevel(it) } ?: -1

        return if (orphans.isNotEmpty()) {
            WithOrphans(roots = roots, orphans = orphans)
        } else {
            Assembled(roots = roots, rootCount = roots.size, maxDepth = maxDepth)
        }
    }

    /** 标识闸：空白身份、重复标识均属输入不可用，落失败态；不替回复补默认身份。 */
    private fun validateIdentifiers(inputs: List<ThreadInput>): Failed? {
        inputs.firstOrNull { it.id.isBlank() }?.let {
            return Failed("回复标识为空白，回复身份缺失，无法参与装配")
        }
        val seen = mutableSetOf<String>()
        inputs.firstOrNull { !seen.add(it.id) }?.let {
            return Failed("回复标识「${it.id}」重复，同一标识无法区分两条回复")
        }
        return null
    }

    /**
     * 环引用探测：从每条回复沿父链回溯，再次遇到已访问标识即成环；返回含首尾重复节点的环路径。
     * 自指返回 `[id, id]`；无环返回 null。
     */
    private fun findCyclePath(
        inputs: List<ThreadInput>,
        byId: Map<String, ThreadInput>,
    ): List<String>? {
        for (start in inputs) {
            val path = mutableListOf<String>()
            val visited = mutableSetOf<String>()
            var cursor: ThreadInput? = start
            while (cursor != null) {
                if (!visited.add(cursor.id)) {
                    val repeatIndex = path.indexOf(cursor.id)
                    return path.subList(repeatIndex, path.size) + cursor.id
                }
                path += cursor.id
                cursor = cursor.parentId?.let { byId[it] }
            }
        }
        return null
    }

    /** 层级闸：沿父链逐级计层，返回首个超过 [MAX_DEPTH] 的回复及其实测层级。 */
    private fun findOverDepth(
        resolvable: List<ThreadInput>,
        byId: Map<String, ThreadInput>,
    ): Pair<String, Int>? {
        resolvable.firstOrNull { node ->
            levelOf(node, byId) > MAX_DEPTH
        }?.let { offending ->
            return offending.id to levelOf(offending, byId)
        }
        return null
    }

    /** 单条回复层级：根为 0，每向上走一层 +1；父链已排除成环，必终止。 */
    private fun levelOf(node: ThreadInput, byId: Map<String, ThreadInput>): Int {
        var level = 0
        var cursor = node
        while (true) {
            val parent = cursor.parentId?.let { byId[it] } ?: return level
            level += 1
            cursor = parent
        }
    }

    /**
     * 可达性分流：只有沿父链能走到根（parentId 为 null）的节点进可挂接集；父缺失、或父本身被
     * 截断的子孙一并进孤儿清单保留，不静默丢弃。成环已在上一步排除，不动点必终止。
     */
    private fun splitByReachability(
        inputs: List<ThreadInput>,
    ): Pair<List<ThreadInput>, List<ThreadInput>> {
        val reachable = mutableSetOf<String>()
        inputs.filter { it.parentId == null }.forEach { reachable += it.id }
        var changed = true
        while (changed) {
            changed = false
            for (node in inputs) {
                val parent = node.parentId
                if (parent != null && parent in reachable && node.id !in reachable) {
                    reachable += node.id
                    changed = true
                }
            }
        }
        val resolvable = inputs.filter { it.id in reachable }
        val orphanList = inputs.filter { it.id !in reachable }
        return resolvable to orphanList
    }

    /** 根节点（parentId 为 null）列表，同级按时间升序、同时间按标识升序。 */
    private fun buildRoots(resolvable: List<ThreadInput>): List<ThreadNode> = resolvable
        .filter { it.parentId == null }
        .sortedWith(siblingOrder)
        .map { buildNode(it, resolvable, level = 0) }

    /** 递归挂子节点；子级同样按同级次序排定，层级 = 父层级 + 1。 */
    private fun buildNode(
        input: ThreadInput,
        resolvable: List<ThreadInput>,
        level: Int,
    ): ThreadNode {
        val children = resolvable
            .filter { it.parentId == input.id }
            .sortedWith(siblingOrder)
            .map { buildNode(it, resolvable, level + 1) }
        return ThreadNode(
            id = input.id,
            parentId = input.parentId,
            timestamp = input.timestamp,
            level = level,
            children = children,
        )
    }

    /** 同级次序：时间升序优先，同时间按标识升序兜底。 */
    private val siblingOrder: Comparator<ThreadInput> =
        compareBy({ it.timestamp }, { it.id })

    /** 子树内最大层级：自身层级与其全部子节点层级取大。 */
    private fun subtreeMaxLevel(node: ThreadNode): Int =
        maxOf(node.level, node.children.maxOfOrNull { subtreeMaxLevel(it) } ?: node.level)
}
