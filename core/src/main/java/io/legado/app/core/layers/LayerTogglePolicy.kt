package io.legado.app.core.layers

/**
 * 地图图层开关策略（纯 JVM，零平台依赖）。
 *
 * 为什么存在：沙盘六类图层的开合、依赖、互斥、默认态与可见性上限裁决是一套不依赖
 * Android 绘图与 UI 的规则；沉到 core 可被纯 JVM 单测，接线层只发动作、不改状态。
 * 本件不持有 `Paint`、不读时钟、不读全局状态，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 口径出处：规矩总纲 P-07「图层开关六项。疆域/城池/河流/行军路线/等高线/卫星底图；
 * 默认开 疆域+城池+河流。」六项名与默认集集中在 [MapLayer] 与 [LayerState.DEFAULT]
 * 定义，不在分支里散落项名常量。
 *
 * 〔冻结口径〕
 * - 六项固定：疆域 / 城池 / 河流 / 行军路线 / 等高线 / 卫星底图；默认开前三项。
 * - 依赖：规格未声明任何层间依赖，六项 [MapLayer.dependsOn] 恒为 null（无依赖）；
 *   等高线不依附卫星底图——卫星底图关闭时，等高线仍可独立开启，不得被连带关闭。
 * - 互斥：行军路线与卫星底图可同开；本策略没有图层之间的互斥收束。唯一被拒绝的
 *   「重复开关」是同一批次内对同一图层下发冲突或重复动作（见 [LayerVerdict.IllegalRepeat]）。
 * - 上限：同时开启不得超过 [MAX_OPEN] 项；超限逐项拒绝并在结论中列出被拒图层，
 *   不静默丢弃、不截断前缀。
 * - 边界全部 sealed：未知层名 / 空请求集 / 重复项 / 净变化为零 / 超限 / 非法重复各有
 *   封闭分支，禁 null 兜底、禁静默降级、禁空白态。
 */
object LayerTogglePolicy {

    /**
     * 同时开启图层数上限（项）。
     *
     * 为什么是 4：P-07 口径「三层以内看得清，全开则乱」，本策略把可见上限定在 4；
     * 阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_OPEN: Int = 4

    /**
     * 六类固定图层；[displayName] 与 P-07 项名逐字对齐，不得改写或近义替换。
     *
     * @param displayName P-07 原文项名；未知态据此逐字比对。
     * @param dependsOn 依赖层；规格无依赖，六项恒为 null（显式声明无依赖）。
     */
    enum class MapLayer(val displayName: String, val dependsOn: MapLayer?) {
        /** 疆域：政权边界填充层，默认开启。 */
        REALM("疆域", null),

        /** 城池：据点标注层，默认开启。 */
        CITY("城池", null),

        /** 河流：水系层，默认开启。 */
        RIVER("河流", null),

        /** 行军路线：箭头与行进轨迹层，默认关闭；与卫星底图可同开。 */
        ROUTE("行军路线", null),

        /** 等高线：地形晕渲层，默认关闭；无依赖，卫星底图关闭时仍可独立开启。 */
        CONTOUR("等高线", null),

        /** 卫星底图：影像基底层，默认关闭；关闭不连带关闭等高线。 */
        SATELLITE("卫星底图", null);

        companion object {
            /**
             * 按 P-07 项名逐字反查图层；查不到返回 null，由裁决层判
             * [LayerVerdict.UnknownLayer]，不兜底成默认层、不做近似匹配。
             */
            fun fromName(name: String): MapLayer? =
                entries.firstOrNull { it.displayName == name }
        }
    }

    /** 用户请求动作封闭集合：显式开启 / 显式关闭 / 切换。 */
    enum class LayerAction {
        /** 显式开启目标层。 */
        ON,

        /** 显式关闭目标层。 */
        OFF,

        /** 切换：可见则走关闭口径，不可见则走开启口径。 */
        TOGGLE,
    }

    /**
     * 一条原始开关请求。
     *
     * @param layer P-07 项名原文；未知项走未知图层态，不枚举化兜底。
     * @param action 开 / 关 / 切之一。
     */
    data class LayerRequest(val layer: String, val action: LayerAction)

    /** 当前可见图层快照；不可变，[hidden] 为派生只读口径。 */
    data class LayerState(
        /** 当前参与渲染的图层集合；关层的数据留存语义归渲染侧，本策略只裁可见性。 */
        val visible: Set<MapLayer>,
    ) {
        /** 当前不可见的图层；仅作派生口径，不代表数据被移除。 */
        val hidden: Set<MapLayer>
            get() = MapLayer.entries.toSet() - visible

        companion object {
            /** 开局默认可见：疆域 + 城池 + 河流（P-07 原文默认开三项）。 */
            val DEFAULT: LayerState = LayerState(
                visible = setOf(MapLayer.REALM, MapLayer.CITY, MapLayer.RIVER),
            )
        }
    }

    /** 留痕动作类型；每条裁决轨迹回源到原始请求下标，便于接线侧复盘判定理由。 */
    enum class TraceKind {
        /** 开启生效：目标层并入可见集合。 */
        APPLIED_ON,

