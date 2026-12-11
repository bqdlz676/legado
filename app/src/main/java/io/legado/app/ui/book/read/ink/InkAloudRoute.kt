package io.legado.app.ui.book.read.ink

/**
 * 朗读路由（D1 三态挂进正文页 / D2 与翻页气泡脚注互斥 / D3 高亮跟随接线）。
 *
 * 职责边界：
 *  - **只做编排**：三态迁移与互斥裁决归 [InkAloudCore]；服务起停、面板显隐真值仍归
 *    `InkReadController` 与既有 `ReadAloud` / `BaseReadAloudService` 通道，本件不存第二份
 *    服务运行态、不直接碰 Service 生命周期；
 *  - 端口 [InkAloudPort] 由装配层（`InkReaderBook`）把控制器与 `ReadAloud` 能力灌进来，
 *    本件不持 Activity / View / Context，普通 JVM 单测可用假端口构造。
 *
 * 链路对应：
 *  1. **正文页入口**：底栏「朗读」按钮（`InkBottomBar.kt:87`）→ [onToggle]；首点起服务，
 *     朗读中再点暂停，暂停后再点续播（三态切换，对齐旧面 `ReadBookActivity.playParagraph`）；
 *  2. **在场互斥**：气泡打开（`onBubbleOpened`）/ 脚注面板打开（`onFootnoteOpened`）→
 *     朗读中互斥暂停；翻页事件（`onPageTurn`）跟随不打断，裁决见核心表；
 *  3. **章切换收口**：章 / 页稳定后 [onChapterSettled] 先收旧章会话标签，再读端口服务真相
 *     对齐（`reconcile`），不主动起 / 停服务；
 *  4. **高亮跟随**：[currentSnapshot] / [spansForLine] / [shouldHighlight] 透传既有
 *     `InkAloudHighlightCore` 与 `InkAloudSnapshotAdapter`，不新造 TTS 会话、不另起播放通道。
 *
 * 未闭合项（见桶内 `未闭合.md`）：壳侧三态标签与服务真相的一致性目前只在章 / 页稳定后
 * 对齐；服务被外部（媒体键 / 系统）直接停掉时，下一次事件才会回贴到 Idle。
 */
class InkAloudRoute(private val port: InkAloudPort) {

    private val core = InkAloudCore()

    init {
        // 挂载即与服务真相对齐：服务已被外部（媒体键 / 通知栏 / 系统恢复）起停时，壳侧标签不滞后。
        reconcile()
    }

    /** 壳侧可见三态（Idle / Reading / Paused）；只读，真值在核心状态机。 */
    val state: AloudState get() = core.state

    /**
     * 底栏「朗读」入口：真三态切换（先对齐服务真相，再按当前态分流）。
     *
     * Idle → 起服务（Start）；Reading → 暂停（Pause）；Paused → 续播（Resume）。
     * 三条分支都由核心裁决表给出动作，路由不自己造动作；服务未就绪时端口动作由端口侧
     * 自身幂等吞掉，路由不崩、不抛异常。
     */
    fun onToggle() {
        reconcile()
        val decision = when (core.state) {
            AloudState.Idle -> core.submit(AloudEvent.Start)
            AloudState.Reading -> core.submit(AloudEvent.Pause)
            AloudState.Paused -> core.submit(AloudEvent.Start)
        }
        port.dispatch(decision.action)
    }

    /** 显式停止朗读（离场 / 收口兜底）；任何态回到 Idle。 */
    fun onStop() {
        val decision = core.submit(AloudEvent.Stop)
        port.dispatch(decision.action)
    }

    /** 翻页事件：朗读跟随当前页，不打断；核心裁决保持 Reading。 */
    fun onPageTurn() {
        core.submit(AloudEvent.PageTurn)
    }

    /**
     * 气泡打开：朗读在场时互斥暂停（气泡与朗读不同时在场）。
     *
     * Idle / Paused 不发动作；Reading 裁决为 Paused + Pause，端口下发暂停。
     */
    fun onBubbleOpened() {
        val decision = core.submit(AloudEvent.BubbleOpen)
        port.dispatch(decision.action)
    }

