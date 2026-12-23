package io.legado.app.ui.book.read.ink

/**
 * 朗读三态纯 JVM 状态机（对账 D1–D3；§4.2「图片 / 链接 / 脚注 / 朗读」行）。
 *
 * 断点回源（2026-12-10，`origin/bc-1210`，摸底证据）：
 *  - 回调槽 `InkReadController.onReadAloudToggle`（`InkReadController.kt:196`）由宿主 Activity
 *    灌入（`InkReadActivity.kt:289-290`）；控制器侧在返回键（`InkReadController.kt:679-680`）
 *    与 `PageCommand.ToggleReadAloud` 分发（`InkReadController.kt:779-780`）两条路径回调，
 *    摘挂复位在 `:814`；
 *  - 底栏「朗读」按钮（`InkBottomBar.kt:87`）经壳 / 书两层透传（`InkReaderShell.kt:186`、
 *    `InkReaderBook.kt:78`），入口实现在 `InkReadActivity.kt:379`：只直调 `ReadAloud.play`，
 *    **不走切换槽、无暂停 / 停止分支**；
 *  - 朗读高亮投影件 `InkAloudHighlightCore` / `InkAloudSnapshotAdapter`（`InkAloudHighlight.kt`）
 *    main 内 **0 消费方**（Shell / Book / 底栏 / 气泡 / 汇总面板 / 文字面均未引用）。
 *
 * 本件只做**三态迁移与互斥裁决**：不持有 TTS / Service / Context / View，普通 JVM 单测可构造；
 * 服务起停动作由端口（[InkAloudRoute] 侧）下发，本件不发任何系统调用。
 *
 * 裁决口径（下表即判据，单测逐条对齐）：
 *
 * | 事件 | Idle 未启动 | Reading 朗读中 | Paused 已暂停 |
 * |---|---|---|---|
 * | 起 [AloudEvent.Start] | → Reading，动作 Start | 幂等，不叠加，动作 None | → Reading，动作 Resume |
 * | 停 [AloudEvent.Stop] | 幂等，动作 None | → Idle，动作 Stop | → Idle，动作 Stop |
 * | 暂停 [AloudEvent.Pause] | 幂等，动作 None | → Paused，动作 Pause | 幂等，动作 None |
 * | 翻页 [AloudEvent.PageTurn] | 保持 Idle | **保持 Reading（跟随翻页，不打断）** | 保持 Paused |
 * | 气泡打开 [AloudEvent.BubbleOpen] | 保持 Idle | → Paused，动作 Pause（在场互斥） | 保持 Paused |
 * | 脚注面板打开 [AloudEvent.FootnoteOpen] | 保持 Idle | → Paused，动作 Pause（在场互斥） | 保持 Paused |
 * | 章切换 [AloudEvent.ChapterSwitch] | 保持 Idle | 收口 → Idle，动作 None | 收口 → Idle，动作 None |
 *
 * 互斥边界：气泡 / 脚注面板属于叠加层，朗读在场时打开叠加层即互斥暂停；翻页是朗读的自然
 * 推进（对齐旧面 `ReadBookActivity` TTS 跟随阅读进度，`ReadAloud` 不随手动翻页打断）。
 * 章切换只做旧章会话收口（清壳侧标签），**不主动停服务**；与服务真相的对齐由路由读端口
 * 快照完成，见 [InkAloudRoute.reconcile]。
 */
class InkAloudCore(initial: AloudState = AloudState.Idle) {

    /** 当前壳侧可见态；唯一真值在本状态机，路由不另存第二份三态。 */
    var state: AloudState = initial
        private set

    /**
     * 提交一个朗读事件，返回裁决（下一态 + 应下发的端口动作），并把内部态迁移到裁决结果。
     *
     * @return [AloudDecision]：`action` 为 [AloudAction.None] 时路由不下发任何服务动作。
     */
    fun submit(event: AloudEvent): AloudDecision {
        val decision = adjudicate(state, event)
        state = decision.state
        return decision
    }

