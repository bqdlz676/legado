package io.legado.app.core.component

/**
 * U1 组件交互契约（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。
 *
 * 〔边界口径〕与 [io.legado.app.core.host.SheetHostContract] 同一纪律：本契约只声明
 * 手势 / 业务布尔输入快照 [InteractionInput]、唯一交互态 [ComponentInteractionState]、
 * 归并规则 [resolve] 与事件许可 [eventsAllowed]；配色、透明度系数、圆角、阴影、字体、
 * 字号、间距、动效曲线一律归视觉侧，core 不持有任何外观类型，也不反向 import 平台
 * Android 包、AndroidX 包或视觉层 ui 包（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔不沉下来的视觉量〕app 侧契约枚举上登记的整体不透明度系数是纯视觉量，本契约
 * **不下沉**：core 只管状态语义与事件许可，透明度档位由视觉侧渲染时自行落透明度。
 * 本文件不出现颜色常量、尺寸单位（dp / sp），也不出现 Compose 注解。
 *
 * 〔纯净度承诺〕本契约是纯函数簇：无 IO（不读写文件 / 网络 / 偏好）、无 clock（不读
 * 系统时间 / 定时器）、无随机（不调用随机数源）、无可变全局（无 `var` 状态、无单例
 * 可变字段、无静态缓存）。同一 [InteractionInput] 多次归并必得同一结果，不依赖外部
 * 环境。
 *
 * 〔档位与切片-04 对应〕切片-04:9-10 原文列「默认 / 悬浮 / 点击 / 禁用 / 加载 / 空状态 /
 * 离线状态」：默认 → [DEFAULT]、悬浮 → [HOVERED]、点击 → [PRESSED]、禁用 → [DISABLED]、
 * 加载 → [LOADING]、空状态 → [EMPTY]、离线状态 → [OFFLINE]；契约另补选中档 [SELECTED]。
 * 对照源头：`app/src/main/java/io/legado/app/ui/components/contract/ComponentSystemContract.kt:21-49`。
 */
interface ComponentInteractionContract {

    /**
     * 组件唯一交互 / 降级态（九档，封闭枚举；不含任何视觉档位数值）。
     *
     * @param eventsAllowed 是否允许响应点击 / 手势回调；取值与 app 侧
     *   `ComponentVisualState.eventsAllowed` 逐态一致，对照表见实现报告第三节。
     */
    enum class ComponentInteractionState(
        val eventsAllowed: Boolean,
    ) {
        /** 默认态：完整不透明，允许事件。 */
        DEFAULT(true),

        /** 悬停态：指针悬停（桌面 / 触控悬停）；允许事件。 */
        HOVERED(true),

        /** 按下态：按压中（touchstart / mousedown）；允许事件。 */
        PRESSED(true),

        /** 选中态：当前被选中（标签 / Tab / 条目高亮）；允许事件。 */
        SELECTED(true),

        /** 禁用态：禁止一切事件（视觉压淡档位归视觉侧，本契约不登记系数）。 */
        DISABLED(false),

        /** 加载中：三点 / 骨架屏占位；阻止点击回调。 */
        LOADING(false),

        /** 空数据：兜底占位；允许点击回调。 */
        EMPTY(true),

        /** 离线：降级缓存 + 提示；阻止点击回调。 */
        OFFLINE(false),

        /** 错误：请求异常 / 解析失败 / 源不可用；与离线并列的独立档，阻止点击回调，由重试通道恢复。 */
        ERROR(false),
    }