        /** 关闭生效：目标层移出可见集合。 */
        APPLIED_OFF,

        /** 切换后转为可见。 */
        TOGGLED_ON,

        /** 切换后转为不可见。 */
        TOGGLED_OFF,

        /** 同动作重复项：去重保留首条，多余条目留痕。 */
        DEDUP_DUPLICATE,

        /** 因超上限被拒：目标层未并入，条目在超限结论中逐条列出。 */
        DECLINED_OVER_LIMIT,

        /** 非法重复：同层冲突 / 重复开关，整批拒绝。 */
        REJECTED_ILLEGAL,

        /** 净无变化：动作结果与当前态相同，目标层保持原状。 */
        NO_CHANGE,
    }

    /**
     * 理由链单条：原始下标 + 层名 + 动作 + 判定类型 + 一句说明。
     * 轨迹按原始请求下标升序，保证同输入两次裁决的理由链顺序一致。
     */
    data class ReasonTrace(
        /** 原始请求在批次中的下标，回源用。 */
        val index: Int,
        /** 请求层名原文（P-07 项名或未知原文）。 */
        val layer: String,
        /** 原始请求动作。 */
        val action: LayerAction,
        /** 判定类型。 */
        val kind: TraceKind,
        /** 判定说明一句，供接线侧展示与复盘。 */
        val note: String,
    )

    /** 因超上限被拒的图层；带原始下标与原因，不静默丢弃。 */
    data class DeclinedLayer(
        /** 原始请求下标。 */
        val index: Int,
        /** 被拒层名原文。 */
        val layer: String,
        /** 拒绝原因一句（含当前可见数与上限）。 */
        val reason: String,
    )

    /**
     * 裁决结果封闭族：成功与无变化之外，未知层、空集、超限、非法重复各带失败上下文；
     * 禁 null、禁静默降级、禁空白态。
     */
    sealed interface LayerVerdict {
        /** 批次生效：[next] 为新快照，[traces] 为理由链。 */
        data class Applied(
            val next: LayerState,
            val traces: List<ReasonTrace>,
        ) : LayerVerdict

        /** 净变化为零：请求结果与当前态相同，[next] 原样返回。 */
        data class NoChange(
            val next: LayerState,
            val traces: List<ReasonTrace>,
        ) : LayerVerdict

        /** 空请求集：无开关可裁，不产出状态变更。 */
        object EmptyRequest : LayerVerdict

        /** 未知图层名：项名不在六项内；不兜底、不近似匹配。 */
        data class UnknownLayer(
            val index: Int,
            val name: String,
        ) : LayerVerdict

        /** 超限：[declined] 逐条列出将被拒图层；[next] 只反映其余已生效请求。 */
        data class OverLimit(
            val next: LayerState,
            val declined: List<DeclinedLayer>,
            val traces: List<ReasonTrace>,
        ) : LayerVerdict

        /** 非法重复：同一批次内对同一图层下发冲突或重复开关；整批拒绝，状态不变。 */
        data class IllegalRepeat(
            val index: Int,
            val layer: String,
            val traces: List<ReasonTrace>,
        ) : LayerVerdict
    }

    /**
     * 裁决一批开关请求。纯函数：同输入两次结果一致；不读时钟、不碰全局状态。
     *
     * 校验顺序固定为：空集 → 未知层名 → 非法重复 → 同动作去重 → 逐条生效（含上限
     * 裁决）→ 收口归类（超限 / 无变化 / 生效）。顺序写死是为了同输入两次裁决走同一
     * 分支，保证确定性。
     *
     * @param state 当前可见快照
     * @param requests 原始请求批次，下标即留痕序号
     */
    fun evaluate(state: LayerState, requests: List<LayerRequest>): LayerVerdict {
        if (requests.isEmpty()) return LayerVerdict.EmptyRequest

        val indexed = requests.mapIndexed { i, req -> IndexedRequest(i, req) }

        requests.forEachIndexed { i, req ->
            if (MapLayer.fromName(req.layer) == null) {
                return LayerVerdict.UnknownLayer(i, req.layer)
            }
        }

        val grouped = indexed.groupBy { it.request.layer }
        grouped.forEach { (layer, entries) ->
            if (entries.size > 1 && !entries.all { it.request.action == entries.first().request.action }) {
                val traces = entries.map { entry ->
                    ReasonTrace(
                        index = entry.index,
                        layer = layer,
                        action = entry.request.action,
                        kind = TraceKind.REJECTED_ILLEGAL,
                        note = "同一批次内对同一图层重复开关，整批拒绝",
                    )
                }
                return LayerVerdict.IllegalRepeat(entries.first().index, layer, traces)
            }
        }

        val traces = mutableListOf<ReasonTrace>()
        val effective = dedup(indexed, traces)
        var visible = state.visible.toMutableSet()
        val declined = mutableListOf<DeclinedLayer>()

        effective.forEach { entry ->
            val req = entry.request
            val layer = MapLayer.fromName(req.layer)!!
            when (req.action) {
                LayerAction.ON -> applyOn(visible, layer, entry.index, req.layer, traces, declined)
                LayerAction.OFF -> applyOff(visible, layer, entry.index, req.layer, traces)
                LayerAction.TOGGLE -> applyToggle(visible, layer, entry.index, req.layer, traces, declined)
            }
        }

        traces.sortBy { it.index }
        val next = LayerState(visible.sortedBy { it.ordinal }.toSet())
        if (declined.isNotEmpty()) {
            return LayerVerdict.OverLimit(next, declined.toList(), traces.toList())
        }
        if (next.visible == state.visible) {
            return LayerVerdict.NoChange(next, traces.toList())
        }
        return LayerVerdict.Applied(next, traces.toList())
    }

