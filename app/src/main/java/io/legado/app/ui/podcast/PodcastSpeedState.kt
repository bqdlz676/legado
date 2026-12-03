package io.legado.app.ui.podcast

/**
 * 播客播放速度档位与快进快退间隔判定 · 状态机与结论封闭族（纯 JVM，零平台依赖）。
 *
 * 为什么存在：播客接线层直接把当前倍速、播放器位置和步进事件喂给播放器，缺一层「先判定
 * 数值是否可受理、档位是否落在表内、步进后位置是否越界」的纯计算内核。本件把速度档位表、
 * 事件枚举、边界拒绝码与受理 / 夹取 / 拒绝结论收成封闭类型，供 ui/podcast 侧接线层调用。
 *
 * 〔分工划界〕本件只管数值判定：不发声、不接播放器实现、不读系统时钟（时基全由入参
 * 传入）、不读数据库 / 网络、不引 `android.*` / `androidx.*`；同输入两次结果逐字段一致。
 * 播放服务生命周期、TTS 朗读控制归各自既有域。
 *
 * 〔边界口径〕六类边界各走封闭分支，禁 null、禁默认值兜底、禁静默降级：
 *  1. 速度为 0、为负或非有限 → [PodcastSpeedBoundary.SPEED_INVALID]；
 *  2. 总时长缺失（为零或负） → [PodcastSpeedBoundary.DURATION_MISSING]；
 *  3. 当前位置为负 → [PodcastSpeedBoundary.POSITION_NEGATIVE]；
 *  4. 快进后越过总时长 → [PodcastSpeedVerdict.Clamped] 夹回时长上界并留痕；
 *  5. 速度档位表为空 → [PodcastSpeedBoundary.SPEED_TABLE_EMPTY]；
 *  6. 时长小于快进 / 快退间隔 → [PodcastSpeedBoundary.SKIP_INTERVAL_EXCEEDS_DURATION]。
 */

/**
 * 边界拒绝码；与不可受理的输入类一一对应。新增边界必须先扩码，再在解析器落对应分支。
 */
enum class PodcastSpeedBoundary {

    /** 倍速为 0、为负或非有限（NaN / 无穷）；档位表内条目同此口径。 */
    SPEED_INVALID,

    /** 总时长为零或负，时长缺失不可判定。 */
    DURATION_MISSING,

    /** 当前播放位置为负。 */
    POSITION_NEGATIVE,

    /** 速度档位表为空，无档可夹、无档可步进。 */
    SPEED_TABLE_EMPTY,

    /** 档位步进越过表首或表尾；内核不替调用方循环回绕。 */
    STEP_OUT_OF_RANGE,

    /** 快进 / 快退间隔为零、为负或非有限。 */
    SKIP_INTERVAL_INVALID,

    /** 间隔大于总时长：时长小于快进 / 快退间隔，步进必然空转。 */
    SKIP_INTERVAL_EXCEEDS_DURATION,
}

/**
 * 判定事件确定序：驻留校验 / 升档 / 降档 / 快进 / 快退。
 * 本族只描述「这一步想做什么」，不触发播放器操作。
 */
sealed interface PodcastSpeedEvent {

    /** 驻留：不步进档位，只校验当前速度与位置，并把越界位置夹回时长内。 */
    object Settle : PodcastSpeedEvent

    /** 升到档位表内下一档；已在表尾则拒绝。 */
    object CycleUp : PodcastSpeedEvent

    /** 降到档位表内上一档；已在表首则拒绝。 */
    object CycleDown : PodcastSpeedEvent

    /**
     * 快进指定间隔。
     *
     * @property intervalMs 快进间隔（媒体毫秒），必须大于 0 且不超过总时长。
     */
    data class SkipForward(val intervalMs: Long) : PodcastSpeedEvent

    /**
     * 快退指定间隔。
     *
     * @property intervalMs 快退间隔（媒体毫秒），必须大于 0 且不超过总时长。
     */
    data class SkipBackward(val intervalMs: Long) : PodcastSpeedEvent
}

/**
 * 判定结论封闭族。受理 / 夹取 / 拒绝三态互斥；拒绝态带机判码与人读原因，不回传 null。
 */
sealed interface PodcastSpeedVerdict {

    /**
     * 受理：速度档位与位置均可直接采用。
     *
     * @property newSpeed 受理后的播放倍速（Float，已按档位表夹取或步进）。
     * @property newPositionMs 受理后的播放位置（媒体毫秒，Long）。
     * @property notes 判定留痕（如档位口径说明）；可为空列表，但不为 null。
     */
    data class Accepted(
        val newSpeed: Float,
        val newPositionMs: Long,
        val notes: List<String>,
    ) : PodcastSpeedVerdict

    /**
     * 夹取受理：位置被确定性夹到 `[0, 总时长]`，原始目标位置与夹取值同时留痕。
     *
     * @property newSpeed 受理后的播放倍速。
     * @property newPositionMs 夹取后的位置（媒体毫秒）。
     * @property originalPositionMs 夹取前的原始目标位置（媒体毫秒）。
     * @property notes 夹取方向与原因留痕。
     */
    data class Clamped(
        val newSpeed: Float,
        val newPositionMs: Long,
        val originalPositionMs: Long,
        val notes: List<String>,
    ) : PodcastSpeedVerdict

    /**
     * 拒绝：边界类输入之一；原样回传，不兜底、不截断、不替调用方选档。
     *
     * @property code 机判边界码。
     * @property reason 人读原因，带实际入参数值。
     */
    data class Rejected(
        val code: PodcastSpeedBoundary,
        val reason: String,
    ) : PodcastSpeedVerdict
}
