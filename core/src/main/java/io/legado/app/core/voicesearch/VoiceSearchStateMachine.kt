package io.legado.app.core.voicesearch

/**
 * 语音搜索录音状态机（纯 JVM 内核，零 android / androidx / ui 依赖）。
 *
 * 为什么需要它：语音搜索在「点入口 → 录音 → 送识别 → 出结果 / 失败」之间有明确的阶段边界，
 * 上层 UI 只按状态渲染对应界面；状态错乱（如没录音就进识别、识别中重复录音）必须在本层被拦下，
 * 而不是抛异常打断流程。本件只做状态与迁移判定，不碰麦克风、不读时钟、不发起网络。
 *
 * 〔状态链〕未开始 [State.UNSTARTED] → 录音中 [State.RECORDING] → 识别中 [State.RECOGNIZING]
 * → 完成 [State.DONE] / 失败 [State.FAILED]；失败可重试回录音中，完成 / 失败均可复位到未开始。
 *
 * 〔非法迁移口径〕迁移不在合法表内时不抛异常，回 [TransitionResult.Rejected] 并带诊断文案，
 * 状态保持不变；调用方据诊断决定提示或复位，状态机自身不崩溃。
 *
 * 〔起录音前置〕开始录音前先核麦克风权限与识别服务可用性（[canStart]）；前置不满足时
 * 不进入录音中，回 [StartPrecondition.Blocked]，由上层降级到文本搜索。
 */
class VoiceSearchStateMachine(initial: State = State.UNSTARTED) {

    /** 录音 / 识别阶段，顺序即规格状态链。 */
    enum class State {
        /** 未开始：入口待点击，尚未占用麦克风。 */
        UNSTARTED,

        /** 录音中：正在采集语音。 */
        RECORDING,

        /** 识别中：录音已提交，等待语音转文字结果。 */
        RECOGNIZING,

        /** 完成：识别出非空查询，流程收口。 */
        DONE,

        /** 失败：录音或识别任一环失败，待降级 / 重试 / 复位。 */
        FAILED,
    }

    /** 麦克风授权状态（平台侧结果的纯 JVM 镜像，不持有任何系统对象）。 */
    enum class MicPermission {
        /** 已授权。 */
        GRANTED,

        /** 拒绝本次授权，尚未永久拒绝。 */
        DENIED,

        /** 永久拒绝（不再弹出系统授权框，需用户进设置手动打开）。 */
        PERMANENTLY_DENIED,

        /** 权限状态未知（尚未询问 / 状态读不出），按受限处理。 */
        UNKNOWN,
    }

    /** 起录音前置不满足的具体原因。 */
    enum class BlockReason {
        /** 麦克风权限被拒绝（可再次引导授权）。 */
        PERMISSION_DENIED,

        /** 麦克风权限被永久拒绝，只能去设置开启或手动输入。 */
        PERMISSION_PERMANENTLY_DENIED,

        /** 设备上没有可用的语音识别服务。 */
        NO_SERVICE,

        /** 前置状态读不出，按受限兜底。 */
        UNKNOWN,
    }

    /** 迁移结果：接受则落到目标态；拒绝则带诊断，状态不变。 */
    sealed class TransitionResult {
        /** 合法迁移：from → to 已生效。 */
        data class Accepted(val from: State, val to: State) : TransitionResult()

        /** 非法迁移：未改状态，diagnosis 说明为何不允许。 */
        data class Rejected(val from: State, val to: State, val diagnosis: String) : TransitionResult()
    }

    /** 起录音前置裁决：就绪可开录，或被某类原因拦下。 */
    sealed class StartPrecondition {
        /** 权限与服务均满足，可以进入录音中。 */
        object Ready : StartPrecondition()

        /** 被拦下：reason 为具体原因，detail 为可读诊断。 */
        data class Blocked(val reason: BlockReason, val detail: String) : StartPrecondition()
    }

    /** 当前状态，只由迁移改写。 */
    var state: State = initial
        private set

    /**
     * 合法迁移表：键为当前态，值为允许迁入的目标态。
     * UNSTARTED 只能进 RECORDING；RECORDING 可提交识别或录音失败；RECOGNIZING 可完成或失败；
     * DONE / FAILED 可复位，FAILED 可重试回 RECORDING。
     */
    private val legal: Map<State, Set<State>> = mapOf(
        State.UNSTARTED to setOf(State.RECORDING),
        State.RECORDING to setOf(State.RECOGNIZING, State.FAILED),
        State.RECOGNIZING to setOf(State.DONE, State.FAILED),
        State.DONE to setOf(State.UNSTARTED),
        State.FAILED to setOf(State.RECORDING, State.UNSTARTED),
    )

    /**
     * 尝试迁移到 [target]。
     * @return [TransitionResult.Accepted] 且状态更新；[TransitionResult.Rejected] 时状态不变、带诊断。
     */
    fun transition(target: State): TransitionResult {
        val from = state
        val allowed = legal[from].orEmpty()
        if (target !in allowed) {
            return TransitionResult.Rejected(
                from = from,
                to = target,
                diagnosis = "非法迁移：$from 不允许进入 $target（允许：${allowed.joinToString { it.name }}）",
            )
        }
        state = target
        return TransitionResult.Accepted(from = from, to = target)
    }

    /**
     * 起录音前置核查：核麦克风权限与识别服务可用性。
     * @param permission 当前麦克风授权状态。
     * @param serviceAvailable 设备是否存在可用语音识别服务。
     */
    fun canStart(permission: MicPermission, serviceAvailable: Boolean): StartPrecondition = when {
        permission == MicPermission.PERMANENTLY_DENIED -> StartPrecondition.Blocked(
            BlockReason.PERMISSION_PERMANENTLY_DENIED,
            "麦克风权限已被永久拒绝，系统不再弹出授权框，需到设置手动开启",
        )

        permission == MicPermission.DENIED || permission == MicPermission.UNKNOWN -> StartPrecondition.Blocked(
            BlockReason.PERMISSION_DENIED,
            "麦克风权限未授予，无法录音；可在弹窗中授权，或直接手动输入搜索",
        )

        !serviceAvailable -> StartPrecondition.Blocked(
            BlockReason.NO_SERVICE,
            "本机没有可用的语音识别服务，无法使用语音搜索",
        )

        else -> StartPrecondition.Ready
    }

    /** 复位到未开始（完成 / 失败后的收口）；非法态下回拒绝诊断，不抛异常。 */
    fun reset(): TransitionResult = transition(State.UNSTARTED)
}