    /**
     * 纯裁决：给定当前态与事件，算出下一态与端口动作；不改调用方状态。
     *
     * 与 [submit] 同一套口径，抽出静态方法便于表驱动单测与复用。
     */
    fun adjudicate(state: AloudState, event: AloudEvent): AloudDecision = when (event) {
        AloudEvent.Start -> when (state) {
            AloudState.Idle -> AloudDecision(AloudState.Reading, AloudAction.Start)
            AloudState.Reading -> AloudDecision(AloudState.Reading, AloudAction.None)
            AloudState.Paused -> AloudDecision(AloudState.Reading, AloudAction.Resume)
        }

        AloudEvent.Stop -> when (state) {
            AloudState.Idle -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Reading -> AloudDecision(AloudState.Idle, AloudAction.Stop)
            AloudState.Paused -> AloudDecision(AloudState.Idle, AloudAction.Stop)
        }

        AloudEvent.Pause -> when (state) {
            AloudState.Idle -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Reading -> AloudDecision(AloudState.Paused, AloudAction.Pause)
            AloudState.Paused -> AloudDecision(AloudState.Paused, AloudAction.None)
        }

        AloudEvent.PageTurn -> AloudDecision(state, AloudAction.None)

        AloudEvent.BubbleOpen -> when (state) {
            AloudState.Reading -> AloudDecision(AloudState.Paused, AloudAction.Pause)
            AloudState.Idle -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Paused -> AloudDecision(AloudState.Paused, AloudAction.None)
        }

        AloudEvent.FootnoteOpen -> when (state) {
            AloudState.Reading -> AloudDecision(AloudState.Paused, AloudAction.Pause)
            AloudState.Idle -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Paused -> AloudDecision(AloudState.Paused, AloudAction.None)
        }

        AloudEvent.ChapterSwitch -> when (state) {
            AloudState.Idle -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Reading -> AloudDecision(AloudState.Idle, AloudAction.None)
            AloudState.Paused -> AloudDecision(AloudState.Idle, AloudAction.None)
        }
    }

    /**
     * 与服务真相对齐后直接快照到目标态（章 / 页稳定后的收口用）。
     *
     * 只改壳侧标签，不经过事件裁决、不下发起 / 停动作；路由 [InkAloudRoute.reconcile]
     * 先读端口服务真相再调本方法。
     */
    fun snapTo(next: AloudState) {
        state = next
    }
}

/** 朗读三态：未启动 / 朗读中 / 已暂停。 */
enum class AloudState {
    /** 未启动：服务未在跑，无朗读会话。 */
    Idle,

    /** 朗读中：服务在跑且未暂停。 */
    Reading,

    /** 已暂停：服务在跑但处于暂停态，可续播。 */
    Paused,
}

/** 朗读事件：起 / 停 / 暂停 / 翻页 / 气泡打开 / 脚注面板打开 / 章切换。 */
enum class AloudEvent {
    /** 起朗读（底栏入口首点；暂停后再点为续播）。 */
    Start,

    /** 停朗读（收摊，回到未启动）。 */
    Stop,

    /** 暂停朗读。 */
    Pause,

    /** 翻页（手动翻页 / 自动跟随翻页同一事件）。 */
    PageTurn,

    /** 气泡打开（点字详情气泡在场）。 */
    BubbleOpen,

    /** 脚注面板打开（脚注浮层在场）。 */
    FootnoteOpen,

    /** 章切换（跨章跳转 / 章稳定后的收口事件）。 */
    ChapterSwitch,
}

/** 裁决应下发的端口动作：无 / 起 / 暂停 / 续播 / 停。 */
enum class AloudAction {
    /** 不下发动作（幂等 / 保持态）。 */
    None,

    /** 起朗读服务（→ `ReadAloud.play`）。 */
    Start,

    /** 暂停朗读服务（→ `ReadAloud.pause`）。 */
    Pause,

    /** 续播朗读服务（→ `ReadAloud.resume`）。 */
    Resume,

    /** 停止朗读服务（→ `ReadAloud.stop`）。 */
    Stop,
}

/** 裁决结果：下一态 + 端口动作。 */
data class AloudDecision(
    val state: AloudState,
    val action: AloudAction,
)
