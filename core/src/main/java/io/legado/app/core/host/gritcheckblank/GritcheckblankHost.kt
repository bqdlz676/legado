package io.legado.app.core.host.gritcheckblank

/**
 * 六种异常形制兜底入口。
 * 职责：识别空碾槽、零槽口宽、负碾轮径、全 NaN、极巨、极微六种输入，
 * 每种都返回确定的回填对象；正常输入原样回写；并提供逐字段体检记录。
 * 约定：全程不抛异常，结果字段恒为有限正数，绝不返回 null。
 */
class GritcheckblankHost {

    /** 单条兜底判定：按优先级逐级识别，命中即回填安全值并留注记。 */
    fun resolve(input: BlankInput): BlankOutcome {
        val length = input.lengthCm
        val width = input.mouthWidthCm
        val diameter = input.rollerDiameterCm

        // 优先级 1：全 NaN（含单字段 NaN）。NaN 无法参与区间比较，
        // 留到后续大小判断会静默落空，因此先并入本档兜底，注记标明缺参。
        if (length.isNaN() || width.isNaN() || diameter.isNaN()) {
            return defaultOutcome(BlankMode.ALL_NAN, "形制参数含 NaN，按缺参回填中型槽默认值")
        }
        // 优先级 2：空碾槽。槽长非正视为无槽，投料与碾磨均无从谈起。
        if (length <= 0.0) {
            return defaultOutcome(BlankMode.EMPTY_TROUGH, "槽长非正，按空碾槽回填中型槽默认值")
        }
        // 优先级 3：零槽口宽。槽口封死无法铺料，与空槽分档便于台账分别统计。
        if (width == 0.0) {
            return defaultOutcome(BlankMode.ZERO_MOUTH, "槽口宽为零，按封槽回填中型槽默认值")
        }
        // 优先级 4：负碾轮径。直径为负在几何上无意义，单列档级提示数据录入方向错误。
        if (diameter < 0.0) {
            return defaultOutcome(BlankMode.NEGATIVE_ROLLER, "碾轮径为负，按方向录入错误回填中型轮默认值")
        }
        // 优先级 5：极巨。任一参数超上限，超界项钳到上限，其余项保留原值。
        if (length > BlankLimits.MAX_LENGTH_CM || width > BlankLimits.MAX_WIDTH_CM ||
            diameter > BlankLimits.MAX_DIAMETER_CM
        ) {
            return BlankOutcome(
                mode = BlankMode.OVERSIZED,
                recovered = true,
                safeLength = clampLength(length),
                safeWidth = clampWidth(width),
                safeDiameter = clampDiameter(diameter),
                note = "参数超上限，按上限钳制回填"
            )
        }
        // 优先级 6：极微。任一参数低于下限（已排除非正与 NaN），欠量项钳到下限。
        if (length < BlankLimits.MIN_LENGTH_CM || width < BlankLimits.MIN_WIDTH_CM ||
            diameter < BlankLimits.MIN_DIAMETER_CM
        ) {
            return BlankOutcome(
                mode = BlankMode.UNDERSIZED,
                recovered = true,
                safeLength = clampLength(length),
                safeWidth = clampWidth(width),
                safeDiameter = clampDiameter(diameter),
                note = "参数低于下限，按下限钳制回填"
            )
        }
        // 正常态：原值回写，recovered=false，安全量即原参数。
        return BlankOutcome(
            mode = BlankMode.NORMAL,
            recovered = false,
            safeLength = length,
            safeWidth = width,
            safeDiameter = diameter,
            note = "形制参数落在工艺区间"
        )
    }

    /** 批量兜底：逐条走 resolve，空输入表回空列表，不抛异常。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankOutcome> {
        return inputs.map { resolve(it) }
    }

    /** 正常态快判：三字段都落在区间内才算正常，供录入口即时提示，不回填。 */
    fun isNormal(input: BlankInput): Boolean {
        return resolve(input).mode == BlankMode.NORMAL
    }

    /** 中型槽默认输入：录入口缺参时可先用这套占位值跑通流程，再回数据源复核。 */
    fun defaultInput(): BlankInput {
        return BlankInput(
            lengthCm = BlankLimits.DEFAULT_LENGTH_CM,
            mouthWidthCm = BlankLimits.DEFAULT_WIDTH_CM,
            rollerDiameterCm = BlankLimits.DEFAULT_DIAMETER_CM
        )
    }

