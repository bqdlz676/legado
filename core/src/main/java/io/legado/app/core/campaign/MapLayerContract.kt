package io.legado.app.core.campaign

/**
 * D17 沙盘 · 图层开关交互契约（功能侧冻结项，视觉接缝）。
 *
 * 边界口径同 [io.legado.app.core.host.ReadingHost]：本契约只声明可见图层快照
 * [LayerState]、用户输入动作 [LayerAction] 与迁移规则 [MapLayerReducer]；配色、图标、
 * 排序、开关形态、动效曲线一律归视觉侧，core 不持有任何外观类型，零 `android.*` /
 * `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔关闭语义·冻结〕图层关闭只是渲染闸门拉上：被关图层的数据（城镇 / 军队 / 路线 / 河流 /
 * 标签条目）仍完整留在数据快照里，不删、不重算、不回填；重新开启即按原数据恢复渲染。
 * 视觉侧不得在关层时把对应数据从列表里过滤掉，也不得自建第二套显隐状态——可见性只认
 * [LayerState.visible] 这一份来源。
 *
 * 〔缺口背景〕crossing 引擎侧现状无任何图层开关状态模型：`model/Enums.kt` 无图层枚举，
 * `engine/CampaignController.kt` 无可显隐图层集合；本契约把「开 / 关 / 互斥组 / 保底一层」
 * 四条迁移规则收口为纯函数，供后续壳层接线时消费。
 */
interface MapLayerContract {

    /**
     * 图层标识枚举。六项主层对齐 D17 原文图层开关清单（疆域 / 城池 / 河流 / 行军路线 /
     * 等高线 / 卫星底图，见 `docs/落文-原文/落文-原文-10-地图入口完整版.md:29`）；
     * [ARMY] / [LABEL] 为推演棋子与地名注记附加层。
     *
     * @param mutexGroup 互斥组名；非空时同组图层同时只许可见一个，开启其一自动收束其余。
     * @param backupGroup 保底组名；非空时该组至少保留一层可见，组内最后一层不可被关闭。
     */
    enum class CampaignLayer(val mutexGroup: String?, val backupGroup: String?) {
        /** 疆域多边形层（政权边界填充）。 */
        REALM(null, null),

        /** 城池 / 据点标注层。 */
        CITY(null, null),

        /** 河流水系层。 */
        RIVER(null, null),

        /** 行军路线 / 箭头层。 */
        ROUTE(null, null),

        /** 等高线晕渲基底：与卫星底图互斥，同属 base 保底组。 */
        CONTOUR("base", "base"),

        /** 卫星底图：与等高线晕渲互斥，同属 base 保底组。 */
        SATELLITE("base", "base"),

        /** 军队棋子层（推演附加层）。 */
        ARMY(null, null),

        /** 地名 / 标签注记层（附加层）。 */
        LABEL(null, null);
    }

    /**
     * 可见图层快照：不可变；[hidden] 为派生只读口径。
     *
     * @param visible 当前参与渲染的图层集合；关层的数据留存语义见文件头注释。
     */
    data class LayerState(val visible: Set<CampaignLayer>) {
        /** 当前不渲染的图层；仅作渲染闸门派生，不代表数据被移除。 */
        val hidden: Set<CampaignLayer>
            get() = CampaignLayer.entries.toSet() - visible

        companion object {
            /** 开局默认可见：疆域 + 城池 + 河流（D17 原文默认开三项，10:29）。 */
            val DEFAULT: LayerState = LayerState(
                visible = setOf(
                    CampaignLayer.REALM,
                    CampaignLayer.CITY,
                    CampaignLayer.RIVER,
                ),
            )
        }
    }

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface LayerAction {
        /** 切换某层可见性：可见→走关闭口径，不可见→走开启口径。 */
        data class Toggle(val layer: CampaignLayer) : LayerAction

        /** 显式开启某层；命中互斥组时自动收束同组其余层。 */
        data class Enable(val layer: CampaignLayer) : LayerAction

        /** 显式关闭某层；命中保底规则时迁移器拒绝，状态不变。 */
        data class Disable(val layer: CampaignLayer) : LayerAction

        /** 复位到开局默认可见集合。 */
        data object Reset : LayerAction
    }

    /** 迁移规则口径（供单测 / 视觉侧对照，规则常量单一来源）。 */
    object Contract {
        /**
         * 某层当前是否可被关闭。
         *
         * 保底规则：保底组内仅剩它一层时不可关——拒绝动作而不是把状态留成空组，
         * 避免基底全灭出现无图层可渲染的空白沙盘。
         */
        fun canDisable(state: LayerState, layer: CampaignLayer): Boolean {
            val group = layer.backupGroup ?: return true
            val groupVisible = state.visible.filter { it.backupGroup == group }
            return groupVisible.size > 1
        }
    }
}

/**
 * 图层开关纯函数迁移器（归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 为什么归 core：开关迁移是零平台依赖的纯 JVM 规则，可在纯 JVM 下单测；视觉侧只发动作、
 * 不改状态，规则全部收口在这里。
 *
 * 〔写法口径·勿回退〕本 object 实现 [MapLayerContract]，但 Kotlin **不把接口内嵌套类型
 * 带进实现体作用域**：裸写 LayerState / LayerAction、或用 typealias 走 `别名.X` 都会
 * Unresolved（CI 两次实红先例见 `core/src/main/java/io/legado/app/core/host/ReadingHost.kt:68-71`）。
 * 故实现体内一律用全限定名 [MapLayerContract.LayerState] / [MapLayerContract.LayerAction.X]，
 * 唯一正确写法。
 */
object MapLayerReducer : MapLayerContract {

    fun reduce(
        state: MapLayerContract.LayerState,
        action: MapLayerContract.LayerAction,
    ): MapLayerContract.LayerState = when (action) {
        is MapLayerContract.LayerAction.Enable -> enable(state, action.layer)

        is MapLayerContract.LayerAction.Disable -> disable(state, action.layer)

        is MapLayerContract.LayerAction.Toggle ->
            if (action.layer in state.visible) disable(state, action.layer)
            else enable(state, action.layer)

        MapLayerContract.LayerAction.Reset -> MapLayerContract.LayerState.DEFAULT
    }

    /** 开启：互斥组内先收束同组其余可见层，再并入目标层。 */
    private fun enable(
        state: MapLayerContract.LayerState,
        layer: MapLayerContract.CampaignLayer,
    ): MapLayerContract.LayerState {
        val siblings = layer.mutexGroup?.let { group ->
            state.visible.filter { it.mutexGroup == group && it != layer }
        } ?: emptyList()
        val next = (state.visible - siblings.toSet()) + layer
        return MapLayerContract.LayerState(next)
    }

    /** 关闭：保底规则拒绝时原样返回；否则移出可见集合（数据不动）。 */
    private fun disable(
        state: MapLayerContract.LayerState,
        layer: MapLayerContract.CampaignLayer,
    ): MapLayerContract.LayerState {
        if (!MapLayerContract.Contract.canDisable(state, layer)) return state
        return MapLayerContract.LayerState(state.visible - layer)
    }
}
