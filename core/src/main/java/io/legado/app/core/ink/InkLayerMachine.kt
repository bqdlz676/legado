package io.legado.app.core.ink

/**
 * 图层层级与不透明度纯函数裁决器（core 侧纯 JVM：只做栈内换位、置顶置底与不透明度夹取，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [InkLayerResult] sealed 分支）。
 *
 * 〔口径〕入口 [apply]：层数闸 → 层 id 定位闸 → 按事件分派换位 / 夹取。上移与下移只换一位，
 * 置顶与置底移到两端，指定次序落到目标位；边界位（首端上移、尾端下移、已在目标端）返回原状
 * 并以 `changed = false` 显式回报未变。不透明度有限越界值夹取到 [0,1] 并回带原值，非有限值
 * 拒绝。
 *
 * 〔确定性〕同一入参逐次复现同一结论；不持有可变成员、不读系统时钟；条目列严格保输入序，
 * 换位只在列表下标间进行，结果次序按下标重算，不依赖 hash 序。
 *
 * 〔校验顺序〕层数超上限 → 层 id 不存在 → 次序越界 → 不透明度非有限 → 换位 / 夹取。任一闸
 * 未过即落对应 [InkLayerResult.Rejected] 分支，非法输入原值随拒绝态回显，不静默夹取、不裸抛、
 * 不留空白态。
 */
object InkLayerMachine {

    /**
     * 对当前图层栈应用一次操作事件，返回封闭结论。
     *
     * @param entries 当前条目列；首端为置顶端，尾端为置底端，本件保序输出。
     * @param event 待执行的图层操作事件。
     * @param config 阈值配置；层数上限由其提供，默认 [LayerConfig.Default]。
     * @return 各 [InkLayerResult] 分支之一；拒绝态保留拒绝前原样条目列。
     */
    fun apply(
        entries: List<InkLayerEntry>,
        event: InkLayerEvent,
        config: LayerConfig = LayerConfig.Default,
    ): InkLayerResult {
        if (entries.size > config.maxLayers) {
            return InkLayerResult.Rejected(
                reason = InkLayerRejectionReason.TOO_MANY_LAYERS,
                detail = "层数超上限：当前 ${entries.size} 层 > 上限 ${config.maxLayers}，栈原样不动",
                layerId = null,
                entries = entries,
            )
        }

        val layerId = layerIdOf(event)
        val index = entries.indexOfFirst { it.id == layerId }
        if (index < 0) {
            return InkLayerResult.Rejected(
                reason = InkLayerRejectionReason.LAYER_NOT_FOUND,
                detail = "层 id 不存在：`$layerId` 不在当前 ${entries.size} 层栈内",
                layerId = layerId,
                entries = entries,
            )
        }

        return when (event) {
            is InkLayerEvent.MoveUp -> moveOneStep(entries, event.layerId, index, direction = -1)
            is InkLayerEvent.MoveDown -> moveOneStep(entries, event.layerId, index, direction = 1)
            is InkLayerEvent.MoveToTop -> moveToEnd(entries, event.layerId, index, targetIndex = 0)
            is InkLayerEvent.MoveToBottom ->
                moveToEnd(entries, event.layerId, index, targetIndex = entries.lastIndex)
            is InkLayerEvent.MoveToRank -> moveToRank(entries, event.layerId, index, event.rank)
            is InkLayerEvent.SetOpacity -> applyOpacity(entries, event.layerId, event.opacity)
        }
    }

    /**
     * 上移 / 下移一位；[direction] −1 = 向置顶端，+1 = 向置底端。
     *
     * 已在对应边界位时不换位，返回原条目列并以 `changed = false` 显式回报未变。
     */
    private fun moveOneStep(
        entries: List<InkLayerEntry>,
        layerId: String,
        index: Int,
        direction: Int,
    ): InkLayerResult {
        val target = index + direction
        if (target < 0 || target > entries.lastIndex) {
            return InkLayerResult.Reordered(
                entries = entries,
                layerId = layerId,
                previousOrder = index,
                newOrder = index,
                changed = false,
            )
        }
        val moved = moveTo(entries, from = index, target = target)
        return InkLayerResult.Reordered(
            entries = moved,
            layerId = layerId,
            previousOrder = index,
            newOrder = target,
            changed = true,
        )
    }