    /**
     * 体检汇总文本：把非 OK 字段拼成一句复核提示；全部正常回固定结语。
     * 文本只作注记展示，不参与兜底判定，字段顺序与 diagnose 保持一致。
     */
    fun diagnosisSummary(diagnoses: List<FieldDiagnosis>): String {
        val problems = diagnoses.filter { it.status != FieldStatus.OK }
        if (problems.isEmpty()) return "三项形制参数均在区间内"
        return problems.joinToString("；") { "${it.fieldName}${statusLabel(it.status)}" }
    }

    /** 字段状态中文称谓：与 FieldStatus 一一对应，避免注记里出现枚举原名。 */
    private fun statusLabel(status: FieldStatus): String = when (status) {
        FieldStatus.OK -> "正常"
        FieldStatus.MISSING -> "缺参待补"
        FieldStatus.ZERO -> "取值为零"
        FieldStatus.NEGATIVE -> "方向为负"
        FieldStatus.OVER -> "超出上限"
        FieldStatus.UNDER -> "低于下限"
    }

    /**
     * 逐字段体检：把槽长、槽口宽、轮径分别标注状态并回填安全值。
     * 用于录入口逐项提示；字段顺序固定为槽长、槽口宽、轮径，不随枚举漂移。
     */
    fun diagnose(input: BlankInput): List<FieldDiagnosis> {
        return listOf(
            diagnoseField(
                BlankLimits.FIELD_LENGTH, input.lengthCm,
                BlankLimits.MIN_LENGTH_CM, BlankLimits.MAX_LENGTH_CM, BlankLimits.DEFAULT_LENGTH_CM
            ),
            diagnoseField(
                BlankLimits.FIELD_WIDTH, input.mouthWidthCm,
                BlankLimits.MIN_WIDTH_CM, BlankLimits.MAX_WIDTH_CM, BlankLimits.DEFAULT_WIDTH_CM
            ),
            diagnoseField(
                BlankLimits.FIELD_DIAMETER, input.rollerDiameterCm,
                BlankLimits.MIN_DIAMETER_CM, BlankLimits.MAX_DIAMETER_CM, BlankLimits.DEFAULT_DIAMETER_CM
            )
        )
    }

    /** 单字段体检：按 NaN → 零 → 负 → 超巨 → 极微 → 正常 的顺序判状态并给安全值。 */
    private fun diagnoseField(name: String, raw: Double, min: Double, max: Double, default: Double): FieldDiagnosis {
        val status = when {
            raw.isNaN() -> FieldStatus.MISSING
            raw == 0.0 -> FieldStatus.ZERO
            raw < 0.0 -> FieldStatus.NEGATIVE
            raw > max -> FieldStatus.OVER
            raw < min -> FieldStatus.UNDER
            else -> FieldStatus.OK
        }
        val safe = when (status) {
            FieldStatus.OK -> raw
            FieldStatus.OVER -> max
            FieldStatus.UNDER -> min
            else -> default
        }
        return FieldDiagnosis(fieldName = name, status = status, rawValue = raw, safeValue = safe)
    }

    /** 中型槽默认回填结果：缺参、空槽、零口、负轮四类统一回这套默认值。 */
    private fun defaultOutcome(mode: BlankMode, note: String): BlankOutcome {
        return BlankOutcome(
            mode = mode,
            recovered = true,
            safeLength = BlankLimits.DEFAULT_LENGTH_CM,
            safeWidth = BlankLimits.DEFAULT_WIDTH_CM,
            safeDiameter = BlankLimits.DEFAULT_DIAMETER_CM,
            note = note
        )
    }

    /** 槽长钳制：超上限回上限，低于下限回下限，NaN/非正回默认值。 */
    private fun clampLength(value: Double): Double {
        if (value.isNaN() || value <= 0.0) return BlankLimits.DEFAULT_LENGTH_CM
        return value.coerceIn(BlankLimits.MIN_LENGTH_CM, BlankLimits.MAX_LENGTH_CM)
    }

    /** 槽口宽钳制：口径同槽长，默认值取中型槽口宽。 */
    private fun clampWidth(value: Double): Double {
        if (value.isNaN() || value <= 0.0) return BlankLimits.DEFAULT_WIDTH_CM
        return value.coerceIn(BlankLimits.MIN_WIDTH_CM, BlankLimits.MAX_WIDTH_CM)
    }

    /** 轮径钳制：口径同槽长，默认值取中型轮径。 */
    private fun clampDiameter(value: Double): Double {
        if (value.isNaN() || value <= 0.0) return BlankLimits.DEFAULT_DIAMETER_CM
        return value.coerceIn(BlankLimits.MIN_DIAMETER_CM, BlankLimits.MAX_DIAMETER_CM)
    }
}
