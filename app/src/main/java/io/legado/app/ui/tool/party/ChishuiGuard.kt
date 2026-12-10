package io.legado.app.ui.tool.party

/**
 * D19 · 四渡赤水反事实推演合规闸门（清单 D19 ③；路线 §7.3 / §7.4；拍板口径：推演仅四渡赤水特例）。
 *
 * 硬规则：
 * 1. 推演结论必须逐字带标注 [DISCLAIMER]，缺标注的反事实结论不允许展示；
 * 2. 场景 phase 恰为 4 个（一渡 ~ 四渡赤水）；
 * 3. 各方兵力未核到明载数值时留 null，不填估算值；
 * 4. 其余 16 段长征不进入本闸门（见 [MarchRoute.isCounterfactual]）。
 *
 * 结算内核（A* / 规则意图 / 兰彻斯特）复用 U12 `crossing/engine`，本件只做场景数据与标注校验。
 */
object ChishuiGuard {

    /** 固定标注原文，与 assets `chishui_phases.json` disclaimer 逐字相等。 */
    const val DISCLAIMER = "推演非史实、仅战术探讨"

    const val PHASE_COUNT = 4

    data class ChishuiArmy(
        val id: String?,
        val name: String,
        val side: String,
        val strength: String?,
        val objective: String?,
    )

    data class ChishuiPhase(
        val name: String,
        val crossings: List<String>,
        val armies: List<ChishuiArmy>,
    )

    data class ChishuiScenario(
        val sides: List<String>,
        val phases: List<ChishuiPhase>,
        val disclaimer: String,
    )

    data class GuardResult(
        val ok: Boolean,
        val reasons: List<String>,
    )

    fun parse(raw: Map<String, Any?>): ChishuiScenario? {
        val sides = PartyMaps.list(raw, "sides").mapNotNull { side ->
            PartyMaps.str(side as? Map<String, Any?> ?: return@mapNotNull null, "name")
        }
        val phases = PartyMaps.list(raw, "phases").mapNotNull { phaseRaw ->
            val phase = phaseRaw as? Map<String, Any?> ?: return@mapNotNull null
            val name = PartyMaps.str(phase, "name") ?: return@mapNotNull null
            val armies = PartyMaps.list(phase, "armies").mapNotNull { armyRaw ->
                val army = armyRaw as? Map<String, Any?> ?: return@mapNotNull null
                ChishuiArmy(
                    id = PartyMaps.str(army, "id"),
                    name = PartyMaps.str(army, "name") ?: return@mapNotNull null,
                    side = PartyMaps.str(army, "side") ?: return@mapNotNull null,
                    strength = PartyMaps.str(army, "strength"),
                    objective = PartyMaps.str(army, "objective"),
                )
            }
            ChishuiPhase(name = name, crossings = PartyMaps.strList(phase, "crossings"), armies = armies)
        }
        return ChishuiScenario(
            sides = sides,
            phases = phases,
            disclaimer = PartyMaps.str(raw, "disclaimer").orEmpty(),
        )
    }

    /** 场景数据校验：标注逐字一致 + phase 数量与命名齐备；任一不满足即不通过。 */
    fun validate(scenario: ChishuiScenario): GuardResult {
        val reasons = mutableListOf<String>()
        if (scenario.disclaimer != DISCLAIMER) {
            reasons += "推演标注与固定原文不符：应为「$DISCLAIMER」"
        }
        if (scenario.phases.size != PHASE_COUNT) {
            reasons += "phase 数量应为 $PHASE_COUNT，实际 ${scenario.phases.size}"
        }
        scenario.phases.forEachIndexed { index, phase ->
            if (phase.name.isBlank()) reasons += "第 ${index + 1} 段 phase 缺名称"
        }
        return GuardResult(ok = reasons.isEmpty(), reasons = reasons)
    }

    /** 展示闸门：反事实结论文案必须携带非史实标注，否则调用侧不得渲染。 */
    fun conclusionLabelPresent(text: String?): Boolean =
        !text.isNullOrBlank() && DISCLAIMER in text
}
