package io.legado.app.ui.video

/**
 * 倍速档纯函数升降器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「当前档 × 事件 → 下一态」的裁决收口在 [reduce] 与各直调入口：
 * 升档取下一档、已到顶不再上溢并返回到顶态；降档取上一档、到底不下溢；直接设档仅接受档表内值；
 * 记忆恢复命中档表即用记忆值，否则回落 1.0 并标回落。接线层只翻译事件与执行档位切换，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一输入多次裁决必得同一结果（幂等）。
 * 连续升降多次的结果只由档表顺序决定；非法输入不抛异常，返回 [PlaybackSpeedState.Rejected]。
 */
object PlaybackSpeedLadder {

    /** 初始态：默认原速 1.0 档。 */
    fun initial(): PlaybackSpeedState =
        PlaybackSpeedState.Set(PlaybackSpeedPolicy.DEFAULT_TIER)

    /**
     * 纯函数归并：当前态 + 事件 → 下一态。
     *
     * 事件分发到 [stepUp] / [stepDown] / [setRatio] / [restoreMemory]；
     * 本函数不抛任何异常。
     */
    fun reduce(state: PlaybackSpeedState, event: PlaybackSpeedEvent): PlaybackSpeedState =
        when (event) {
            PlaybackSpeedEvent.SpeedUp -> stepUp(state)
            PlaybackSpeedEvent.SpeedDown -> stepDown(state)
            is PlaybackSpeedEvent.SetRatio -> setRatio(state, event.ratio)
            is PlaybackSpeedEvent.RestoreMemory -> restoreMemory(event.ratio, event.source)
        }

    /**
     * 升一档：取档表内当前档的下一档；已在上界则不再上溢，返回 [PlaybackSpeedState.AtTop]。
     *
     * 拒绝态从其保留的拒绝前档位继续升降；无既有档位时返回 Unknown 拒绝态。
     */
    fun stepUp(state: PlaybackSpeedState): PlaybackSpeedState {
        val current = currentTierOf(state)
            ?: return PlaybackSpeedState.Rejected(
                SpeedRejectReason.Unknown("无既有档位，无法升档"),
                null,
            )
        val index = PlaybackSpeedTier.ordered.indexOf(current)
        if (index >= PlaybackSpeedTier.ordered.lastIndex) {
            return PlaybackSpeedState.AtTop(current, PlaybackSpeedPolicy.UPPER_BOUND)
        }
        return PlaybackSpeedState.Set(PlaybackSpeedTier.ordered[index + 1])
    }

    /**
     * 降一档：取档表内当前档的上一档；已在下界则不再下溢，返回 [PlaybackSpeedState.AtBottom]。
     *
     * 拒绝态从其保留的拒绝前档位继续升降；无既有档位时返回 Unknown 拒绝态。
     */
    fun stepDown(state: PlaybackSpeedState): PlaybackSpeedState {
        val current = currentTierOf(state)
            ?: return PlaybackSpeedState.Rejected(
                SpeedRejectReason.Unknown("无既有档位，无法降档"),
                null,
            )
        val index = PlaybackSpeedTier.ordered.indexOf(current)
        if (index <= 0) {
            return PlaybackSpeedState.AtBottom(current, PlaybackSpeedPolicy.LOWER_BOUND)
        }
        return PlaybackSpeedState.Set(PlaybackSpeedTier.ordered[index - 1])
    }

    /**
     * 直接设档：仅接受档表内倍率；非表内正值（如 1.1）返回 NotInTable 拒绝，
     * 零 / 负 / 非有限值返回 NonPositive 拒绝，拒绝态保留拒绝前档位。
     */
    fun setRatio(state: PlaybackSpeedState, ratio: Float): PlaybackSpeedState {
        if (!ratio.isFinite() || ratio <= 0f) {
            return PlaybackSpeedState.Rejected(
                SpeedRejectReason.NonPositive(ratio),
                currentTierOf(state),
            )
        }
        val tier = PlaybackSpeedTier.byRatio(ratio)
            ?: return PlaybackSpeedState.Rejected(
                SpeedRejectReason.NotInTable(ratio),
                currentTierOf(state),
            )
        return PlaybackSpeedState.Set(tier)
    }

    /**
     * 记忆恢复：记忆值命中档表则用记忆档；缺失 / 非有限 / 非正 / 不在档表内，
     * 一律回落默认档 1.0 并以 `fellBack = true` 标注；恢复来源原样携带。
     */
    fun restoreMemory(ratio: Float?, source: RestoreSource): PlaybackSpeedState {
        if (ratio == null || !ratio.isFinite() || ratio <= 0f) {
            return PlaybackSpeedState.Restored(
                PlaybackSpeedPolicy.DEFAULT_TIER,
                source,
                fellBack = true,
            )
        }
        val tier = PlaybackSpeedTier.byRatio(ratio)
        return if (tier != null) {
            PlaybackSpeedState.Restored(tier, source, fellBack = false)
        } else {
            PlaybackSpeedState.Restored(
                PlaybackSpeedPolicy.DEFAULT_TIER,
                source,
                fellBack = true,
            )
        }
    }

    /** 取当前生效档位：拒绝态回退到保留的拒绝前档位；无既有档位返回 null。 */
    private fun currentTierOf(state: PlaybackSpeedState?): PlaybackSpeedTier? = when (state) {
        is PlaybackSpeedState.Set -> state.tier
        is PlaybackSpeedState.AtTop -> state.current
        is PlaybackSpeedState.AtBottom -> state.current
        is PlaybackSpeedState.Restored -> state.tier
        is PlaybackSpeedState.Rejected -> state.previous
        null -> null
    }
}
