package io.legado.app.ui.video

/**
 * 视频播放倍速档的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把播放器回调与用户档位操作翻译成 [PlaybackSpeedEvent]，
 * 「当前档 × 事件 → 下一态（含到顶 / 到底 / 拒绝 / 记忆恢复）」的裁决全部收口在
 * [PlaybackSpeedLadder]；本文件只登记档位枚举、状态语义、拒绝原因码、恢复来源与集中阈值，
 * 视觉 / 播放控制层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟、不做 IO；倍率口径为纯倍数（Float，1.0 为原速）。
 * 本件只管倍速档：续播位置归 WB12 [PlaybackResumeState]，字幕对轨归 WB26 [SubtitleSyncState]，互不重叠。
 */

/**
 * 倍速档集中阈值表；规格切片 01–27 与落文-原文均无视频倍速条文，档表按派单规则落定，
 * 上下界参照既有音频倍速钳制（`app/src/main/java/io/legado/app/model/AudioPlay.kt:693` 的 `0.5f..3.0f`），
 * B 段可用真实播放样本复核后回改本表。
 */
object PlaybackSpeedPolicy {

    /** 档表（低倍率 → 高倍率）；枚举声明顺序即档位顺序，升档取下一、降档取上一。 */
    val TIERS: List<PlaybackSpeedTier> = PlaybackSpeedTier.ordered

    /** 默认档位 / 记忆缺失或非法时的回落档位：原速 1.0。 */
    val DEFAULT_TIER: PlaybackSpeedTier = PlaybackSpeedTier.NORMAL

    /** 档位下界 0.5；参照 `AudioPlay.kt:693` 音频倍速钳制下界。 */
    val LOWER_BOUND: PlaybackSpeedTier = PlaybackSpeedTier.SLOWEST

    /** 档位上界 3.0；参照 `AudioPlay.kt:693` 音频倍速钳制上界。 */
    val UPPER_BOUND: PlaybackSpeedTier = PlaybackSpeedTier.FASTEST

    /**
     * 兜底说明登记位：规格无视频倍速条文，[TIERS] 为派单规则下的兜底档表，非产品规格原值；
     * 上下界与既有音频倍速钳制同界。调参只改本对象与 [PlaybackSpeedTier] 枚举一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底档位：规格无视频倍速条文，档表按派单规则，上下界参照 AudioPlay.kt:693"
}

/**
 * 播放倍速档位枚举；`ratio` 为纯倍数（1.0 = 原速），枚举顺序即档表顺序（低 → 高）。
 *
 * 档表：0.5 / 0.75 / 1.0 / 1.25 / 1.5 / 1.75 / 2.0 / 3.0。倍率均为 2 的幂分母的有限小数，
 * Float 精确可表示，查表按 `==` 比较无精度歧义。
 */
enum class PlaybackSpeedTier(val ratio: Float) {

    /** 半速 0.5，档表下界。 */
    SLOWEST(0.5f),

    /** 四分之三速 0.75。 */
    SLOW(0.75f),

    /** 原速 1.0，默认与回落档。 */
    NORMAL(1.0f),

    /** 一点二五速 1.25。 */
    FASTER_THAN_NORMAL(1.25f),

    /** 一点五速 1.5。 */
    FAST(1.5f),

    /** 一点七五速 1.75。 */
    FAST_PLUS(1.75f),

    /** 两倍速 2.0。 */
    DOUBLE(2.0f),

    /** 三倍速 3.0，档表上界。 */
    FASTEST(3.0f);

