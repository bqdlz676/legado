// W1071 戥子制秤工艺注记 · 六种兜底宿主
// 职责：六类脏/缺/极值输入归一为确定安全值；任何分支不返 null、不抛异常。
package io.legado.app.core.host.panblank

class PanBlankHost {

    // 主入口：场景键 + 三参 → 兜底模型。
    // 为什么按场景键定兜底方式：同类脏值在不同工序语义不同（缺注补默认，越界钳位）。
    fun resolve(caseKey: String, rod: Double, tare: Double, load: Double): PanBlankModel {
        // 1. 杆长归一：非有限补默认；负值/低于下限钳低；超上限钳高。
        val safeRod = normalizeRod(rod)
        // 2. 皮重归一：非有限或负值置零；超上限钳高。
        val safeTare = normalizeTare(tare)
        // 3. 称量归一：非有限或非正补默认；超上限钳高。
        val safeLoad = normalizeLoad(load)
        // 4. 兜底方式按场景键落定；未知键回落默认补值，保证不崩。
        val kind = fallbackOf(caseKey)

        return PanBlankModel(
            caseKey = caseKey,
            rawRod = rod,
            rawTare = tare,
            rawLoad = load,
            safeRod = safeRod,
            safeTare = safeTare,
            safeLoad = safeLoad,
            fallbackKind = kind,
            finite = safeRod.isFinite() && safeTare.isFinite() && safeLoad.isFinite(),
            note = "原值按 $kind 归一；安全值有限可入注，原始越界情况见 raw 字段留痕"
        )
    }

    // 六类场景一次性出注：每类用典型脏值走一遍归一，供空态自检对照。
    fun resolveAll(): List<PanBlankModel> {
        return canonicalCases().map { (key, triple) ->
            resolve(key, triple.first, triple.second, triple.third)
        }
    }

    // 典型脏值表：场景键 →（杆长，皮重，称量）；
    // 为什么单独成表：resolveAll 与测试对照共用同一组典型值，避免两处各写一套。
    fun canonicalCases(): List<Pair<String, Triple<Double, Double, Double>>> {
        return listOf(
            PanBlankCase.EMPTY_ROD to Triple(Double.NaN, 0.0, PAN_DEFAULT_LOAD),
            PanBlankCase.ZERO_TARE to Triple(PAN_DEFAULT_ROD, 0.0, PAN_DEFAULT_LOAD),
            PanBlankCase.NEG_ROD to Triple(-12.0, 0.0, PAN_DEFAULT_LOAD),
            PanBlankCase.ALL_NAN to Triple(Double.NaN, Double.NaN, Double.NaN),
            PanBlankCase.HUGE to Triple(99999.0, 0.0, 99999.0),
            PanBlankCase.TINY to Triple(0.001, 0.0, 0.0001)
        )
    }

    // 场景描述：键 → 中文名、脏值类型、归一规则；未知键给通用兜底描述。
    fun describe(caseKey: String): PanScenario {
        return when (caseKey) {
            PanBlankCase.EMPTY_ROD -> PanScenario(caseKey, "空戥杆", "缺注", "杆长缺注时补默认杆长 30 寸")
            PanBlankCase.ZERO_TARE -> PanScenario(caseKey, "零皮重", "零值", "皮重为零属正常空盘，保留零值")
            PanBlankCase.NEG_ROD -> PanScenario(caseKey, "负杆长", "越界", "负杆长钳到杆长下限 5 寸")
            PanBlankCase.ALL_NAN -> PanScenario(caseKey, "参数全 NaN", "脏值", "非有限值清零或补默认，不残留 NaN")
            PanBlankCase.HUGE -> PanScenario(caseKey, "极巨输入", "极值", "超上限值钳到量程上限")
            PanBlankCase.TINY -> PanScenario(caseKey, "极微输入", "极值", "低于下限值钳到下限，称量补默认正值")
            else -> PanScenario(caseKey, "未登记场景", "未知", "按默认补值归一，留痕待补登记")
        }
    }

