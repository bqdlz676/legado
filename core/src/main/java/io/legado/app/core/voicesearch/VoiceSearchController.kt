package io.legado.app.core.voicesearch

/**
 * 语音搜索编排控制器（纯 JVM 内核，零平台依赖）。
 *
 * 职责：把入口裁决、录音状态机、失败 kill switch 串成一条可测流程。语音不可用时不弹窗循环索要权限，
 * 而是自动切到文本搜索（[TextSearchFallback]）；识别成功则把 trim 后的非空查询交给搜索。
 * 本件不持有麦克风 / 识别服务 / 网络对象，所有外部条件以入参传入，便于纯 JVM 单测穷举边界。
 */
class VoiceSearchController {

    private val machine = VoiceSearchStateMachine()

    /** 最近一次降级到文本搜索的模型；未降级为 null。 */
    var lastFallback: TextSearchFallback? = null
        private set

    /** 最近一次成功识别出的查询；无成功结果为 null。 */
    var recognizedQuery: String? = null
        private set

    /** 当前状态机阶段（只读暴露）。 */
    val state: VoiceSearchStateMachine.State
        get() = machine.state

    /**
     * 入口裁决结果：可走语音，或直接降级打开文本搜索。
     */
    sealed class EntryDecision {
        /** 前置就绪，已进入录音中，上层可启动语音采集。 */
        data class StartVoice(val state: VoiceSearchStateMachine.State) : EntryDecision()

        /** 语音不可用，自动降级文本搜索；入口不消失、可点击。 */
        data class OpenTextSearch(val fallback: TextSearchFallback) : EntryDecision()
    }

    /** 权限用途说明：触发场景 + 用途 + 拒绝后仍可用，供授权前弹窗与降级文案回源。 */
    data class PermissionPurpose(
        val scenario: String,
        val usage: String,
        val usableAfterDenial: String,
    )

    /** 搜索页麦克风入口的呈现口径：可见恒真、可点恒真，仅标降级态。 */
    data class VoiceSearchEntry(
        val visible: Boolean,
        val enabled: Boolean,
        val degraded: Boolean,
    ) {
        companion object {
            /**
             * 解析入口呈现：权限 / 服务不满足时入口仍显示、仍可点击（点击进文本搜索），
             * 只把 [degraded] 置 true；绝不因禁用麦克风而隐藏入口。
             */
            fun resolve(permission: VoiceSearchStateMachine.MicPermission, serviceAvailable: Boolean): VoiceSearchEntry {
                val blocked = permission != VoiceSearchStateMachine.MicPermission.GRANTED || !serviceAvailable
                return VoiceSearchEntry(visible = true, enabled = true, degraded = blocked)
            }
        }
    }

    /** 权限用途固定文案（触发场景 / 用途 / 拒绝后仍可用）。 */
    fun permissionPurpose(): PermissionPurpose = PermissionPurpose(
        scenario = "在搜索页点击麦克风图标，想用语音说出书名、作者或关键词",
        usage = "仅录制本次搜索的语音并转成文字填入搜索框，不留存录音、不作其他用途",
        usableAfterDenial = "即使拒绝麦克风权限，也能在文本框手动输入，搜索功能不受影响",
    )

    /**
     * 点击入口裁决：前置就绪则进录音中；否则 kill switch 自动切文本搜索并带说明。
     * @param permission 当前麦克风授权状态。
     * @param serviceAvailable 设备是否有可用语音识别服务。
     */
    fun onEntryClicked(
        permission: VoiceSearchStateMachine.MicPermission,
        serviceAvailable: Boolean,
    ): EntryDecision {
        when (val pre = machine.canStart(permission, serviceAvailable)) {
            VoiceSearchStateMachine.StartPrecondition.Ready -> {
                machine.transition(VoiceSearchStateMachine.State.RECORDING)
                return EntryDecision.StartVoice(machine.state)
            }

            is VoiceSearchStateMachine.StartPrecondition.Blocked -> {
                val fallback = fallbackForBlocked(pre.reason)
                lastFallback = fallback
                return EntryDecision.OpenTextSearch(fallback)
            }
        }
    }

