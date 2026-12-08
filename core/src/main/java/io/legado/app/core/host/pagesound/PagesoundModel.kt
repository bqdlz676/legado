package io.legado.app.core.host.pagesound

/** 翻页音效包模型：纯 JVM 纯数据，本包独立声明输入、四态与常量，不引用其他 host 包。 */

/** 速度合法下界。 */
const val SOUND_SPEED_MIN: Int = 0

/** 速度合法上界。 */
const val SOUND_SPEED_MAX: Int = 1000

/** 低俗跳音阈值：速度达到此值判定为跳音，跳过播放。 */
const val SOUND_SKIP_SPEED: Int = 950

/** 音量换算除数：volume = speed / 10，落在 0–100。 */
const val SOUND_VOLUME_DIVISOR: Int = 10

/** 播放时长基数（毫秒）。 */
const val SOUND_DURATION_BASE_MS: Int = 60

/** 播放时长速度除数：duration = 60 + speed / 5。 */
const val SOUND_DURATION_DIVISOR: Int = 5

/**
 * 音效输入。
 *
 * @property speed 翻页速度档，期望落在 [0, 1000]，越界由宿主夹紧并落 Degraded。
 * @property muted 是否静音；静音时音量与时长归零且不跳过。
 * @property sourcePresent 是否存在可用声源；无声源落 Empty。
 */
data class SoundInput(
    val speed: Int,
    val muted: Boolean,
    val sourcePresent: Boolean,
)

/**
 * 宿主显式四态结果：[Ready] 常规可播；[Degraded] 速度越界已夹紧；
 * [Empty] 无声源；[Failed] 速度非法。
 */
sealed interface SoundResult {

    /** 输入全部合法：音量 0–100、时长毫秒、是否跳过跳音。 */
    data class Ready(
        val speed: Int,
        val volume: Int,
        val durationMs: Int,
        val skip: Boolean,
        val muted: Boolean,
    ) : SoundResult

    /** 速度越界被夹紧；保留原始速度与夹紧量，音量时长按夹紧后速度计算。 */
    data class Degraded(
        val rawSpeed: Int,
        val speed: Int,
        val volume: Int,
        val durationMs: Int,
        val skip: Boolean,
        val muted: Boolean,
        val clampedBy: Int,
    ) : SoundResult

    /** 无声源：无可播素材，携带文案键由壳层展示空态。 */
    data class Empty(
        val reasonKey: String,
    ) : SoundResult

    /** 速度为负：参数非法，无法给出兜底音量，携带错误码与文案键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
    ) : SoundResult
}
