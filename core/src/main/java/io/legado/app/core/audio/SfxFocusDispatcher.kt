package io.legado.app.core.audio

import io.legado.app.core.audio.SfxPriorityPolicy.LowerPriorityStrategy
import io.legado.app.core.audio.SfxPriorityPolicy.Occupant
import io.legado.app.core.audio.SfxPriorityPolicy.SfxRequest
import io.legado.app.core.audio.SfxPriorityPolicy.SfxVerdict
import io.legado.app.core.port.AudioFocusPort
import io.legado.app.core.port.FocusResult
import io.legado.app.core.port.FocusStrategy

/**
 * 音效裁决 → 音频焦点端口接线器（纯 JVM，零平台依赖）。
 *
 * 为什么存在：[SfxPriorityPolicy] 只出封闭裁决结论，不直绑平台焦点能力；本件是缺口清单
 * 里「AudioFocusPort 已落地但未被本件注入」的那条接缝——把裁决逐分支翻译成端口调用，
 * 端口实现可换：测试侧装配 `RecordingAudioFocus` 录音桩核对调用序，生产侧装配 app 层
 * Android 适配器（`app/audio/AndroidAudioFocusPort.kt`）。
 *
 * 职责边界：
 * - 不做优先级裁决（归内核）；不发声、不读系统音量、不读时钟；
 * - 只表达「胜方申请焦点 / 被打断方让出焦点」两类焦点动作；排队意图归上层播放队列持有，
 *   本件不为排队单独触达焦点端口；
 * - 非播放 / 打断分支（排队、策略丢弃、同类丢弃、静音抑制、未知类别、入参非法、超并发）
 *   一律不调端口，不造空焦点动作。
 *
 * 纯度闸：本件不 import `android.*` / `io.legado.app.ui.*`；同输入两次派发产生的端口
 * 调用序列一致（确定性），可在纯 JVM 单测里用录音桩逐序断言。
 */
class SfxFocusDispatcher(
    private val focus: AudioFocusPort,
    /**
     * 胜方申请焦点时登记的「被抢占降级策略」；短音效瞬时播完，默认被抢占即暂停续口径。
     * 策略位只随申请登记，不参与优先级裁决。
     */
    private val winnerStrategy: FocusStrategy = FocusStrategy.PAUSE,
) {

    /** 本轮成功申请到焦点的持有者；仅记录 Granted / AlreadyHeld，供播完收口判断能否归还。 */
    private var activeHolder: String? = null

    /**
     * 裁决一路新音效请求，并把结论派发至焦点端口；原样回传裁决结果供上层留痕 / 播放入口核对。
     *
     * @param request 待裁决请求
     * @param occupants 当前占用播放槽的既有音效，按调用方给定顺序传入
     * @param muted 全局静音位；为 true 时一律抑制，不再看类别 / 时长 / 占用
     * @param lowerStrategy 低优先级遇高占用时的处置策略位
     */
    fun admit(
        request: SfxRequest,
        occupants: List<Occupant>,
        muted: Boolean,
        lowerStrategy: LowerPriorityStrategy,
    ): SfxVerdict {
        val verdict = SfxPriorityPolicy.decide(request, occupants, muted, lowerStrategy)
        dispatch(verdict)
        return verdict
    }

    /**
     * 逐裁决分支派发焦点动作。封闭族九型穷尽：播放 / 打断走焦点动作，其余七型一律空操作，
     * 不向端口抛异常、不补默认焦点行为。
     */
    fun dispatch(verdict: SfxVerdict) {
        when (verdict) {
            // 空闲可播：胜方直接申请焦点；成功登记持有者供播完归还。
            is SfxVerdict.Play -> {
                val result = focus.request(verdict.request.id, winnerStrategy)
                if (result is FocusResult.Granted || result is FocusResult.AlreadyHeld) {
                    activeHolder = verdict.request.id
                }
            }

            // 打断态：先逐个让出被打断的既有占用，再由胜方申请焦点；让出顺序与裁决带出的
            // interrupted 清单一致，不重排。
            is SfxVerdict.Interrupt -> {
                verdict.interrupted.forEach { focus.release(it.occupantId) }
                val result = focus.request(verdict.request.id, winnerStrategy)
                if (result is FocusResult.Granted || result is FocusResult.AlreadyHeld) {
                    activeHolder = verdict.request.id
                }
            }

            // 排队 / 各拒绝 / 抑制 / 边界态：焦点端口不触达。
            is SfxVerdict.Queued,
            is SfxVerdict.DroppedByStrategy,
            is SfxVerdict.DropSameCategory,
            is SfxVerdict.Suppressed,
            is SfxVerdict.UnknownCategory,
            is SfxVerdict.InvalidArgument,
            is SfxVerdict.OverConcurrent -> Unit
        }
    }

    /**
     * 一帧播放结束归还焦点。仅当本件曾成功申请到 [holder] 才向下释放；未成功申请
     * （系统拒批 / 从未 request）不落 release，避免误占他人焦点。端口侧未持有同样
     * 落 [FocusResult.Rejected] 双保险。
     */
    fun release(holder: String): FocusResult {
        if (activeHolder != holder) {
            return FocusResult.Rejected(holder, "未成功申请焦点，不归还")
        }
        activeHolder = null
        return focus.release(holder)
    }
}