    /** 录音结束提交识别：RECORDING → RECOGNIZING；非法阶段回拒绝诊断，不崩。 */
    fun submitRecording(): VoiceSearchStateMachine.TransitionResult =
        machine.transition(VoiceSearchStateMachine.State.RECOGNIZING)

    /**
     * 收到识别结果：仅识别中态收口完成态并交查询；非识别阶段回传属于乱序回调，不落成功查询，
     * 按失败分支落 FAILED 并自动切文本搜索；空结果按空音频失败，自动切文本。
     * @param raw 识别服务回传的原始文本，可为 null。
     */
    fun onRecognized(raw: String?): EntryDecision {
        val query = TextSearchFallback.sanitizeQuery(raw)
        if (query == null) {
            return fail(VoiceFailureReason.EMPTY_AUDIO, "识别结果为空或全空白")
        }
        // 收口只允许在 RECOGNIZING 态：录音中 / 未开始 / 已完成 / 已失败回传的结果不可信，
        // 不写 recognizedQuery，走失败分支落 FAILED 并产出文本搜索降级模型。
        if (machine.state != VoiceSearchStateMachine.State.RECOGNIZING) {
            return fail(VoiceFailureReason.UNKNOWN, "识别结果在非识别阶段回传，按失败降级")
        }
        machine.transition(VoiceSearchStateMachine.State.DONE)
        recognizedQuery = query
        lastFallback = null
        return EntryDecision.StartVoice(machine.state)
    }

    /** 识别失败 kill switch：落失败态并自动产出文本搜索降级模型。 */
    fun onFailure(reason: VoiceFailureReason, detail: String = ""): TextSearchFallback =
        fail(reason, detail).let { (it as EntryDecision.OpenTextSearch).fallback }

    /** 超时失败：落失败态并自动切文本。 */
    fun onTimeout(): TextSearchFallback =
        fail(VoiceFailureReason.TIMEOUT, "录音等待超时").let { (it as EntryDecision.OpenTextSearch).fallback }

    /** 空音频失败：落失败态并自动切文本，文案具体。 */
    fun onEmptyAudio(): TextSearchFallback =
        fail(VoiceFailureReason.EMPTY_AUDIO, "未采集到有效声音").let { (it as EntryDecision.OpenTextSearch).fallback }

    /** 失败收口：状态机进 FAILED，记录降级模型；重试由上层再次点击入口触发。 */
    private fun fail(reason: VoiceFailureReason, detail: String): EntryDecision {
        machine.transition(VoiceSearchStateMachine.State.FAILED)
        val fallback = TextSearchFallback.fromFailure(VoiceFailure(reason, detail))
        lastFallback = fallback
        recognizedQuery = null
        return EntryDecision.OpenTextSearch(fallback)
    }

    /** 前置被拦下时按原因造降级模型：权限两类走权限口径，其余走失败口径。 */
    private fun fallbackForBlocked(reason: VoiceSearchStateMachine.BlockReason): TextSearchFallback = when (reason) {
        VoiceSearchStateMachine.BlockReason.PERMISSION_DENIED ->
            TextSearchFallback.forPermissionDenied(permanently = false)

        VoiceSearchStateMachine.BlockReason.PERMISSION_PERMANENTLY_DENIED ->
            TextSearchFallback.forPermissionDenied(permanently = true)

        VoiceSearchStateMachine.BlockReason.NO_SERVICE ->
            TextSearchFallback.fromFailure(VoiceFailure(VoiceFailureReason.NO_SERVICE))

        VoiceSearchStateMachine.BlockReason.UNKNOWN ->
            TextSearchFallback.fromFailure(VoiceFailure(VoiceFailureReason.UNKNOWN))
    }
}
