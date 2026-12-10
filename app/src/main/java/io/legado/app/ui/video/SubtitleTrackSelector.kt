package io.legado.app.ui.video

/**
 * 字幕多语言轨选择纯函数裁决器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「候选轨表 × 主轨 / 副轨指定 → 已选主副轨 / 仅主轨 / 非法拒绝」的裁决收口在
 * [select] / [switchSecondary] / [reduce]：语种代码先做大小写与连字符归一，再依次校验轨表条数、轨 id
 * 重复、语种代码空 / 超长、主副轨同轨、副轨与主轨同语种；任一非法返回 [SubtitleTrackState.Rejected] 并
 * 保留拒绝前快照；同一输入多次裁决必得同一结果（幂等），结果顺序只依赖轨表给定顺序，不依赖 hash 序。
 * 接线层只翻译事件与执行上屏，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、无平台依赖；非法输入不抛异常，返回拒绝态。
 */
object SubtitleTrackSelector {

    /**
     * 最近一次通过校验的生效选择快照；拒绝态回退此快照作为 `previous`，首屏无既有选择时为 null。
     * 仅记录主 / 副轨引用，不复制轨表；每次成功选择后覆盖，拒绝不改动。
     */
    private var lastSelection: SubtitleTrackSelection? = null

    /**
     * 纯函数归并：当前态 + 事件 → 下一态。
     *
     * 事件分发到 [select] / [switchSecondary] / 清除副轨分支；拒绝态从其保留的拒绝前快照继续裁决。
     * 本函数不抛任何异常。
     */
    fun reduce(state: SubtitleTrackState, event: SubtitleTrackEvent): SubtitleTrackState =
        when (event) {
            is SubtitleTrackEvent.Select -> select(
                roster = event.roster,
                primaryId = event.primaryId,
                secondaryId = event.secondaryId,
                previous = snapshotOf(state),
            )
            is SubtitleTrackEvent.SelectPrimary -> select(
                roster = event.roster,
                primaryId = event.primaryId,
                secondaryId = secondaryOf(state)?.id,
                previous = snapshotOf(state),
            )
            is SubtitleTrackEvent.SelectSecondary ->
                switchSecondary(state, event.roster, event.secondaryId).state
            is SubtitleTrackEvent.ClearSecondary -> clearSecondary(state, event.roster)
        }

    /**
     * 初次 / 全量选择：在 `roster` 内选定主轨 `primaryId`，副轨 `secondaryId` 为 null 时仅主轨。
     *
     * 校验顺序固定（确定序，不依赖 hash 序）：轨表为空 → 轨数超上限 → 轨 id 空白 / 重复 → 语种代码空 /
     * 超长 → 主轨找不到 → 副轨找不到 → 同轨兼主副 → 副轨与主轨同语种；任一环节失败返回拒绝态并保留
     * `previous` 拒绝前快照。
     *
     * @param roster 候选轨表，顺序即轨表给定顺序
     * @param primaryId 选定主轨 id
     * @param secondaryId 选定副轨 id；null 表示仅主轨
     * @param previous 拒绝前生效快照；首屏无既有选择传 null
     */
    fun select(
        roster: List<SubtitleTrack>,
        primaryId: String,
        secondaryId: String? = null,
        previous: SubtitleTrackSelection? = null,
    ): SubtitleTrackState {
        val baseline = previous ?: lastSelection
        validateRoster(roster)?.let { reason ->
            return SubtitleTrackState.Rejected(reason, baseline)
        }
        val primary = roster.firstOrNull { it.id == primaryId }
            ?: return SubtitleTrackState.Rejected(TrackRejectReason.PrimaryNotFound(primaryId), baseline)
        val secondary = secondaryId?.let { sid ->
            roster.firstOrNull { it.id == sid }
                ?: return SubtitleTrackState.Rejected(TrackRejectReason.SecondaryNotFound(sid), baseline)
        }
        if (secondary != null) {
            val sameTrack = rejectIfSameTrack(primary, secondary, baseline)
            if (sameTrack != null) return sameTrack
            val sameLang = rejectIfSameLanguage(primary, secondary, baseline)
            if (sameLang != null) return sameLang
        }
        val result = if (secondary == null) {
            SubtitleTrackState.PrimaryOnly(primary)
        } else {
            SubtitleTrackState.Selected(primary, secondary)
        }
        lastSelection = SubtitleTrackSelection(primary, secondary)
        return result
    }

