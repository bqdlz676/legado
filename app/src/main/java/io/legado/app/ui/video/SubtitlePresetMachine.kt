package io.legado.app.ui.video

import kotlin.math.roundToInt

/**
 * 字幕样式预设纯函数裁决器（不接播放器实例、不碰平台 / 播放器类型）。
 *
 * 〔为什么需要本文件〕所有「原始参数 → 校验 / 夹取取整 / 拒绝」与「命名预设保存 / 删除 / 选中」的
 * 裁决收口在 [initial] / [resolve] / [reduce]：字号、竖直位置越硬边界拒绝，边界内四舍五入取整并按
 * 硬边界安全夹取；底色档按封闭档表键名查表；预设保存与删除幂等，集合按插入序稳定留存，重名拒绝、
 * 删除不存在条目拒绝。接线层只翻译事件与执行上屏，不得自改状态规则。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、不读系统时钟；同一 `(state, event)` 多次裁决
 * 必得同一结果，输出不依赖任何 hash 序。非法输入不抛异常，返回 [SubtitlePresetState.Rejected]。
 */
object SubtitlePresetMachine {

    /**
     * 初始态：空白态、预设集合为空；接线层首屏只取本态，不自带任何默认样式。
     */
    fun initial(): SubtitlePresetState = SubtitlePresetState.Empty(emptyList())

    /**
     * 纯函数校验：原始样式输入 → [PresetResolve.Valid]（夹取取整后的最终样式）或 [PresetResolve.Invalid]
     * （带原因码）。
     *
     * 校验顺序固定：字号有限性与硬边界 → 位置有限性与硬边界 → 行数硬边界 → 底色档键名查表。
     * 任一前置校验失败即返回 Invalid，不再进入后续计算；边界内的浮点字号 / 位置四舍五入取整，
     * 取整结果再按硬边界安全夹取一次（夹取口径显式落在本函数，不静默降级）。
     */
    fun resolve(raw: RawPresetStyle): PresetResolve {
        val fontError = fontError(raw.fontSp)
        if (fontError != null) {
            return PresetResolve.Invalid(
                PresetRejectReason.FontOutOfBounds(raw.fontSp, fontError),
            )
        }
        val positionError = positionError(raw.positionPercent)
        if (positionError != null) {
            return PresetResolve.Invalid(
                PresetRejectReason.PositionOutOfBounds(raw.positionPercent, positionError),
            )
        }
        if (raw.maxLines !in SubtitlePresetPolicy.MAX_LINES_MIN..SubtitlePresetPolicy.MAX_LINES_MAX) {
            return PresetResolve.Invalid(
                PresetRejectReason.LinesOutOfBounds(
                    raw.maxLines,
                    "行数上限须在 ${SubtitlePresetPolicy.MAX_LINES_MIN}–" +
                        "${SubtitlePresetPolicy.MAX_LINES_MAX} 之间，收到 ${raw.maxLines}",
                ),
            )
        }
        val backdrop = PresetBackdropKey.byName(raw.backdropName)
            ?: return PresetResolve.Invalid(
                PresetRejectReason.UnknownBackdrop(raw.backdropName ?: ""),
            )

        val fontSp = clampInt(raw.fontSp.roundToInt(), SubtitlePresetPolicy.FONT_SP_MIN, SubtitlePresetPolicy.FONT_SP_MAX)
        val positionPercent = clampInt(
            raw.positionPercent.roundToInt(),
            SubtitlePresetPolicy.POSITION_PERCENT_MIN,
            SubtitlePresetPolicy.POSITION_PERCENT_MAX,
        )
        return PresetResolve.Valid(
            PresetStyle(
                fontSp = fontSp,
                backdrop = backdrop,
                positionPercent = positionPercent,
                maxLines = raw.maxLines,
                outline = raw.outline,
            ),
        )
    }

    /**
     * 状态机归并：当前态 + 事件 → 下一态。拒绝时保留入参原态（挂在 [SubtitlePresetState.Rejected.previous]），
     * 既有预设集合与既有样式不被清空；其余分支按 [resolve] 与预设集合规则落地。
     */
    fun reduce(
        state: SubtitlePresetState,
        event: SubtitlePresetEvent,
    ): SubtitlePresetState = when (event) {
        is SubtitlePresetEvent.AdjustApply -> applyStyle(state, event.raw)
        is SubtitlePresetEvent.SaveAs -> savePreset(state, event.name)
        is SubtitlePresetEvent.Delete -> deletePreset(state, event.name)
        is SubtitlePresetEvent.Select -> selectPreset(state, event.name)
    }

    /** 手动调整应用：校验通过落 [SubtitlePresetState.Applied]（选中名清空）；非法落拒绝态并保留原态。 */
    private fun applyStyle(state: SubtitlePresetState, raw: RawPresetStyle): SubtitlePresetState {
        return when (val resolved = resolve(raw)) {
            is PresetResolve.Valid ->
                SubtitlePresetState.Applied(
                    style = resolved.style,
                    selectedName = null,
                    presets = presetsOf(state),
                )

            is PresetResolve.Invalid ->
                SubtitlePresetState.Rejected(resolved.reason, state)
        }
    }