    /**
     * 交互输入快照：纯数据，不可变；手势层 / 业务层写入，测试直接构造。
     *
     * 本类是「手势 / 业务布尔输入」记录，不是第二套状态枚举：唯一交互态经 [resolve]
     * 收口到 [ComponentInteractionState]；事件许可读 [eventsAllowed]，本类不另写
     * 可点布尔平行口径。
     *
     * @param hovered 指针悬停（桌面 / 触控悬停）
     * @param pressed 按压中（touchstart / mousedown）
     * @param disabled 禁用
     * @param loading 加载中（按钮三点 / 卡片骨架 / 气泡释义拉取中）
     * @param empty 空数据
     * @param offline 离线（降级缓存 + 提示）
     * @param error 请求异常 / 解析失败 / 源不可用（可重试错误档）
     * @param selected 当前被选中（标签 / Tab / 条目高亮）
     */
    data class InteractionInput(
        val hovered: Boolean = false,
        val pressed: Boolean = false,
        val disabled: Boolean = false,
        val loading: Boolean = false,
        val empty: Boolean = false,
        val offline: Boolean = false,
        val error: Boolean = false,
        val selected: Boolean = false,
    ) {
        companion object {
            /** 无任何手势 / 业务标志：归并到 [ComponentInteractionState.DEFAULT]。 */
            val Default: InteractionInput = InteractionInput()

            /** 禁用预设：归并到 [ComponentInteractionState.DISABLED]。 */
            val Disabled: InteractionInput = InteractionInput(disabled = true)

            /** 加载中预设：归并到 [ComponentInteractionState.LOADING]。 */
            val Loading: InteractionInput = InteractionInput(loading = true)

            /** 空数据预设：归并到 [ComponentInteractionState.EMPTY]。 */
            val Empty: InteractionInput = InteractionInput(empty = true)

            /** 离线预设：归并到 [ComponentInteractionState.OFFLINE]。 */
            val Offline: InteractionInput = InteractionInput(offline = true)

            /** 错误预设：归并到 [ComponentInteractionState.ERROR]。 */
            val Error: InteractionInput = InteractionInput(error = true)
        }
    }

    /**
     * 按优先级把输入快照归并到唯一交互态。
     *
     * 〔优先级，高 → 低〕禁用 > 离线 > 空 > 加载 > 选中 > 点击 > 悬浮 > 默认。（SELECTED 位已裁维持，依据与回退条件见 docs/裁决-U1-SELECTED优先级-2026-11-30.md）
     * 前四档与 app 侧 `ComponentState.kt:48-56` 的 when 链逐档一致：禁用 > 离线 >
     * 空数据 > 加载 > 点击 > 悬浮 > 默认；禁用时不响应任何手势，离线兜底缓存并提示，
     * 空数据走 EmptyState，加载中阻止点击回调（源头
     * `app/src/main/java/io/legado/app/ui/components/ComponentState.kt:20`）。
     *
     * 〔SELECTED 优先级 · 已裁：维持此位，依据与回退条件见 docs/裁决-U1-SELECTED优先级-2026-11-30.md〕仓内**曾无归并链依据**：app 侧 `resolve()` when 链
     * （`ComponentState.kt:48-56`）未列入 selected 分支；旧三布尔
     * `componentStateOf(enabled, pressed, selected)` 已删除不留兼容层
     * （`ComponentSystemContract.kt:53-57`）；`ComponentSystemContract.kt:37` 的
     * SELECTED 只是枚举声明序（排在 PRESSED 之后），不构成优先级证据。
     * **已裁：维持现值位 LOADING > SELECTED > PRESSED，不改判。** 依据：app 侧恒传
     * selected=false（死分支，位置不影响现有行为）；SELECTED 属持久交互态，低于 empty/loading
     * 内容态、高于 pressed/hovered 瞬时态；回退条件与两种候选位次见 docs/裁决-U1-SELECTED优先级-2026-11-30.md。
     *
     * @param input 手势 / 业务布尔快照；纯数据，不被本函数改写
     * @return 归并后的唯一交互态；同一输入多次调用结果相同
     */
    fun resolve(input: InteractionInput): ComponentInteractionState

    /**
     * 查询某交互态是否允许响应点击 / 手势事件。
     *
     * 取值与 app 侧 `ComponentVisualState.eventsAllowed` 逐态一致；本函数是纯查询，
     * 不产生副作用、不读外部状态。
     *
     * @param state 待查询的交互态
     * @return `true` 允许事件；`false` 禁止事件
     */
    fun eventsAllowed(state: ComponentInteractionState): Boolean

    companion object Default : ComponentInteractionContract {

        override fun resolve(input: InteractionInput): ComponentInteractionState = when {
            input.disabled -> ComponentInteractionState.DISABLED
            input.offline -> ComponentInteractionState.OFFLINE
            input.error -> ComponentInteractionState.ERROR
            input.empty -> ComponentInteractionState.EMPTY
            input.loading -> ComponentInteractionState.LOADING
            input.selected -> ComponentInteractionState.SELECTED // 已裁：维持此位，见 docs/裁决-U1-SELECTED优先级-2026-11-30.md
            input.pressed -> ComponentInteractionState.PRESSED
            input.hovered -> ComponentInteractionState.HOVERED
            else -> ComponentInteractionState.DEFAULT
        }

        override fun eventsAllowed(state: ComponentInteractionState): Boolean =
            state.eventsAllowed
    }
}