    /**
     * 切换副轨：保留当前主轨，在 `roster` 内改选 `secondaryId`；回报切换前生效的上一副轨。
     *
     * 校验链与 [select] 一致；切换禁止静默丢轨——无论成败，`TrackSwitchReport.previousSecondary` 都显式
     * 带出上一副轨（切换前仅主轨或首屏无选择时为 null）。主轨不在最新轨表内时按主轨找不到拒绝。
     */
    fun switchSecondary(
        state: SubtitleTrackState,
        roster: List<SubtitleTrack>,
        secondaryId: String,
    ): TrackSwitchReport {
        val previousSecondary = secondaryOf(state)
        val previous = snapshotOf(state)
        validateRoster(roster)?.let { reason ->
            return TrackSwitchReport(SubtitleTrackState.Rejected(reason, previous), previousSecondary)
        }
        val currentPrimary = primaryOf(state)
            ?: return TrackSwitchReport(
                SubtitleTrackState.Rejected(
                    TrackRejectReason.PrimaryNotFound("拒绝态 / 首屏无既有主轨，无法切换副轨"),
                    previous,
                ),
                previousSecondary,
            )
        val primary = roster.firstOrNull { it.id == currentPrimary.id }
            ?: return TrackSwitchReport(
                SubtitleTrackState.Rejected(TrackRejectReason.PrimaryNotFound(currentPrimary.id), previous),
                previousSecondary,
            )
        val secondary = roster.firstOrNull { it.id == secondaryId }
            ?: return TrackSwitchReport(
                SubtitleTrackState.Rejected(TrackRejectReason.SecondaryNotFound(secondaryId), previous),
                previousSecondary,
            )
        rejectIfSameTrack(primary, secondary, previous)?.let { return TrackSwitchReport(it, previousSecondary) }
        rejectIfSameLanguage(primary, secondary, previous)?.let { return TrackSwitchReport(it, previousSecondary) }
        return TrackSwitchReport(SubtitleTrackState.Selected(primary, secondary), previousSecondary)
    }

    /**
     * 语种代码归一：去首尾空白、转小写、下划线 `_` 归一为连字符 `-`；`zh-CN` 与 `ZH_cn` 归一后同为
     * `zh-cn`。空串 / null 归一为空串，交由轨表校验判空拒绝；不做 BCP-47 子标签拆分，不查语言注册表。
     */
    fun normalizeLanguageCode(raw: String?): String {
        if (raw == null) return ""
        return raw.trim().lowercase().replace('_', '-')
    }

    /** 清除副轨：复核主轨仍在最新轨表内，回到仅主轨态；主轨丢失按主轨找不到拒绝。 */
    private fun clearSecondary(
        state: SubtitleTrackState,
        roster: List<SubtitleTrack>,
    ): SubtitleTrackState {
        val previous = snapshotOf(state)
        validateRoster(roster)?.let { reason ->
            return SubtitleTrackState.Rejected(reason, previous)
        }
        val currentPrimary = primaryOf(state)
            ?: return SubtitleTrackState.Rejected(
                TrackRejectReason.PrimaryNotFound("拒绝态 / 首屏无既有主轨，无法清除副轨"),
                previous,
            )
        val primary = roster.firstOrNull { it.id == currentPrimary.id }
            ?: return SubtitleTrackState.Rejected(
                TrackRejectReason.PrimaryNotFound(currentPrimary.id),
                previous,
            )
        return SubtitleTrackState.PrimaryOnly(primary)
    }

