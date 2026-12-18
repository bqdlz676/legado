package io.legado.app.ui.map.crossing.engine

import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxRingerMode

/**
 * 触感反馈单（卡 13 / P2-13）纯 JVM 辅助件：事件 → 触感类型映射 ＋ 三态 / 铃态闸门决策。
 *
 * 分层边界（卡 13「平台调用与纯函数分离」）：
 * - 本文件只下沉纯函数：闸门放行判定、四类事件到触感类型枚举的映射、终局去重状态。
 * - 平台分发（`performHapticFeedback` / `Vibrator` / `VibratorManager`、常数选择、设备强度、
 *   版本兼容）不进本文件：不引用 `android.view.View`、不 new `Vibrator`、不持 Context；
 *   壳层拿到 [HapticKind] 后经注入回调或 View 级 API 自行分发。
 * - 不读第二套触感偏好：闸门只对齐既有音效三态 [SfxMode]，本层不新增触感开关 / 偏好表。
 *
 * 待拍板口径（回源结论第 3 条 / 卡 13 边界）：铃态 VIBRATE 下触感是否作为替代反馈放行，
 * 规格无据、manifest 未声明 `VIBRATE` 权限。本单默认从严：非 NORMAL 铃态不放行；改点单点
 * 收敛在 [HapticGate.ALLOW_HAPTIC_IN_NON_NORMAL_RINGER]，后续拍板只改这一处，不扩散到调用点。
 */

/** 四类推演触感事件，与卡 13 验收锚点一一对应。 */
enum class HapticEvent {
    /** 交战：接敌 / 攻坚，重触。 */
    ENGAGE,

    /** 溃散：单军士气崩盘出局，轻触。 */
    ROUT,

    /** 存档成功：跟 `saveBranch` 成功回执；失败路径不出事件。 */
    SAVE_OK,

    /** 终局：战局转入非 ONGOING 态；只在进入终局时落一次，不随帧循环重复。 */
    FINALE,
}

/**
 * 触感类型档位。强度 / 平台常数由分发层按档位收敛，本枚举不持有任何 Android 常数。
 */
enum class HapticKind {
    /** 交战重触：高强度重击。 */
    COMBAT_HEAVY,

    /** 溃散轻触：低烈度短促反馈。 */
    LOSS_ROUT,

    /** 存档成功：轻确认触感。 */
    SAVE_OK,

    /** 终局：终局定格反馈。 */
    FINALE,
}

/**
 * 纯函数决策层：事件映射 ＋ 闸门判定。不持有会话状态，可离线单测。
 */
object HapticCues {

    /**
     * 事件 → 触感类型映射（纯函数）。四类事件一一对应；入参为枚举全量，不出现 null 分支。
     */
    fun resolveHapticEvent(event: HapticEvent): HapticKind = when (event) {
        HapticEvent.ENGAGE -> HapticKind.COMBAT_HEAVY
        HapticEvent.ROUT -> HapticKind.LOSS_ROUT
        HapticEvent.SAVE_OK -> HapticKind.SAVE_OK
        HapticEvent.FINALE -> HapticKind.FINALE
    }

    /**
     * 三态 ＋ 铃态闸门（纯函数，不触达偏好 / 音频硬件）。
     *
     * 口径：
     * - [SfxMode.MUTED]（已静音）拦截，不触感；
     * - [SfxMode.ALL] / [SfxMode.SFX_ONLY] 进入铃态判定；
     * - 铃态 [SfxRingerMode.NORMAL] 放行；SILENT / VIBRATE / UNKNOWN 按待拍板常量从严拦截。
     *
     * @param mode 当前三态，读口对齐 `SfxPlaybackEntry.currentMode()`。
     * @param ringer 当前系统铃声态，读口对齐 `SfxPlaybackEntry.ringerMode()`。
     */
    fun shouldEmitHaptic(mode: SfxMode, ringer: SfxRingerMode): Boolean {
        if (mode == SfxMode.MUTED) return false
        if (!HapticGate.ALLOW_HAPTIC_IN_NON_NORMAL_RINGER && ringer != SfxRingerMode.NORMAL) return false
        return true
    }

