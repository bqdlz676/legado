package io.legado.app.ui.search

/**
 * WB291 · 搜索输入防抖窗口与连续输入合并判定 · 纯状态定义（ui/search 层纯 JVM，不持有平台类型）。
 *
 * 职责边界：本件只管「输入后等待窗口内的连续输入合并为一次、窗口到期才触发、提交时立即触发
 * 并取消等待」的快照、事件与拒绝原因；不接 ViewModel / 输入框实例、不取平台时钟、不起协程、
 * 不执行实际检索（检索执行归既有 `ui.main.search` 检索栈）。
 *
 * 分域（W22）：搜索历史词条容量 / 重复置顶归 [SearchHistoryPlanner]，跨页检索排队归
 * `ui/main/bookshelf/ShelfSearchHandoff`，播放器控件可见性计时归
 * `ui/video/PlayerAutoHideJudger`，帧时预算与掉帧归 `ui/perf/FrameBudgetJudger`；
 * 本件只算「输入合并触发时机」，与上述各件不重叠。
 *
 * 六类语义边界（每条都落 sealed 拒绝态或确定序，禁 null、禁静默降级）：
 *  1. 窗口时长非正（≤ 0）→ [SearchDebounceRejectReason.NonPositiveWindow]，先于事件分支；
 *  2. 已过耗时为负 → [SearchDebounceRejectReason.NegativeElapsed]，时间轴不成立；
 *  3. 空输入（空串 / 仅空白 / 全角空格）→ [SearchDebounceRejectReason.BlankInput]，
 *     不静默夹取默认词；
 *  4. 窗口内多次输入 → 确定序：新输入覆盖待触发文本、合并计数累加、窗口基线归零重计；
 *  5. 窗口恰好到期（已过毫秒 == 窗口时长）→ 落 [SearchDebounceState.Fired]（闭区间，
 *     临界值算到期，不算仍在窗口内）；
 *  6. 提交与到期同帧 → 确定序：提交优先；先到期后提交不二次触发，先提交后到期不重发。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*`，可在普通 JVM 单测内直接构造与断言；
 * 同包类型按名引用，不跨包依赖。
 */

/**
 * 搜索输入防抖集中阈值表；魔法数只在此处出现一次，改口径只改本对象。
 */
object SearchDebouncePolicy {

    /**
     * 尾随去抖窗口时长（毫秒）：自最近一次输入起，窗口内的后续输入全部并入待触发文本，
     * 窗口到期才自然触发；提交事件不等窗口，立即触发并取消等待。
     *
     * 兜底取值理由（W21）：规格切片与既有件均无「搜索输入尾随去抖窗口」条文。仓内两处既有
     * 去抖常量语义相反、不可套用：`ui/main/search/SearchTokens.kt:122`
     * `LOAD_MORE_DEBOUNCE_MS = 200L` 是翻页冷却期内抑制后续触发的前置闸门；
     * `ui/main/TabTransitionState.kt:166` `DEBOUNCE_WINDOW_MILLIS = 250L` 是 Tab 连点
     * 抑制闸门；两者都不是「窗口内合并连续输入、到期触发最后一次」的尾随窗口。文本尾随去抖
     * 常用 300ms 一档：过短则击键未停即发请求，过长则输入感迟滞；取 300ms 兜底，B 段可按
     * 真机样本复核后回改本表。调用方可在归约入参处显式传窗口时长，本常量仅作缺省档。
     */
    const val WINDOW_MS: Long = 300L
}

/**
 * 防抖判定拒绝原因封闭集合；每条边界分支显式登记原因码与可读细节，不用 null / 默认值兜底。
 *
 * 被拒绝的事件不产生可落地的触发裁决；拒绝前状态由归约器原样保留（[SearchDebounceState.Rejected.previous]）。
 */
sealed class SearchDebounceRejectReason {

    /** 窗口时长非正（≤ 0）：等待窗口几何上不成立，前置拒绝，不进入事件分支。 */
    data class NonPositiveWindow(val detail: String) : SearchDebounceRejectReason()

