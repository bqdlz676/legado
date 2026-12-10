package io.legado.app.ui.dict

/**
 * 查词输入防抖窗口与连续输入合并判定 · 纯状态定义（ui/dict 层纯 JVM，不持有平台类型）。
 *
 * 职责边界：本件只管「输入后等待窗口内的连续输入合并为一次、窗口到期才触发、提交时
 * 立即触发并取消等待」的快照、事件与拒绝原因；不接 ViewModel / 输入框实例、不取平台
 * 时钟、不起协程、不执行实际取词（取词执行归 [DictLookupReducer] 查词链路）。
 *
 * 分域（W22）：搜索书架浮层的翻页去抖归 `ui.main.search` 分页编排器；本件只算词典弹窗
 * 「输入合并触发时机」，不与翻页冷却闸门混用两套口径。
 *
 * 六类语义边界（每条都落 sealed 拒绝态或确定序，禁 null、禁静默降级）：
 *  1. 窗口时长非正（≤ 0）→ [DictDebounceRejectReason.NonPositiveWindow]，先于事件分支；
 *  2. 已过耗时为负 → [DictDebounceRejectReason.NegativeElapsed]，时间轴不成立；
 *  3. 空输入（空串 / 仅空白 / 全角空格）→ [DictDebounceRejectReason.BlankInput]，
 *     不静默夹取默认词；
 *  4. 窗口内多次输入 → 确定序：新输入覆盖待触发文本、合并计数累加、窗口基线归零重计；
 *  5. 窗口恰好到期（已过毫秒 == 窗口时长）→ 落 [DictDebounceState.Fired]（闭区间，
 *     临界值算到期，不算仍在窗口内）；
 *  6. 提交与到期同帧 → 确定序：提交优先；先到期后提交不二次触发，先提交后到期不重发。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*`，可在普通 JVM 单测内直接构造与断言。
 */

/**
 * 防抖集中阈值表；魔法数只在此处出现一次，改口径只改本对象。
 */
object DictDebouncePolicy {

    /**
     * 尾随去抖窗口时长（毫秒）：自最近一次输入起，窗口内的后续输入全部并入待触发文本，
     * 窗口到期才自然触发；提交事件不等窗口，立即触发并取消等待。
     *
     * 兜底取值理由（W21）：规格切片与既有件均无「词典输入尾随去抖窗口」条文。取 300ms
     * 一档：过短则击键未停即发请求，过长则输入感迟滞；B 段可按真机样本复核后回改本表。
     * 调用方可在归约入参处显式传窗口时长，本常量仅作缺省档。
     */
    const val WINDOW_MS: Long = 300L
}

/**
 * 防抖判定拒绝原因封闭集合；每条边界分支显式登记原因码与可读细节，不用 null / 默认值兜底。
 *
 * 被拒绝的事件不产生可落地的触发裁决；拒绝前状态由归约器原样保留
 * （[DictDebounceState.Rejected.previous]）。
 */
sealed class DictDebounceRejectReason {

    /** 窗口时长非正（≤ 0）：等待窗口几何上不成立，前置拒绝，不进入事件分支。 */
    data class NonPositiveWindow(val detail: String) : DictDebounceRejectReason()

    /** 已过耗时为负：时间轴不成立，整条心跳显式拒绝。 */
    data class NegativeElapsed(val detail: String) : DictDebounceRejectReason()

    /** 计时非单调倒退：新耗时早于待触发态已留痕基线，疑似时钟回拨 / 帧漏算。 */
    data class ElapsedRegressed(val detail: String) : DictDebounceRejectReason()

    /** 空输入：去首尾空白并折叠全角空格后无有效字符，不并入待触发文本。 */
    data class BlankInput(val detail: String) : DictDebounceRejectReason()

    /** 无待提交输入时提交：空闲 / 已收口态上不存在可立即触发的文本，拒绝本次提交。 */
    data class SubmitWithoutPending(val detail: String) : DictDebounceRejectReason()
}

/**
 * 防抖快照（sealed 五态）。
 *
 * 态族：空闲 [Idle]（无待触发文本）/ 等待中 [Waiting]（窗口计时运行，持有最新待触发
 * 文本与合并计数）/ 到期触发 [Fired]（窗口自然到期，本次触发即本窗口合并的最后一次
 * 输入）/ 提交触发 [Submitted]（提交立即触发，等待被取消）；非法输入落 [Rejected]
 * 并携带原因码与拒绝前快照。
 */
sealed interface DictDebounceState {

    /** 空闲：初始态 / 上一轮已收口，无待触发文本；心跳不推进计时。 */
    data object Idle : DictDebounceState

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
    ) : DictDebounceState

    /**
     * 到期触发：窗口自然到期，应按 [text] 发起一次取词；本状态是本轮等待的收口态，
     * 后续心跳 / 提交均不再二次触发。
     *
     * @property text 本次合并触发的最终文本（窗口内最后一次输入）
     * @property mergedCount 本窗口被合并的输入总次数
     */
    data class Fired(
        val text: String,
        val mergedCount: Int,
    ) : DictDebounceState

    /**
     * 提交触发：提交事件在等待中到达，立即以 [text] 触发，窗口等待被取消；
     * 本轮收口后心跳 / 提交均不重发。
     *
     * @property text 提交时的待触发文本
     */
    data class Submitted(val text: String) : DictDebounceState

    /**
     * 拒绝：本次事件未通过校验，未产生可落地的触发裁决。
     *
     * @property reason 细分拒绝原因（含可读细节）
     * @property previous 拒绝前快照；空闲态上的拒绝其 [previous] 为 [Idle]
     */
    data class Rejected(
        val reason: DictDebounceRejectReason,
        val previous: DictDebounceState,
    ) : DictDebounceState
}

/**
 * 防抖迁移事件封闭集合；接线层只把输入框回调 / IME 搜索键翻译成这里的对象，
 * 迁移规则全部归 [DictDebounceMachine]。
 */
sealed class DictDebounceEvent {

    /**
     * 输入事件：用户键入（或粘贴）一段文本。空白文本按空输入拒绝；非空文本进入 / 续算窗口。
     *
     * @property text 本次输入的原始文本（未做繁简 / 字形容错规整，归检索规整域）
     */
    data class Type(val text: String) : DictDebounceEvent()

    /** 帧心跳：已过毫秒由归约器第三参注入；本事件不读系统时钟。 */
    object Tick : DictDebounceEvent()

    /** 提交事件（IME 搜索键 / 显式提交）：等待中立即触发并取消等待；无待办时拒绝。 */
    object Submit : DictDebounceEvent()
}