    /**
     * 轨表集中校验：空表 → 超上限 → 空白 id → 重复 id → 语种空 / 超长；全部通过返回 null。
     * 遍历按轨表给定顺序，首个非法项即返回，结果确定、不依赖 hash 序。
     */
    private fun validateRoster(roster: List<SubtitleTrack>): TrackRejectReason? {
        if (roster.isEmpty()) {
            return TrackRejectReason.EmptyRoster("候选轨表为空，无主副轨可选")
        }
        if (roster.size > SubtitleTrackPolicy.MAX_TRACKS) {
            return TrackRejectReason.TooManyTracks(
                actual = roster.size,
                limit = SubtitleTrackPolicy.MAX_TRACKS,
            )
        }
        val seenIds = HashSet<String>()
        roster.forEachIndexed { index, track ->
            if (track.id.isBlank()) {
                return TrackRejectReason.BlankTrackId(index)
            }
            if (!seenIds.add(track.id)) {
                return TrackRejectReason.DuplicateTrackId(
                    trackId = track.id,
                    detail = "轨 id「${track.id}」在表内第 $index 位重复出现",
                )
            }
            val lang = normalizeLanguageCode(track.languageCode)
            if (lang.isEmpty()) {
                return TrackRejectReason.EmptyLanguageCode(track.id, index)
            }
            if (lang.length > SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH) {
                return TrackRejectReason.OversizedLanguageCode(
                    trackId = track.id,
                    actualLength = lang.length,
                    limit = SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH,
                )
            }
        }
        return null
    }

    /** 同一条轨不可兼主副：两轨 id 相同返回拒绝态，否则 null。 */
    private fun rejectIfSameTrack(
        primary: SubtitleTrack,
        secondary: SubtitleTrack,
        previous: SubtitleTrackSelection?,
    ): SubtitleTrackState.Rejected? {
        if (secondary.id != primary.id) return null
        return SubtitleTrackState.Rejected(
            TrackRejectReason.SameTrackAsPrimaryAndSecondary(primary.id),
            previous,
        )
    }

    /** 副轨语种归一后与主轨相同返回拒绝态，否则 null。 */
    private fun rejectIfSameLanguage(
        primary: SubtitleTrack,
        secondary: SubtitleTrack,
        previous: SubtitleTrackSelection?,
    ): SubtitleTrackState.Rejected? {
        val primaryLang = normalizeLanguageCode(primary.languageCode)
        val secondaryLang = normalizeLanguageCode(secondary.languageCode)
        if (secondaryLang != primaryLang) return null
        return SubtitleTrackState.Rejected(
            TrackRejectReason.SecondarySameLanguage(primaryLang, secondaryLang),
            previous,
        )
    }

    /** 取当前态内生效主轨；拒绝态 / 无主轨返回 null。 */
    private fun primaryOf(state: SubtitleTrackState?): SubtitleTrack? = when (state) {
        is SubtitleTrackState.Selected -> state.primary
        is SubtitleTrackState.PrimaryOnly -> state.primary
        is SubtitleTrackState.Rejected -> state.previous?.primary
        null -> null
    }

    /** 取当前态内生效副轨；仅主轨 / 拒绝态无副轨返回 null。 */
    private fun secondaryOf(state: SubtitleTrackState?): SubtitleTrack? = when (state) {
        is SubtitleTrackState.Selected -> state.secondary
        is SubtitleTrackState.PrimaryOnly -> null
        is SubtitleTrackState.Rejected -> state.previous?.secondary
        null -> null
    }

    /** 取当前态生效选择快照；拒绝态回退保留的拒绝前快照，无既有选择返回 null。 */
    private fun snapshotOf(state: SubtitleTrackState?): SubtitleTrackSelection? = when (state) {
        is SubtitleTrackState.Selected -> SubtitleTrackSelection(state.primary, state.secondary)
        is SubtitleTrackState.PrimaryOnly -> SubtitleTrackSelection(state.primary, null)
        is SubtitleTrackState.Rejected -> state.previous
        null -> null
    }
}