    /** 已过耗时为负：时间轴不成立，整条心跳显式拒绝。 */
    data class NegativeElapsed(val detail: String) : SearchDebounceRejectReason()

    /** 计时非单调倒退：新耗时早于待触发态已留痕基线，疑似时钟回拨 / 帧漏算。 */
    data class ElapsedRegressed(val detail: String) : SearchDebounceRejectReason()

    /** 空输入：去首尾空白并折叠全角空格后无有效字符，不并入待触发文本。 */
    data class BlankInput(val detail: String) : SearchDebounceRejectReason()

    /** 无待提交输入时提交：空闲 / 已收口态上不存在可立即触发的文本，拒绝本次提交。 */
    data class SubmitWithoutPending(val detail: String) : SearchDebounceRejectReason()
}

/**
 * 防抖快照（sealed 五态）。
 *
 * 态族：空闲 [Idle]（无待触发文本）/ 等待中 [Waiting]（窗口计时运行，持有最新待触发文本与
 * 合并计数）/ 到期触发 [Fired]（窗口自然到期，本次触发即本窗口合并的最后一次输入）/
 * 提交触发 [Submitted]（提交立即触发，等待被取消）；非法输入落 [Rejected] 并携带原因码与
 * 拒绝前快照。
 */
sealed interface SearchDebounceState {

    /** 空闲：初始态 / 上一轮已收口，无待触发文本；心跳不推进计时。 */
    data object Idle : SearchDebounceState

    /**
     * 等待中：防抖窗口计时运行，窗口内新输入覆盖待触发文本并累加合并计数、基线归零重计。
     *
     * @property text 本窗口最新待触发文本（已通过空输入校验）
     * @property mergedCount 本窗口已合并的输入次数；首条为 1，窗口内每再来一次输入加 1
     * @property elapsedMs 距最近一次输入已过毫秒（落在 `[0, 窗口时长)` 内，单调不减）
     */
    data class Waiting(
        val text: String,
        val mergedCount: Int,
        val elapsedMs: Long,
    ) : SearchDebounceState

    /**
     * 到期触发：窗口自然到期，应按 [text] 发起一次检索；本状态是本轮等待的收口态，
     * 后续心跳 / 提交均不再二次触发。
     *
     * @property text 本次合并触发的最终文本（窗口内最后一次输入）
     * @property mergedCount 本窗口被合并的输入总次数
     */
    data class Fired(
        val text: String,
        val mergedCount: Int,
    ) : SearchDebounceState

    /**
     * 提交触发：提交事件在等待中到达，立即以 [text] 触发，窗口等待被取消；
     * 本轮收口后心跳 / 提交均不重发。
     *
     * @property text 提交时的待触发文本
     */
    data class Submitted(val text: String) : SearchDebounceState

    /**
     * 拒绝：本次事件未通过校验，未产生可落地的触发裁决。
     *
     * @property reason 细分拒绝原因（含可读细节）
     * @property previous 拒绝前快照；空闲态上的拒绝其 [previous] 为 [Idle]
     */
    data class Rejected(
        val reason: SearchDebounceRejectReason,
        val previous: SearchDebounceState,
    ) : SearchDebounceState
}

/**
 * 防抖迁移事件封闭集合；接线层只把输入框回调 / IME 搜索键翻译成这里的对象，
 * 迁移规则全部归 [SearchDebounceJudger]。
 */
sealed class SearchDebounceEvent {

    /**
     * 输入事件：用户键入（或粘贴）一段文本。空白文本按空输入拒绝；非空文本进入 / 续算窗口。
     *
     * @property text 本次输入的原始文本（未做繁简 / 字形容错规整，归检索规整域）
     */
    data class Type(val text: String) : SearchDebounceEvent()

    /** 帧心跳：已过毫秒由归约器第三参注入；本事件不读系统时钟。 */
    object Tick : SearchDebounceEvent()

    /** 提交事件（IME 搜索键 / 显式提交）：等待中立即触发并取消等待；无待办时拒绝。 */
    object Submit : SearchDebounceEvent()
}
