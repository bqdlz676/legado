package io.legado.app.core.host.flattenblank

/**
 * 熨平三种空态（温度为 0 / 页数为 0 / 压力非法）的文案键与建议判定入口（纯 JVM）。
 * 优先级：压力非法 → 温度为 0 → 页数为 0 → None；时间不涉及时钟。
 */
class FlattenBlankHost {

    private val maxPressure = 1000

    /** 主文案键：i18n 层按键取词，本层不内嵌展示文案。 */
    fun messageKeyOf(kind: FlattenBlankKind): String = when (kind) {
        FlattenBlankKind.TempZero -> "flatten.blank.tempzero"
        FlattenBlankKind.PagesZero -> "flatten.blank.pageszero"
        FlattenBlankKind.PressureIllegal -> "flatten.blank.pressureillegal"
        FlattenBlankKind.None -> "flatten.blank.none"
    }

    /** 提示文案键：跟随主文案的次级引导词。 */
    fun hintKeyOf(kind: FlattenBlankKind): String = when (kind) {
        FlattenBlankKind.TempZero -> "flatten.blank.hint.tempzero"
        FlattenBlankKind.PagesZero -> "flatten.blank.hint.pageszero"
        FlattenBlankKind.PressureIllegal -> "flatten.blank.hint.pressureillegal"
        FlattenBlankKind.None -> "flatten.blank.hint.none"
    }

    /** 兜底建议：非法压力给出取值区间；温度或页数为 0 给起步动作。 */
    fun suggestionOf(
        kind: FlattenBlankKind,
        temperature: Int,
        pages: Int,
        pressure: Int,
    ): String = when (kind) {
        FlattenBlankKind.TempZero -> "先把熨烫温度调到起步档位，再贴着纸面慢慢走。"
        FlattenBlankKind.PagesZero -> "先放入待熨平的书页，施压才有受力对象。"
        FlattenBlankKind.PressureIllegal -> "压力 $pressure 超出 0 到 $maxPressure 区间，请重新取值。"
        FlattenBlankKind.None -> "温度、页数与压力齐备，继续保持当前节奏。"
    }

    /**
     * 判定空态。
     * 非法条件：压力越界（小于 0 或大于 1000），或温度、页数为负 → PressureIllegal 记 Failed；
     * 温度为 0 → TempZero；页数为 0 → PagesZero；其余 → None 记 Ready。
     * 优先级自上而下先命中先归，避免同一组入参被多类同时认领、文案键互相打架。
     */
    fun classify(temperature: Int, pages: Int, pressure: Int): FlattenBlankModel {
        val illegal = pressure < 0 || pressure > maxPressure || temperature < 0 || pages < 0
        val kind = when {
            illegal -> FlattenBlankKind.PressureIllegal
            temperature == 0 -> FlattenBlankKind.TempZero
            pages == 0 -> FlattenBlankKind.PagesZero
            else -> FlattenBlankKind.None
        }
        val state = when (kind) {
            FlattenBlankKind.PressureIllegal -> FlattenBlankState.Failed
            FlattenBlankKind.TempZero, FlattenBlankKind.PagesZero -> FlattenBlankState.Empty
            FlattenBlankKind.None -> FlattenBlankState.Ready
        }
        return FlattenBlankModel(
            kind = kind,
            messageKey = messageKeyOf(kind),
            hintKey = hintKeyOf(kind),
            suggestion = suggestionOf(kind, temperature, pages, pressure),
            temperature = temperature,
            pages = pages,
            pressure = pressure,
            state = state,
        )
    }
}
