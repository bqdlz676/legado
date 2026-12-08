package io.legado.app.core.host.chrysanthblank

/**
 * 菊族空态兜底状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定优先级（写死，避免同一输入在两类退化间漂移）：
 * ① 非法：枝长非有限（NaN/±∞）、负、深度负 → Failed 错误码 1；
 * ② 空骨架；③ 坐标全 NaN；④ 单节点；⑤ 退化零长枝；⑥ 层级极深（≥ DEPTH_MAX）；
 * ⑦ 层级极浅（≤1）；⑧ 正常。每一类都返确定对象：占位节点数 ≥1、占位层级夹在区间内，不返 null、不抛异常。
 */
class ChrysanthblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        fallbackNodeCount = 0,
        fallbackDepth = 0,
        repaired = false,
        note = "",
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChrysanthblankStats = ChrysanthblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        val nodes = e.nodes
        if (nodes.any { !it.length.isFinite() || it.length < 0.0 || it.depth < 0 }) {
            // 非法入参先于一切退化判定：负长/负深度不是空态，是数据错误，交壳层报错。
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "chrysanthblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (nodes.isEmpty()) {
            // 空骨架：占位 1 节点、深度 0，保证下游拿到非空对象。
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            state = resolve(
                reason = BlankReason.EMPTY_SKELETON,
                messageKey = "chrysanthblank-skeleton-empty",
                adviceKey = "chrysanthblank-advice-add-branches",
                resolved = false,
                nodeCount = 1,
                depth = 0,
                repaired = true,
                note = "empty-skeleton",
                stage = BlankStage.Empty,
            )
            return state
        }
        if (nodes.all { it.x.isNaN() && it.y.isNaN() }) {
            // 坐标全 NaN：几何位置不可用，占位坐标由壳层落默认构图；深度取入参极值兜底。
            val depth = clampDepth(nodes.maxOf { it.depth })
            stats = stats.copy(allNanCount = stats.allNanCount + 1)
            state = resolve(
                reason = BlankReason.ALL_NAN,
                messageKey = "chrysanthblank-all-nan",
                adviceKey = "chrysanthblank-advice-recompute-coords",
                resolved = false,
                nodeCount = nodes.size,
                depth = depth,
                repaired = true,
                note = "coords-all-nan",
                stage = BlankStage.Degraded,
            )
            return state
        }
        if (nodes.size == 1) {
            // 单节点：不成冠幅，占位单枝，提示继续抽枝。
            stats = stats.copy(singleCount = stats.singleCount + 1)
            state = resolve(
                reason = BlankReason.SINGLE_NODE,
                messageKey = "chrysanthblank-single-node",
                adviceKey = "chrysanthblank-advice-grow-branch",
                resolved = false,
                nodeCount = 1,
                depth = clampDepth(nodes[0].depth),
                repaired = true,
                note = "single-node",
                stage = BlankStage.Degraded,
            )
            return state
        }
        if (nodes.any { it.length <= EPS }) {
            // 退化零长枝：枝长为 0 不贡献伸展，占位按原节点数保留位置，提示补测枝长。
            val depth = clampDepth(nodes.maxOf { it.depth })
            stats = stats.copy(zeroLenCount = stats.zeroLenCount + 1)
            state = resolve(
                reason = BlankReason.ZERO_LENGTH,
                messageKey = "chrysanthblank-zero-length",
                adviceKey = "chrysanthblank-advice-check-length",
                resolved = false,
                nodeCount = nodes.size,
                depth = depth,
                repaired = true,
                note = "zero-length-branch",
                stage = BlankStage.Degraded,
            )
            return state
        }
        val maxDepth = nodes.maxOf { it.depth }
        if (maxDepth >= DEPTH_MAX) {
            // 极深：层级超过上限，渲染与梳理成本失控，占位层级截到上限并提示修剪。
            stats = stats.copy(tooDeepCount = stats.tooDeepCount + 1)
            state = resolve(
                reason = BlankReason.TOO_DEEP,
                messageKey = "chrysanthblank-too-deep",
                adviceKey = "chrysanthblank-advice-prune",
                resolved = false,
                nodeCount = nodes.size,
                depth = DEPTH_MAX,
                repaired = true,
                note = "depth-above-max",
                stage = BlankStage.Degraded,
            )
            return state
        }
        if (maxDepth <= SHALLOW_MAX) {
            // 极浅：层级只有一层左右，冠幅未展开，占位按原层级保留，提示补层。
            stats = stats.copy(tooShallowCount = stats.tooShallowCount + 1)
            state = resolve(
                reason = BlankReason.TOO_SHALLOW,
                messageKey = "chrysanthblank-too-shallow",
                adviceKey = "chrysanthblank-advice-add-layer",
                resolved = false,
                nodeCount = nodes.size,
                depth = clampDepth(maxDepth),
                repaired = true,
                note = "depth-below-min",
                stage = BlankStage.Degraded,
            )
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        state = resolve(
            reason = BlankReason.READY,
            messageKey = "chrysanthblank-ready",
            adviceKey = "chrysanthblank-advice-none",
            resolved = true,
            nodeCount = nodes.size,
            depth = clampDepth(maxDepth),
            repaired = false,
            note = "skeleton-ok",
            stage = BlankStage.Ready,
        )
        return state
    }

    /** 统一组装结论：占位节点数至少 1，占位层级夹区间，标记与提示码一并收口。 */
    private fun resolve(
        reason: BlankReason,
        messageKey: String,
        adviceKey: String,
        resolved: Boolean,
        nodeCount: Int,
        depth: Int,
        repaired: Boolean,
        note: String,
        stage: BlankStage,
    ): BlankResolution {
        lastMark = when (reason) {
            BlankReason.READY -> BlankMark.READY
            BlankReason.EMPTY_SKELETON -> BlankMark.EMPTY_SKELETON
            BlankReason.SINGLE_NODE -> BlankMark.SINGLE_NODE
            BlankReason.ZERO_LENGTH -> BlankMark.ZERO_LENGTH
            BlankReason.ALL_NAN -> BlankMark.ALL_NAN
            BlankReason.TOO_DEEP -> BlankMark.TOO_DEEP
            BlankReason.TOO_SHALLOW -> BlankMark.TOO_SHALLOW
            BlankReason.INVALID -> BlankMark.INVALID
        }
        lastHint = messageKey
        reasonCode = 0
        this.stage = stage
        configured = true
        return BlankResolution(
            reason = reason,
            messageKey = messageKey,
            adviceKey = adviceKey,
            resolved = resolved,
            fallbackNodeCount = if (nodeCount < 1) 1 else nodeCount,
            fallbackDepth = depth,
            repaired = repaired,
            note = note,
        )
    }

    private fun clampDepth(depth: Int): Int = when {
        depth < 0 -> 0
        depth > DEPTH_MAX -> DEPTH_MAX
        else -> depth
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            fallbackNodeCount = 0,
            fallbackDepth = 0,
            repaired = false,
            note = "",
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val DEPTH_MAX = 1000
        const val SHALLOW_MAX = 1
        const val EPS = 1e-9
    }
}