    /**
     * 反馈提示 → 触感事件适配：与卡 12 播放点同源事件（[FeedbackCues] 提示链），不另扫快照反推。
     * 仅交战暴露 / 溃散两类有触感档；其余提示（兵力损失、士气降档、投降、缺编、归建）返回 null。
     *
     * 口径注记：[FeedbackCues.CueKind.CONTACT_EXPOSED] 在引擎三态合一（接战 / 穿越视野 /
     * 佯退诱出），本层只按「姿态转入暴露」归交战档，不替引擎断定具体触发。
     */
    fun eventForCue(cue: FeedbackCues.FeedbackCue?): HapticEvent? = when (cue?.kind) {
        FeedbackCues.CueKind.ROUTED -> HapticEvent.ROUT
        FeedbackCues.CueKind.CONTACT_EXPOSED -> HapticEvent.ENGAGE
        else -> null
    }
}

/**
 * 会话级触感闸门：持有终局去重标记；纯 JVM 可测，不触达平台。
 *
 * 用法（壳层挂载归槽 1 后续做，本单不挂调用点）：
 * - 一次推演会话复用同一实例；[evaluate] 返回应分发的 [HapticKind]，null 表示本事件不触感
 *   （闸门拦截 / 存档失败 / 终局重复进入）。
 * - 终局去重：进入终局态落一次后，后续重复调用 [HapticEvent.FINALE] 一律返回 null。
 * - 分发：壳层拿到非 null 档位后，经 [HapticDispatcher] 回调走 View 级 `performHapticFeedback`；
 *   直用 `Vibrator` 须先补 manifest 的 `VIBRATE` 权限并过权限最小化口径，本单未做、未真机验证。
 */
class HapticGate(
    /** 待拍板单点覆盖；缺省取 [Companion.ALLOW_HAPTIC_IN_NON_NORMAL_RINGER]。 */
    allowHapticInNonNormalRinger: Boolean = ALLOW_HAPTIC_IN_NON_NORMAL_RINGER,
) {

    /** 非 NORMAL 铃态是否放行触感；供单测 / 后续拍板覆盖。 */
    private val allowNonNormalRinger: Boolean = allowHapticInNonNormalRinger

    /** 终局触感是否已落过一次（排障观测用）。 */
    var finaleAlreadyEmitted: Boolean = false
        private set

    /**
     * 评估一次触感事件。
     *
     * @param event 待评估事件。
     * @param mode 当前三态，读口对齐 `SfxPlaybackEntry.currentMode()`。
     * @param ringer 当前系统铃声态，读口对齐 `SfxPlaybackEntry.ringerMode()`。
     * @param saveSucceeded 仅 [HapticEvent.SAVE_OK] 使用：`saveBranch` 成功回执；false 时不出事件。
     * @return 应分发的触感档位；null 表示不触感。
     */
    fun evaluate(
        event: HapticEvent,
        mode: SfxMode,
        ringer: SfxRingerMode,
        saveSucceeded: Boolean = true,
    ): HapticKind? {
        // 存档失败路径不出事件（卡 13 边界：存档成功触感跟成功回执，失败不触）。
        if (event == HapticEvent.SAVE_OK && !saveSucceeded) return null

        if (!HapticCues.shouldEmitHaptic(mode, ringer)) return null

        if (event == HapticEvent.FINALE) {
            // 终局只落一次：重复进入终局态 / 随帧循环不重复出事件。
            if (finaleAlreadyEmitted) return null
            finaleAlreadyEmitted = true
        }

        return HapticCues.resolveHapticEvent(event)
    }

    companion object {
        /**
         * 待拍板单点：非 NORMAL 铃态（SILENT / VIBRATE / UNKNOWN）是否放行触感。
         * - `false` = 从严拦截（本单默认；回源结论建议铃态替代反馈不擅自放宽）；
         * - 若后续规格裁定「铃态 VIBRATE 以触感替代音效」，改这一处为 `true` 即可，调用点不动。
         */
        const val ALLOW_HAPTIC_IN_NON_NORMAL_RINGER: Boolean = false
    }
}

/**
 * 薄分发包装：把闸门决策结果交给注入的回调。本接口不持有 Context / View / Vibrator，
 * 回调实现才属 Android 接线层；未绑桩时取 [NOOP] 静默不抛，便于纯 JVM 单测固定桩口。
 */
fun interface HapticDispatcher {

    /** 按档位分发一次触感；具体常数 / 强度 / 平台 API 由实现侧收口。 */
    fun dispatch(kind: HapticKind)

    companion object {
        /** 未绑桩默认 no-op：不调任何平台 API。 */
        val NOOP: HapticDispatcher = HapticDispatcher { }
    }
}