    /**
     * 脚注面板打开：朗读在场时互斥暂停（脚注面板与朗读不同时在场）。
     *
     * 口径与 [onBubbleOpened] 同源；面板关闭不自动恢复朗读，由读者再点入口续播。
     */
    fun onFootnoteOpened() {
        val decision = core.submit(AloudEvent.FootnoteOpen)
        port.dispatch(decision.action)
    }

    /**
     * 章 / 页稳定后收口：旧章朗读会话不随章携带，再与服务真相对齐。
     *
     * 章切换事件只清壳侧标签（核心裁决动作 None）；服务是否仍在跑由 [reconcile] 读端口
     * 快照回贴，路由不在此主动停服务。
     */
    fun onChapterSettled() {
        core.submit(AloudEvent.ChapterSwitch)
        reconcile()
    }

    /**
     * 与服务真相对齐：只快照壳侧三态标签，不主动起 / 停服务。
     *
     * 口径：服务在跑且未暂停 → Reading；服务在跑但暂停 → Paused；否则 → Idle。
     */
    fun reconcile() {
        val next = when {
            port.isAloudRunning() && !port.isAloudPaused() -> AloudState.Reading
            port.isAloudRunning() -> AloudState.Paused
            else -> AloudState.Idle
        }
        core.snapTo(next)
    }

    /**
     * 当前朗读高亮快照（D3 跟随）：透传既有适配器读 `BaseReadAloudService` 静态状态，
     * 不启动 / 停止服务，不改写运行态。
     */
    fun currentSnapshot(): AloudSnapshot = InkAloudSnapshotAdapter.current()

    /**
     * 行内高亮区间（D3 跟随）：透传 `InkAloudHighlightCore.spanForLine`，
     * 按当前快照章偏移点亮该行后续列；非播放态返回 null。
     */
    fun spansForLine(lineIndex: Int, lineText: String, lineChapterStart: Int): AloudSpan? =
        InkAloudHighlightCore.spanForLine(
            snapshot = currentSnapshot(),
            lineIndex = lineIndex,
            lineText = lineText,
            lineChapterStart = lineChapterStart,
        )

    /**
     * 段落高亮是否应回灌（D3 跟随）：播放态且章序号 / 章 url / 段 itemId 与当前阅读上下文一致。
     */
    fun shouldHighlight(chapterIndex: Int, chapterUrl: String, itemId: String): Boolean =
        InkAloudHighlightCore.shouldHighlight(
            snapshot = currentSnapshot(),
            chapterIndex = chapterIndex,
            chapterUrl = chapterUrl,
            itemId = itemId,
        )

    private fun InkAloudPort.dispatch(action: AloudAction) {
        when (action) {
            AloudAction.None -> Unit
            AloudAction.Start -> startAloud()
            AloudAction.Pause -> pauseAloud()
            AloudAction.Resume -> resumeAloud()
            AloudAction.Stop -> stopAloud()
        }
    }
}

/**
 * 朗读路由端口：服务起停动作与面板可见性由装配层灌入。
 *
 * 约定：所有读方法必须回源唯一状态源（`ReadAloud` / `BaseReadAloudService` /
 * `InkReadController` 气泡与脚注态），端口实现侧不缓存、不改写引擎口径。
 */
interface InkAloudPort {

    /** 起朗读服务（→ `ReadAloud.play(context)`）。 */
    fun startAloud()

    /** 暂停朗读服务（→ `ReadAloud.pause(context)`）。 */
    fun pauseAloud()

    /** 续播朗读服务（→ `ReadAloud.resume(context)`）。 */
    fun resumeAloud()

    /** 停止朗读服务（→ `ReadAloud.stop(context)`）。 */
    fun stopAloud()

    /** 服务是否在跑（→ `BaseReadAloudService.isRun`）。 */
    fun isAloudRunning(): Boolean

    /** 服务是否处于暂停态（→ `BaseReadAloudService.pause`）。 */
    fun isAloudPaused(): Boolean

    /** 气泡是否在场（→ `controller.bubbleContent != null`）。 */
    fun bubbleVisible(): Boolean

    /** 脚注面板是否在场（→ `controller.footnoteState.state is FootnoteState.Opened`）。 */
    fun footnoteVisible(): Boolean
}