    /**
     * 同动作重复项去重：同一图层同一动作只保留首条，多余条目记 [TraceKind.DEDUP_DUPLICATE]
     * 留痕；去重后的有效请求保持原始下标与顺序。
     */
    private fun dedup(
        indexed: List<IndexedRequest>,
        traces: MutableList<ReasonTrace>,
    ): List<IndexedRequest> {
        val seen = mutableSetOf<Pair<String, LayerAction>>()
        val out = mutableListOf<IndexedRequest>()
        indexed.forEach { entry ->
            val key = entry.request.layer to entry.request.action
            if (!seen.add(key)) {
                traces.add(
                    ReasonTrace(
                        index = entry.index,
                        layer = entry.request.layer,
                        action = entry.request.action,
                        kind = TraceKind.DEDUP_DUPLICATE,
                        note = "同动作重复项已去重，保留首条",
                    ),
                )
                return@forEach
            }
            out.add(entry)
        }
        return out
    }

    /** 开启口径：已可见记无变化；已达上限记超限拒绝；否则并入可见集合。 */
    private fun applyOn(
        visible: MutableSet<MapLayer>,
        layer: MapLayer,
        index: Int,
        rawName: String,
        traces: MutableList<ReasonTrace>,
        declined: MutableList<DeclinedLayer>,
    ) {
        if (layer in visible) {
            traces.add(ReasonTrace(index, rawName, LayerAction.ON, TraceKind.NO_CHANGE, "目标层已可见，保持原状"))
            return
        }
        if (visible.size >= MAX_OPEN) {
            declined.add(
                DeclinedLayer(
                    index = index,
                    layer = rawName,
                    reason = "可见数 ${visible.size} 已达上限 $MAX_OPEN，本层拒绝并入",
                ),
            )
            traces.add(
                ReasonTrace(
                    index = index,
                    layer = rawName,
                    action = LayerAction.ON,
                    kind = TraceKind.DECLINED_OVER_LIMIT,
                    note = "超上限拒绝，未并入可见集合",
                ),
            )
            return
        }
        visible.add(layer)
        traces.add(ReasonTrace(index, rawName, LayerAction.ON, TraceKind.APPLIED_ON, "开启生效"))
    }

    /** 关闭口径：不可见记无变化；否则移出可见集合，不连带关闭任何无依赖层。 */
    private fun applyOff(
        visible: MutableSet<MapLayer>,
        layer: MapLayer,
        index: Int,
        rawName: String,
        traces: MutableList<ReasonTrace>,
    ) {
        if (layer !in visible) {
            traces.add(ReasonTrace(index, rawName, LayerAction.OFF, TraceKind.NO_CHANGE, "目标层本就不可见，保持原状"))
            return
        }
        visible.remove(layer)
        traces.add(ReasonTrace(index, rawName, LayerAction.OFF, TraceKind.APPLIED_OFF, "关闭生效，不连带关闭其他层"))
    }

    /** 切换口径：可见走关闭，不可见走开启（开启侧同样受上限裁决）。 */
    private fun applyToggle(
        visible: MutableSet<MapLayer>,
        layer: MapLayer,
        index: Int,
        rawName: String,
        traces: MutableList<ReasonTrace>,
        declined: MutableList<DeclinedLayer>,
    ) {
        if (layer in visible) {
            visible.remove(layer)
            traces.add(ReasonTrace(index, rawName, LayerAction.TOGGLE, TraceKind.TOGGLED_OFF, "切换为不可见"))
            return
        }
        if (visible.size >= MAX_OPEN) {
            declined.add(
                DeclinedLayer(
                    index = index,
                    layer = rawName,
                    reason = "可见数 ${visible.size} 已达上限 $MAX_OPEN，本层拒绝并入",
                ),
            )
            traces.add(
                ReasonTrace(
                    index = index,
                    layer = rawName,
                    action = LayerAction.TOGGLE,
                    kind = TraceKind.DECLINED_OVER_LIMIT,
                    note = "超上限拒绝，切换未并入可见集合",
                ),
            )
            return
        }
        visible.add(layer)
        traces.add(ReasonTrace(index, rawName, LayerAction.TOGGLE, TraceKind.TOGGLED_ON, "切换为可见"))
    }

    /** 去重后的有效请求：保留原始下标供留痕回源。 */
    private data class IndexedRequest(val index: Int, val request: LayerRequest)
}