    companion object {

        /** 按倍率升序排列的档表副本；顺序稳定，供升降档与测试对账。 */
        val ordered: List<PlaybackSpeedTier> = entries.toList()

        /** 按倍率查表；命中返回对应档位，表内未命中（如 1.1）返回 null。 */
        fun byRatio(ratio: Float): PlaybackSpeedTier? =
            entries.firstOrNull { it.ratio == ratio }
    }
}

/**
 * 倍速档裁决的封闭状态集合；五个分支覆盖「已设档 / 升到顶 / 降到底 / 非法拒绝 / 记忆恢复」。
 *
 * 〔共同口径〕到顶 / 到底态显式携带边界档位，不允许继续上溢 / 下溢；拒绝态保留拒绝前档位；
 * 恢复态携带来源并标注是否发生回落。边界一律走显式分支，不用 null / 默认值静默兜底。
 */
sealed class PlaybackSpeedState {

    /** 已设档：`tier` 为当前生效档位。 */
    data class Set(val tier: PlaybackSpeedTier) : PlaybackSpeedState()

    /** 升档到顶：当前已在上界，继续升不再上溢；`upperBound` 为上界档位。 */
    data class AtTop(
        val current: PlaybackSpeedTier,
        val upperBound: PlaybackSpeedTier,
    ) : PlaybackSpeedState()

    /** 降档到底：当前已在下界，继续降不再下溢；`lowerBound` 为下界档位。 */
    data class AtBottom(
        val current: PlaybackSpeedTier,
        val lowerBound: PlaybackSpeedTier,
    ) : PlaybackSpeedState()

    /** 非法档拒绝：倍率不在档表内或非正；`previous` 为拒绝前档位（首屏无既有档位时为 null）。 */
    data class Rejected(
        val reason: SpeedRejectReason,
        val previous: PlaybackSpeedTier?,
    ) : PlaybackSpeedState()

    /** 记忆恢复：`source` 为恢复来源；`fellBack = true` 表示记忆值缺失 / 非法 / 不在档表内，已回落默认档。 */
    data class Restored(
        val tier: PlaybackSpeedTier,
        val source: RestoreSource,
        val fellBack: Boolean,
    ) : PlaybackSpeedState()
}

/**
 * 拒绝 / 非法输入原因码封闭集合；边界用显式分支带可读细节，不用 null 兜底。
 */
sealed class SpeedRejectReason {

    /** 请求倍率为正但不在档表内（如 1.1）；`requested` 为被拒倍率。 */
    data class NotInTable(val requested: Float) : SpeedRejectReason()

    /** 请求倍率非正（零 / 负数 / 非有限值）；`requested` 为被拒倍率。 */
    data class NonPositive(val requested: Float) : SpeedRejectReason()

    /** 其余未归类非法输入；`detail` 为可读描述，禁止留空串。 */
    data class Unknown(val detail: String) : SpeedRejectReason()
}

/**
 * 记忆恢复来源封闭集合；接线层按来源标注恢复渠道，本状态机不读持久化层。
 */
sealed class RestoreSource {

    /** 来自持久化偏好设置（跨会话记住的倍速）。 */
    data object PersistedPreference : RestoreSource()

    /** 来自本次会话内记忆（会话内上一次档位，未落盘）。 */
    data object SessionMemory : RestoreSource()

    /** 记忆缺失 / 非法后回落到内置默认档。 */
    data object BuiltinDefault : RestoreSource()
}

/**
 * 状态迁移事件封闭集合；接线层只能把播放器 / 控件回调翻译成这里的对象，
 * 迁移规则全部归 [PlaybackSpeedLadder]。
 */
sealed class PlaybackSpeedEvent {

    /** 升一档：取下一档；已到上界返回到顶态。 */
    data object SpeedUp : PlaybackSpeedEvent()

    /** 降一档：取上一档；已到下界返回到底态。 */
    data object SpeedDown : PlaybackSpeedEvent()

    /** 直接设档：`ratio` 须为档表内倍率，表内值以外一律拒绝。 */
    data class SetRatio(val ratio: Float) : PlaybackSpeedEvent()

    /** 记忆恢复：`ratio` 为持久化 / 会话记忆值，缺失传 null；不在档表内回落默认档并标注。 */
    data class RestoreMemory(
        val ratio: Float?,
        val source: RestoreSource,
    ) : PlaybackSpeedEvent()
}