    /**
     * 置顶 / 置底；目标端即当前位时不换位，`changed = false` 回报未变。
     */
    private fun moveToEnd(
        entries: List<InkLayerEntry>,
        layerId: String,
        index: Int,
        targetIndex: Int,
    ): InkLayerResult {
        val top = targetIndex == 0
        if (index == targetIndex) {
            return if (top) {
                InkLayerResult.MovedToTop(
                    entries = entries,
                    layerId = layerId,
                    previousOrder = index,
                    newOrder = index,
                    changed = false,
                )
            } else {
                InkLayerResult.MovedToBottom(
                    entries = entries,
                    layerId = layerId,
                    previousOrder = index,
                    newOrder = index,
                    changed = false,
                )
            }
        }
        val moved = moveTo(entries, from = index, target = targetIndex)
        return if (top) {
            InkLayerResult.MovedToTop(
                entries = moved,
                layerId = layerId,
                previousOrder = index,
                newOrder = targetIndex,
                changed = true,
            )
        } else {
            InkLayerResult.MovedToBottom(
                entries = moved,
                layerId = layerId,
                previousOrder = index,
                newOrder = targetIndex,
                changed = true,
            )
        }
    }

    /**
     * 落到指定次序；目标位越界落 [InkLayerRejectionReason.RANK_OUT_OF_RANGE]，
     * 目标位即当前位时不换位、`changed = false`。
     */
    private fun moveToRank(
        entries: List<InkLayerEntry>,
        layerId: String,
        index: Int,
        rank: Int,
    ): InkLayerResult {
        if (rank < 0 || rank > entries.lastIndex) {
            return InkLayerResult.Rejected(
                reason = InkLayerRejectionReason.RANK_OUT_OF_RANGE,
                detail = "次序越界：目标位 $rank 不在 [0, ${entries.lastIndex}] 内",
                layerId = layerId,
                entries = entries,
            )
        }
        if (rank == index) {
            return InkLayerResult.Reordered(
                entries = entries,
                layerId = layerId,
                previousOrder = index,
                newOrder = index,
                changed = false,
            )
        }
        val moved = moveTo(entries, from = index, target = rank)
        return InkLayerResult.Reordered(
            entries = moved,
            layerId = layerId,
            previousOrder = index,
            newOrder = rank,
            changed = true,
        )
    }

    /**
     * 应用不透明度：非有限值落 [InkLayerRejectionReason.OPACITY_OUT_OF_RANGE]；有限越界值
     * 夹取到 [LayerConfig.OPACITY_MIN]..[LayerConfig.OPACITY_MAX]，原值随结论回带。
     */
    private fun applyOpacity(
        entries: List<InkLayerEntry>,
        layerId: String,
        rawOpacity: Float,
    ): InkLayerResult {
        if (!rawOpacity.isFinite()) {
            return InkLayerResult.Rejected(
                reason = InkLayerRejectionReason.OPACITY_OUT_OF_RANGE,
                detail = "不透明度非有限：`$rawOpacity` 无法做确定性夹取，须为有限值 ∈ [0,1]",
                layerId = layerId,
                entries = entries,
            )
        }
        val applied = rawOpacity.coerceIn(LayerConfig.OPACITY_MIN, LayerConfig.OPACITY_MAX)
        val clamped = rawOpacity < LayerConfig.OPACITY_MIN || rawOpacity > LayerConfig.OPACITY_MAX
        val updated = entries.mapIndexed { i, entry ->
            if (entry.id == layerId) {
                entry.copy(order = i, opacity = applied)
            } else {
                entry.copy(order = i)
            }
        }
        return InkLayerResult.OpacityApplied(
            entries = updated,
            layerId = layerId,
            rawOpacity = rawOpacity,
            appliedOpacity = applied,
            clamped = clamped,
        )
    }

    /**
     * 把 [from] 位条目移到 [target] 位，其余条目按原相对次序补位；返回次序按下标重算的新列。
     *
     * 〔为什么存在〕换位只改列表位置、不改条目内容；先摘出目标条目再按目标位插入，避免交换
     * 双写时相对次序漂移，保证同输入结果确定。
     */
    private fun moveTo(
        entries: List<InkLayerEntry>,
        from: Int,
        target: Int,
    ): List<InkLayerEntry> {
        val moved = entries[from]
        val rest = entries.filterIndexed { i, _ -> i != from }
        val out = ArrayList<InkLayerEntry>(entries.size)
        out.addAll(rest)
        out.add(target, moved)
        return out.mapIndexed { i, entry -> entry.copy(order = i) }
    }

    /** 取事件携带的层 id；六类事件均带层 id，封闭分派无遗漏。 */
    private fun layerIdOf(event: InkLayerEvent): String = when (event) {
        is InkLayerEvent.MoveUp -> event.layerId
        is InkLayerEvent.MoveDown -> event.layerId
        is InkLayerEvent.MoveToTop -> event.layerId
        is InkLayerEvent.MoveToBottom -> event.layerId
        is InkLayerEvent.MoveToRank -> event.layerId
        is InkLayerEvent.SetOpacity -> event.layerId
    }
}
