package io.legado.app.core.host.anneallehrblank

/**
 * 六种兜底宿主。
 * 主线：原始输入进 → 缺陷归类 → 逐字段归一化到可行区间 → 确定结果快照出。
 * 任何路径都不抛异常、不返 null；归一化字段恒在 [MIN, MAX] 或兜底默认值上。
 */
class AnneallehrblankHost {

    private val stats = AnneallehrblankStats()

    /**
     * 只读累计计数快照；接线观测走这里。
     * 为什么只暴露快照类型：内部统计可变，外露引用会让接线侧误改累计口径。
     */
    val snapshot: AnneallehrblankStats
        get() = stats

    /**
     * 兜底主入口：先归类缺陷，再把三个数值字段分别归一化。
     * 归类与归一化分离的理由：归类决定台账标注，归一化决定下游可用口径，
     * 两者互不覆盖，便于事后回查是哪一类缺陷触发的兜底。
     */
    fun guard(input: BlankInput): BlankResult {
        stats.recordEvent()
        val defect = classify(input)
        val normMass = normalize(
            input.massG,
            BlankBounds.MASS_MIN,
            BlankBounds.MASS_MAX,
            BlankBounds.FALLBACK_MASS
        )
        val normWall = normalize(
            input.wallMm,
            BlankBounds.WALL_MIN,
            BlankBounds.WALL_MAX,
            BlankBounds.FALLBACK_WALL
        )
        val normDiam = normalize(
            input.diameterMm,
            BlankBounds.DIAM_MIN,
            BlankBounds.DIAM_MAX,
            BlankBounds.FALLBACK_DIAM
        )
        val fallbackApplied = defect != BlankDefect.OK
        val result = BlankResult(
            defect.code,
            defect.label,
            normMass.value,
            normWall.value,
            normDiam.value,
            normMass.state,
            normWall.state,
            normDiam.state,
            fallbackApplied,
            messageOf(defect),
            defect == BlankDefect.OK
        )
        stats.record(result)
        return result
    }

    /**
     * 缺陷归类，优先级自上而下先命中先返回：
     * 空料坯 → 全 NaN → 零壁厚 → 负料团重 → 极巨 → 极微 → 正常。
     * 为什么空料坯最先：料坯未录入时其余字段无工艺含义，后续归类失去参照。
     */
    private fun classify(input: BlankInput): BlankDefect {
        if (!input.present) return BlankDefect.EMPTY_PARISON
        if (input.massG.isNaN() && input.wallMm.isNaN() && input.diameterMm.isNaN()) {
            return BlankDefect.ALL_NAN
        }
        if (input.wallMm == 0.0) return BlankDefect.ZERO_WALL
        if (input.massG < 0.0) return BlankDefect.NEGATIVE_MASS
        if (input.massG > BlankBounds.MASS_MAX ||
            input.wallMm > BlankBounds.WALL_MAX ||
            input.diameterMm > BlankBounds.DIAM_MAX
        ) {
            return BlankDefect.HUGE
        }
        if (input.massG < BlankBounds.MASS_MIN ||
            input.wallMm < BlankBounds.WALL_MIN ||
            input.diameterMm < BlankBounds.DIAM_MIN
        ) {
            return BlankDefect.TINY
        }
        // 混合 NaN / Inf 走到这里：区间比较对 NaN 静默失败，
        // 用有限性检查收口，归入极巨兜底，归一化时换默认值。
        if (!input.massG.isFinite() || !input.wallMm.isFinite() || !input.diameterMm.isFinite()) {
            return BlankDefect.HUGE
        }
        return BlankDefect.OK
    }

    /**
     * 单字段归一化：非有限数换兜底默认值，低于下限钳到下限，高于上限钳到上限。
     * 数值与状态成对返回：下游不只看数值，还能知道该字段是原值还是兜底产物。
     * 适用条件：三个工艺字段同口径；兜底默认值本身落在可行区间内。
     */
    private fun normalize(value: Double, min: Double, max: Double, fallback: Double): FieldNorm {
        if (!value.isFinite()) return FieldNorm(fallback, FieldState.FALLBACK)
        if (value < min) return FieldNorm(min, FieldState.CLAMP_MIN)
        if (value > max) return FieldNorm(max, FieldState.CLAMP_MAX)
        return FieldNorm(value, FieldState.OK)
    }

    /**
     * 逐字段状态拼接待修报告；供台账回查每个数值的来源口径。
     * 为什么数值与状态成对列出：单看归一化数值分不清是原值还是兜底产物，台账须连同状态留痕。
     */
    fun repairReport(result: BlankResult): String {
        return "料重=${result.normalizedMassG}(${result.massState.label}) " +
            "壁厚=${result.normalizedWallMm}(${result.wallState.label}) " +
            "直径=${result.normalizedDiameterMm}(${result.diamState.label})"
    }

    /** 缺陷说明文案；与枚举标签对齐，供日志与台账展示。 */
    private fun messageOf(defect: BlankDefect): String {
        return when (defect) {
            BlankDefect.OK -> "入参在可行区间内"
            BlankDefect.EMPTY_PARISON -> "料坯未录入，按兜底默认口径出件"
            BlankDefect.ZERO_WALL -> "壁厚为零，按兜底壁厚出件"
            BlankDefect.NEGATIVE_MASS -> "料团重为负，按下限料重出件"
            BlankDefect.ALL_NAN -> "参数全为 NaN，按兜底默认口径出件"
            BlankDefect.HUGE -> "参数超上限，钳到上限出件"
            BlankDefect.TINY -> "参数低于下限，钳到下限出件"
        }
    }

    /**
     * 批量口径：逐条独立兜底，单条缺陷不拖累其余条目。
     * 适用条件：上游一批料坯台账入库前清洗；结果顺序与入参一一对应。
     */
    fun batchGuard(inputs: List<BlankInput>): List<BlankResult> {
        return inputs.map { guard(it) }
    }

    /**
     * 缺陷处置指引；按结果上的缺陷 code 反查枚举，保证指引与归类对齐。
     * 为什么按 code 反查：结果只带 code 落库，指引由 code 回枚举取，避免两处各存一份类别名。
     */
    fun guide(result: BlankResult): String {
        stats.recordGuide()
        var defect = BlankDefect.OK
        for (candidate in BlankDefect.values()) {
            if (candidate.code == result.code) {
                defect = candidate
                break
            }
        }
        return DefectGuide.of(defect)
    }

    /**
     * 归一化后几何相容性复核：壁厚必须小于直径。
     * 六类兜底归一化后仍可能给出临界口径，此标记供下游决定是否二次退回。
     */
    fun consistent(result: BlankResult): Boolean {
        return result.normalizedWallMm < result.normalizedDiameterMm
    }

    /**
     * 结果一句话摘要；正常条目附归一化口径，缺陷条目只回说明。
     * 为什么缺陷不列数值：兜底值只供下游计算，注记层列原值口径会把残误与正常料混读。
     */
    fun describe(result: BlankResult): String {
        if (!result.valid) {
            return "${result.defectName}：${result.message}"
        }
        return "正常：料重 ${result.normalizedMassG} g，壁厚 ${result.normalizedWallMm} mm"
    }
}