    /** 保存预设：名校验 → 重名校验 → 追加到集合尾部（插入序稳定）；成功落 [SubtitlePresetState.SavedApplied]。 */
    private fun savePreset(state: SubtitlePresetState, name: String?): SubtitlePresetState {
        val normalized = name?.trim().orEmpty()
        if (normalized.length < SubtitlePresetPolicy.NAME_MIN_LENGTH) {
            return SubtitlePresetState.Rejected(PresetRejectReason.PresetNameBlank, state)
        }
        if (normalized.length > SubtitlePresetPolicy.NAME_MAX_LENGTH) {
            return SubtitlePresetState.Rejected(
                PresetRejectReason.PresetNameTooLong(
                    normalized,
                    "预设名须不超过 ${SubtitlePresetPolicy.NAME_MAX_LENGTH} 个代码单元，" +
                        "收到 ${normalized.length}",
                ),
                state,
            )
        }
        val style = styleOf(state)
            ?: return SubtitlePresetState.Rejected(
                PresetRejectReason.NoActiveStyle("当前态无已应用样式，无可保存快照"),
                state,
            )
        val presets = presetsOf(state)
        if (findIndex(presets, normalized) >= 0) {
            return SubtitlePresetState.Rejected(PresetRejectReason.DuplicateName(normalized), state)
        }
        val nextPresets = presets + NamedPreset(normalized, style)
        return SubtitlePresetState.SavedApplied(normalized, style, nextPresets)
    }

    /** 删除预设：条目存在则按插入序剔除；不存在落拒绝态（重复删除结果一致，幂等）。 */
    private fun deletePreset(state: SubtitlePresetState, name: String?): SubtitlePresetState {
        val normalized = name?.trim().orEmpty()
        val presets = presetsOf(state)
        val index = findIndex(presets, normalized)
        if (index < 0) {
            return SubtitlePresetState.Rejected(PresetRejectReason.PresetNotFound(normalized), state)
        }
        val remaining = presets.filterIndexed { i, _ -> i != index }
        return retainWithPresets(state, remaining)
    }

    /** 选中预设：条目存在则套用其样式快照落 [SubtitlePresetState.SavedApplied]；不存在落拒绝态。 */
    private fun selectPreset(state: SubtitlePresetState, name: String?): SubtitlePresetState {
        val normalized = name?.trim().orEmpty()
        val presets = presetsOf(state)
        val index = findIndex(presets, normalized)
        if (index < 0) {
            return SubtitlePresetState.Rejected(PresetRejectReason.PresetNotFound(normalized), state)
        }
        val preset = presets[index]
        return SubtitlePresetState.SavedApplied(preset.name, preset.style, presets)
    }

    /**
     * 以剔除后的预设集合复刻当前态：被删条目正是当前选中预设时，回落到 [SubtitlePresetState.Applied]
     * 并保留样式快照、选中名清空；拒绝态不参与集合变更，原样保留。
     */
    private fun retainWithPresets(
        state: SubtitlePresetState,
        remaining: List<NamedPreset>,
    ): SubtitlePresetState = when (state) {
        is SubtitlePresetState.Empty -> SubtitlePresetState.Empty(remaining)
        is SubtitlePresetState.Applied ->
            SubtitlePresetState.Applied(state.style, state.selectedName, remaining)

        is SubtitlePresetState.SavedApplied ->
            if (remaining.any { it.name == state.presetName }) {
                SubtitlePresetState.SavedApplied(state.presetName, state.style, remaining)
            } else {
                SubtitlePresetState.Applied(state.style, null, remaining)
            }

        is SubtitlePresetState.Rejected -> state
    }

    /** 取当前态内生效样式：拒绝态回退拒绝前状态；空白态无样式返回 null。 */
    private fun styleOf(state: SubtitlePresetState?): PresetStyle? = when (state) {
        is SubtitlePresetState.Applied -> state.style
        is SubtitlePresetState.SavedApplied -> state.style
        is SubtitlePresetState.Rejected -> styleOf(state.previous)
        is SubtitlePresetState.Empty -> null
        null -> null
    }

    /** 取当前态预设集合：拒绝态回退拒绝前状态；首屏无既有状态返回空表。 */
    private fun presetsOf(state: SubtitlePresetState?): List<NamedPreset> = when (state) {
        is SubtitlePresetState.Empty -> state.presets
        is SubtitlePresetState.Applied -> state.presets
        is SubtitlePresetState.SavedApplied -> state.presets
        is SubtitlePresetState.Rejected -> presetsOf(state.previous)
        null -> emptyList()
    }

    /** 按名线性查预设下标；区分大小写；未命中返回 -1。线性扫描保证结果不依赖 hash 序。 */
    private fun findIndex(presets: List<NamedPreset>, name: String): Int =
        presets.indexOfFirst { it.name == name }

    /** 字号 / 位置校验：合法返回 null；非法返回可读原因说明。 */
    private fun fontError(font: Double): String? = when {
        !font.isFinite() -> "字号须为有限值，收到 $font"
        font < SubtitlePresetPolicy.FONT_SP_MIN ->
            "字号须不小于 ${SubtitlePresetPolicy.FONT_SP_MIN}sp，收到 $font"
        font > SubtitlePresetPolicy.FONT_SP_MAX ->
            "字号须不大于 ${SubtitlePresetPolicy.FONT_SP_MAX}sp，收到 $font"
        else -> null
    }

    /** 位置校验：合法返回 null；非法返回可读原因说明。 */
    private fun positionError(position: Double): String? = when {
        !position.isFinite() -> "位置须为有限值，收到 $position"
        position < SubtitlePresetPolicy.POSITION_PERCENT_MIN ->
            "位置百分比须不小于 ${SubtitlePresetPolicy.POSITION_PERCENT_MIN}，收到 $position"
        position > SubtitlePresetPolicy.POSITION_PERCENT_MAX ->
            "位置百分比须不大于 ${SubtitlePresetPolicy.POSITION_PERCENT_MAX}，收到 $position"
        else -> null
    }

    /** 按硬边界安全夹取到整数闭区间；取整结果的兜底收口，不改变校验口径。 */
    private fun clampInt(value: Int, min: Int, max: Int): Int = value.coerceIn(min, max)
}
