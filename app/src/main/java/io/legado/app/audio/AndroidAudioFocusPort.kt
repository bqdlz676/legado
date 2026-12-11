package io.legado.app.audio

import android.media.AudioManager
import androidx.media.AudioFocusRequestCompat
import androidx.media.AudioManagerCompat
import io.legado.app.core.port.AudioFocusPort
import io.legado.app.core.port.FocusEvent
import io.legado.app.core.port.FocusResult
import io.legado.app.core.port.FocusStrategy
import io.legado.app.help.MediaHelp

/**
 * [AudioFocusPort] 的 Android 生产适配器：经 [AudioManagerCompat] 申请 / 放弃音频焦点，
 * 系统焦点得失经 `OnAudioFocusChangeListener` 转成 [FocusEvent] 纯数据回执。
 *
 * 落点：与 D27 短音效池 [InkSoundPool] 同包；焦点请求构造复用 [MediaHelp] 既有
 * `AudioFocusRequestCompat` 构建面，不另造第二份焦点请求抽象。本适配器不做优先级裁决
 * （归 core 侧 `SfxFocusDispatcher` / `SfxPriorityPolicy`），只承担平台句柄进出。
 *
 * 边界：空标识申请落 [FocusResult.Rejected]；未持有就让出落 [FocusResult.Rejected]；
 * 系统未批准申请不记持有者、不挂请求句柄；不向调用方抛平台异常。
 */
class AndroidAudioFocusPort(
    private val audioManager: AudioManager,
) : AudioFocusPort {

    /** 当前焦点持有者；无人持有为 null。 */
    private var currentHolder: String? = null

    /** 当前持有者登记的被抢占降级策略；抢占事件回执原样带出。 */
    private var currentStrategy: FocusStrategy = FocusStrategy.PAUSE

    /** 系统侧焦点请求句柄；让出时随 abandon 一并清掉。 */
    private var focusRequest: AudioFocusRequestCompat? = null

    private var sink: ((FocusEvent) -> Unit)? = null

    /** 系统焦点变化监听：瞬时 / 永久丢失转抢占回执，重新获得转归还回执。 */
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                currentHolder?.let { sink?.invoke(FocusEvent.Preempted(it, currentStrategy)) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                currentHolder?.let { sink?.invoke(FocusEvent.Regained(it)) }
            }
            else -> Unit
        }
    }

    override fun request(holder: String, strategy: FocusStrategy): FocusResult {
        if (holder.isEmpty()) {
            return FocusResult.Rejected(holder, "持有者标识为空，整次申请拒绝")
        }
        if (currentHolder == holder) return FocusResult.AlreadyHeld

        val requestCompat = MediaHelp.buildAudioFocusRequestCompat(focusChangeListener)
        val granted = AudioManagerCompat.requestAudioFocus(audioManager, requestCompat) ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!granted) {
            return FocusResult.Rejected(holder, "系统未批准本次音频焦点申请")
        }
        currentHolder = holder
        currentStrategy = strategy
        focusRequest = requestCompat
        return FocusResult.Granted(holder)
    }

    override fun release(holder: String): FocusResult {
        if (currentHolder != holder) {
            return FocusResult.Rejected(holder, "当前未由该持有者持有，让出无效")
        }
        focusRequest?.let { AudioManagerCompat.abandonAudioFocusRequest(audioManager, it) }
        sink?.invoke(FocusEvent.Released(holder))
        currentHolder = null
        focusRequest = null
        return FocusResult.Released(holder)
    }

    override fun currentHolder(): String? = currentHolder

    override fun setFocusSink(sink: (FocusEvent) -> Unit) {
        this.sink = sink
    }
}