    // 逐字段归一条目：杆长/皮重/称量各一条，说明原值与处置；
    // 为什么逐字段出注：兜底出问题时常是某一字段被错归，逐条留痕便于回查。
    fun fieldReport(model: PanBlankModel): List<PanFieldNote> {
        return listOf(
            PanFieldNote("杆长", model.rawRod, model.safeRod, rodAction(model.rawRod)),
            PanFieldNote("皮重", model.rawTare, model.safeTare, tareAction(model.rawTare)),
            PanFieldNote("称量", model.rawLoad, model.safeLoad, loadAction(model.rawLoad))
        )
    }

    // 返工建议：按归一方式给现场补录提示；
    // 适用条件：建议只作注记，不改变安全值。
    fun recoverAdvice(model: PanBlankModel): List<String> {
        val advices = ArrayList<String>()
        when (model.fallbackKind) {
            PanFallback.DEFAULT -> advices.add("缺注参数需现场补录实测值，默认值仅撑过空态")
            PanFallback.CLAMP_LOW -> advices.add("原值低于下限，复核量具与录入，确认是否量错单位")
            PanFallback.CLAMP_HIGH -> advices.add("原值超上限，复核量程选择，必要时换大戥")
            PanFallback.ZERO -> advices.add("脏值已清零归一，重新录入前先校验数据源")
        }
        if (!model.finite) {
            advices.add("安全值仍含非有限项，阻断入注并回退数据源排查")
        }
        return advices
    }

    // 杆长归一规则：非有限 → 默认杆长；负或低于下限 → 下限；超上限 → 上限。
    // 为什么缺注补默认而不是置零：零杆长无臂可言，默认杆长才能继续走形制注记。
    fun normalizeRod(v: Double): Double {
        if (!v.isFinite()) return PAN_DEFAULT_ROD
        if (v < PAN_MIN_ROD) return PAN_MIN_ROD
        if (v > PAN_MAX_ROD) return PAN_MAX_ROD
        return v
    }

    // 皮重归一规则：非有限或负 → 零；超上限 → 上限。
    // 皮重允许为零（空盘），所以下限就是零，不补默认。
    fun normalizeTare(v: Double): Double {
        if (!v.isFinite() || v < 0.0) return 0.0
        if (v > PAN_MAX_LOAD) return PAN_MAX_LOAD
        return v
    }

    // 称量归一规则：非有限或非正 → 默认称量；超上限 → 上限。
    // 称量必须为正，故零值也要补默认，不能留零。
    fun normalizeLoad(v: Double): Double {
        if (!v.isFinite() || v <= 0.0) return PAN_DEFAULT_LOAD
        if (v > PAN_MAX_LOAD) return PAN_MAX_LOAD
        return v
    }

    // 是否登记在六类全集内：未登记键仍兜底出注，但标记为待补登记。
    fun isCanonical(caseKey: String): Boolean {
        return PanBlankCase.ALL.contains(caseKey)
    }

    // 场景键 → 兜底方式；未知键回落 DEFAULT，避免台账出现空方式。
    private fun fallbackOf(caseKey: String): String {
        return when (caseKey) {
            PanBlankCase.EMPTY_ROD -> PanFallback.DEFAULT
            PanBlankCase.ZERO_TARE -> PanFallback.ZERO
            PanBlankCase.NEG_ROD -> PanFallback.CLAMP_LOW
            PanBlankCase.ALL_NAN -> PanFallback.ZERO
            PanBlankCase.HUGE -> PanFallback.CLAMP_HIGH
            PanBlankCase.TINY -> PanFallback.CLAMP_LOW
            else -> PanFallback.DEFAULT
        }
    }

    // 杆长处置文案：与 normalizeRod 分支对应，供字段报告落字。
    private fun rodAction(v: Double): String {
        return when {
            !v.isFinite() -> "补默认"
            v < PAN_MIN_ROD -> "钳低"
            v > PAN_MAX_ROD -> "钳高"
            else -> "保留"
        }
    }

    // 皮重处置文案：与 normalizeTare 分支对应。
    private fun tareAction(v: Double): String {
        return when {
            !v.isFinite() || v < 0.0 -> "置零"
            v > PAN_MAX_LOAD -> "钳高"
            else -> "保留"
        }
    }

    // 称量处置文案：与 normalizeLoad 分支对应。
    private fun loadAction(v: Double): String {
        return when {
            !v.isFinite() || v <= 0.0 -> "补默认"
            v > PAN_MAX_LOAD -> "钳高"
            else -> "保留"
        }
    }
}
