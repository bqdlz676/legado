package io.legado.app.core.host.heatblank

/**
 * 三种空态（无数据 / 全零 / 目标为 0）的文案键与建议判定入口（纯 JVM）。
 * 优先级：NoData → TargetZero → AllZero → None；时间由 nowMs 入参给出，不取时钟。
 */
class HeatBlankHost {

    /** 主文案键：i18n 层按键取词，本层不内嵌展示文案。 */
    fun messageKeyOf(kind: HeatBlankKind): String = when (kind) {
        HeatBlankKind.None -> "heat.blank.none"
        HeatBlankKind.NoData -> "heat.blank.nodata"
        HeatBlankKind.AllZero -> "heat.blank.allzero"
        HeatBlankKind.TargetZero -> "heat.blank.targetzero"
    }

    /** 提示文案键：跟随主文案的次级引导词。 */
    fun hintKeyOf(kind: HeatBlankKind): String = when (kind) {
        HeatBlankKind.None -> "heat.blank.hint.none"
        HeatBlankKind.NoData -> "heat.blank.hint.nodata"
        HeatBlankKind.AllZero -> "heat.blank.hint.allzero"
        HeatBlankKind.TargetZero -> "heat.blank.hint.targetzero"
    }

    /** 兜底建议：目标为 0 时提示先设目标；其余按空态给起步动作。 */
    fun suggestionOf(kind: HeatBlankKind, target: Int): String = when (kind) {
        HeatBlankKind.None -> "继续保持当前阅读节奏。"
        HeatBlankKind.NoData -> "打开一本书读第一段，热力格就会亮起。"
        HeatBlankKind.AllZero -> "今天先读一小段短文，把空白格填成暖色。"
        HeatBlankKind.TargetZero -> "在目标设置里填入每日字数（当前目标 $target），热力才有对照。"
    }

    /**
     * 判定空态。
     * 非法（entryCount/zeroCount/target/nowMs 为负，或 zeroCount > entryCount）→ Failed；
     * 命中空态 → Empty；非空且无空白日 → Ready；非空但混有空白日 → Degraded。
     * 优先级按 NoData→TargetZero→AllZero→None 逐级收口，先命中先返回，避免多态同时命中互相覆盖。
     */
    fun classify(entryCount: Int, zeroCount: Int, target: Int, nowMs: Long): HeatBlankModel {
        if (nowMs < 0 || entryCount < 0 || zeroCount < 0 || target < 0 || zeroCount > entryCount) {
            return HeatBlankModel(
                kind = HeatBlankKind.None,
                messageKey = messageKeyOf(HeatBlankKind.None),
                hintKey = hintKeyOf(HeatBlankKind.None),
                suggestion = "",
                entryCount = entryCount,
                zeroCount = zeroCount,
                target = target,
                state = HeatBlankState.Failed,
            )
        }
        val kind = when {
            entryCount == 0 -> HeatBlankKind.NoData
            target == 0 -> HeatBlankKind.TargetZero
            zeroCount == entryCount -> HeatBlankKind.AllZero
            else -> HeatBlankKind.None
        }
        val state = when (kind) {
            HeatBlankKind.None -> if (zeroCount == 0) HeatBlankState.Ready else HeatBlankState.Degraded
            HeatBlankKind.NoData, HeatBlankKind.AllZero, HeatBlankKind.TargetZero -> HeatBlankState.Empty
        }
        return HeatBlankModel(
            kind = kind,
            messageKey = messageKeyOf(kind),
            hintKey = hintKeyOf(kind),
            suggestion = suggestionOf(kind, target),
            entryCount = entryCount,
            zeroCount = zeroCount,
            target = target,
            state = state,
        )
    }
}
