package io.legado.app.core.host.bambooform

/**
 * 竹族枝干骨架形态状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：节点坐标、直径必须为有限非负数，父下标 -1 或落在 [0, nodeCount)，且向上链不得成环；
 * 任一不满足落 Failed（错误码 1），不抛异常。空骨架落 Empty；单节点落 Degraded（仅出外包框，分叉/弯曲为 0）。
 * 分叉数 = 子节点数 ≥2 的父节点个数；弯曲度 = 可成链三段的折角平均转角（度），退化零段不计；
 * 冠幅外包框取全部有效节点的坐标极值。nowMs 仅入参透传，不取系统时钟。
 */
class BambooformHost {

    /** 当前形态结论（不可变，外部只读）。 */
    var state: FormReport = FormReport(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        nodeCount = 0,
        forkCount = 0,
        bendDegrees = 0.0,
        minX = 0.0,
        maxX = 0.0,
        minY = 0.0,
        maxY = 0.0,
        crownWidth = 0.0,
        crownHeight = 0.0,
        validNodeCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BambooformStats = BambooformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：骨架检视与复位统一在此分派，外部不直接改内部结论，保证父链成环校验与冠幅分叉口径收口一处。 */
    fun dispatch(event: FormEvent): FormReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormReport {
        val nodes = e.nodes
        if (nodes.isEmpty()) {
            // 空骨架：没有可量的几何量，全部归零并落 Empty；不抛异常、不返 null。
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.EMPTY
            lastHint = "bambooform-skeleton-empty"
            reasonCode = 0
            state = FormReport(
                reason = FormReason.EMPTY,
                messageKey = "bambooform-skeleton-empty",
                adviceKey = "bambooform-advice-add-branches",
                resolved = false,
                nodeCount = 0,
                forkCount = 0,
                bendDegrees = 0.0,
                minX = 0.0,
                maxX = 0.0,
                minY = 0.0,
                maxY = 0.0,
                crownWidth = 0.0,
                crownHeight = 0.0,
                validNodeCount = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (!isValidShape(nodes)) {
            // 非法入参统一收口为错误码，由壳层按提示码处置；本层不抛、不吞异常。
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "bambooform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        val childCount = IntArray(nodes.size)
        nodes.forEach { n -> if (n.parentIndex >= 0) childCount[n.parentIndex] += 1 }
        val forkCount = childCount.count { it >= FORK_ARITY }
        val bend = averageBend(nodes)
        val box = crownBox(nodes)
        if (nodes.size == 1) {
            // 单节点：分叉与弯曲无从谈起，只出节点自身外包框；落 Degraded 供壳层描点。
            stats = stats.copy(singleCount = stats.singleCount + 1)
            lastMark = FormMark.SINGLE_NODE
            lastHint = "bambooform-single-node"
            reasonCode = 0
            state = FormReport(
                reason = FormReason.SINGLE_NODE,
                messageKey = "bambooform-single-node",
                adviceKey = "bambooform-advice-grow-branch",
                resolved = false,
                nodeCount = nodes.size,
                forkCount = 0,
                bendDegrees = 0.0,
                minX = box.first,
                maxX = box.second,
                minY = box.third,
                maxY = box.fourth,
                crownWidth = box.second - box.first,
                crownHeight = box.fourth - box.third,
                validNodeCount = nodes.size,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            forkSeenTotal = stats.forkSeenTotal + forkCount,
            nodeSeenTotal = stats.nodeSeenTotal + nodes.size,
        )
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormReport(
            reason = FormReason.READY,
            messageKey = "bambooform-ready",
            adviceKey = "bambooform-advice-none",
            resolved = true,
            nodeCount = nodes.size,
            forkCount = forkCount,
            bendDegrees = bend,
            minX = box.first,
            maxX = box.second,
            minY = box.third,
            maxY = box.fourth,
            crownWidth = box.second - box.first,
            crownHeight = box.fourth - box.third,
            validNodeCount = nodes.size,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    /** 合法性校验：有限数、非负直径、父下标区间、父链不成环；任一不过即非法。 */
    private fun isValidShape(nodes: List<BranchNode>): Boolean {
        nodes.forEachIndexed { i, n ->
            if (n.diameter.isNaN() || n.diameter < 0.0) return false
            if (n.x.isNaN() || n.y.isNaN()) return false
            if (n.parentIndex < -1 || n.parentIndex >= nodes.size) return false
            if (n.parentIndex == i) return false
        }
        nodes.indices.forEach { start ->
            var cursor = start
            var steps = 0
            val visited = BooleanArray(nodes.size)
            while (cursor >= 0) {
                if (visited[cursor]) return false // 父链回到已访问节点，即成环。
                visited[cursor] = true
                cursor = nodes[cursor].parentIndex
                steps += 1
                if (steps > nodes.size) return false
            }
        }
        return true
    }

    /**
     * 平均弯曲度：对每个有祖父的节点，取「祖父→父」「父→己」两段向量的夹角平均。
     * 为什么用三段折角：两点只能定直线，弯曲必须由连续两段方向变化体现；零长段向量退化，跳过不计。
     */
    private fun averageBend(nodes: List<BranchNode>): Double {
        var sum = 0.0
        var triples = 0
        nodes.forEachIndexed { i, n ->
            val p = if (n.parentIndex >= 0) nodes[n.parentIndex] else null
            val gp = if (p != null && p.parentIndex >= 0) nodes[p.parentIndex] else null
            if (p == null || gp == null) return@forEachIndexed
            val ux = p.x - gp.x
            val uy = p.y - gp.y
            val vx = n.x - p.x
            val vy = n.y - p.y
            if (length(ux, uy) < EPS || length(vx, vy) < EPS) return@forEachIndexed
            val cross = ux * vy - uy * vx
            val dot = ux * vx + uy * vy
            val angle = Math.toDegrees(Math.atan2(Math.abs(cross), dot))
            sum += angle
            triples += 1
        }
        if (triples == 0) return 0.0
        return Math.round(sum / triples * 10000.0) / 10000.0
    }

    /** 冠幅外包框：坐标极值四元组 (minX, maxX, minY, maxY)；单节点宽高为 0。 */
    private fun crownBox(nodes: List<BranchNode>): Quadruple {
        var minX = nodes[0].x
        var maxX = nodes[0].x
        var minY = nodes[0].y
        var maxY = nodes[0].y
        nodes.forEach { n ->
            if (n.x < minX) minX = n.x
            if (n.x > maxX) maxX = n.x
            if (n.y < minY) minY = n.y
            if (n.y > maxY) maxY = n.y
        }
        return Quadruple(minX, maxX, minY, maxY)
    }

    private fun length(x: Double, y: Double): Double = Math.sqrt(x * x + y * y)

    private fun onReset(): FormReport {
        state = FormReport(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            nodeCount = 0,
            forkCount = 0,
            bendDegrees = 0.0,
            minX = 0.0,
            maxX = 0.0,
            minY = 0.0,
            maxY = 0.0,
            crownWidth = 0.0,
            crownHeight = 0.0,
            validNodeCount = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    private data class Quadruple(
        val first: Double,
        val second: Double,
        val third: Double,
        val fourth: Double,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val FORK_ARITY = 2
        const val EPS = 1e-9
    }
}
