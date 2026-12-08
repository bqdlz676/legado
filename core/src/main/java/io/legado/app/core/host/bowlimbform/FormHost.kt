package io.legado.app.core.host.bowlimbform

/**
 * 弓臂形制核算执行层（form 包）。
 * 设计约束：纯函数、无平台依赖、越界走 [FormCode] 错误码而非异常；同一入参重复调用结果一致。
 */
class FormHost {

    /**
     * 对单件形制核算张力、蓄能与有效射程。
     * 校验顺序固定为：脏数（NaN/无穷）→ 弓臂 → 反曲 → 弦长；先判脏数是因为
     * 后续区间比较遇到 NaN 会全部静默落负，必须先拦住，避免错误码被区间判断吞掉。
     */
    fun evaluate(input: FormInput): FormResult {
        val dirty = detectDirty(input)
        if (dirty != null) {
            return fallback(dirty, "入参不可参与四则运算：${dirty.name}")
        }
        val limbCode = checkLimb(input.limbLengthCm)
        if (limbCode != FormCode.OK) {
            return fallback(limbCode, "弓臂长 ${input.limbLengthCm} 厘米越界")
        }
        val reflexCode = checkReflex(input.reflexCm)
        if (reflexCode != FormCode.OK) {
            return fallback(reflexCode, "反曲量 ${input.reflexCm} 厘米非法")
        }
        val stringCode = checkString(input.stringLengthCm)
        if (stringCode != FormCode.OK) {
            return fallback(stringCode, "弦长 ${input.stringLengthCm} 厘米越界")
        }
        val tension = computeTension(input)
        val energy = computeEnergy(input.limbLengthCm, tension)
        val range = computeRange(tension, input.reflexCm)
        return FormResult(
            tensionKgf = round3(tension),
            storedEnergyJ = round3(energy),
            effectiveRangeM = round3(range),
            code = FormCode.OK,
            note = "弓臂 ${input.limbLengthCm}cm，反曲 ${input.reflexCm}cm，弦长 ${input.stringLengthCm}cm"
        )
    }

    /**
     * 批量核算。批量只做顺序映射，不做并行：礼射台账量级小，顺序写死便于复盘复算。
     */
    fun evaluateBatch(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { evaluate(it) }
    }

    /**
     * 逐字段校验注记。三个字段各出一条 [FormCheck]，通过与否与原因分开记，
     * 台账可据此定位是哪一项录入失真，而不是只看到一个总错误码。
     */
    fun inspect(input: FormInput): List<FormCheck> {
        val limbCheck = FormCheck(
            field = "弓臂长",
            ok = checkLimb(input.limbLengthCm) == FormCode.OK,
            reason = if (checkLimb(input.limbLengthCm) == FormCode.OK) "" else "弓臂长越界"
        )
        val reflexCheck = FormCheck(
            field = "反曲量",
            ok = checkReflex(input.reflexCm) == FormCode.OK,
            reason = if (checkReflex(input.reflexCm) == FormCode.OK) "" else "反曲量非法"
        )
        val stringCheck = FormCheck(
            field = "弦长",
            ok = checkString(input.stringLengthCm) == FormCode.OK,
            reason = if (checkString(input.stringLengthCm) == FormCode.OK) "" else "弦长越界"
        )
        return listOf(limbCheck, reflexCheck, stringCheck)
    }

    /**
     * 弦臂比：弦长除以弓臂长。比值是张力公式的几何余量项，
     * 单独导出供台账复核张紧程度；弓臂为 0 时记 0.0，不除零。
     */
    fun chordRatio(input: FormInput): Double {
        if (input.limbLengthCm == 0.0) return 0.0
        return round3(input.stringLengthCm / input.limbLengthCm)
    }

    /**
     * 单件张力折算到每厘米弓臂。用于比较不同臂长弓的单位臂储能，
     * 张力为 0 时记 0.0，避免除零。
     */
    fun tensionPerCm(input: FormInput): Double {
        val result = evaluate(input)
        if (input.limbLengthCm == 0.0) return 0.0
        return round3(result.tensionKgf / input.limbLengthCm)
    }

    /** 批量成功率：成功条目占全部条目比例；空台账记 0.0；分母取全部条目，失败条目也计入分母，避免用成功子集自抬比例。 */
    fun batchSuccessRate(inputs: List<FormInput>): Double {
        if (inputs.isEmpty()) return 0.0
        val results = evaluateBatch(inputs)
        val success = results.count { it.code == FormCode.OK }
        return round3(success.toDouble() / results.size)
    }

    /** 脏数探测：任一字段为 NaN 或无穷即返回对应错误码；全有限返回 null */
    private fun detectDirty(input: FormInput): FormCode? {
        if (anyNaN(input.limbLengthCm, input.reflexCm, input.stringLengthCm)) {
            return FormCode.INPUT_NAN
        }
        if (anyInfinite(input.limbLengthCm, input.reflexCm, input.stringLengthCm)) {
            return FormCode.INPUT_INFINITE
        }
        return null
    }

    /** 弓臂区间校验：下限之上、上限之内才算合法，区间为闭区间 */
    private fun checkLimb(limb: Double): FormCode {
        return if (limb < FormSpec.LIMB_MIN_CM || limb > FormSpec.LIMB_MAX_CM) {
            FormCode.LIMB_OUT_OF_RANGE
        } else {
            FormCode.OK
        }
    }

    /** 反曲区间校验：负值允许到顺直下限，超出即装配失真，按非法处理 */
    private fun checkReflex(reflex: Double): FormCode {
        return if (reflex < FormSpec.REFLEX_MIN_CM || reflex > FormSpec.REFLEX_MAX_CM) {
            FormCode.REFLEX_INVALID
        } else {
            FormCode.OK
        }
    }

    /** 弦长区间校验：弦长决定张紧余量，过短过长都无法形成有效张力 */
    private fun checkString(string: Double): FormCode {
        return if (string < FormSpec.STRING_MIN_CM || string > FormSpec.STRING_MAX_CM) {
            FormCode.STRING_OUT_OF_RANGE
        } else {
            FormCode.OK
        }
    }

    /**
     * 张力估算。几何余量取弦长与弓臂长的比值，夹在 0.4–1.2 之间：
     * 比值过小说明弦短绷死、过大说明弦松卸力，夹断是为了避免极端比值把张力推到荒谬量级。
     * 反曲按 30cm 归一放大反曲储能效应，适用传统弓形注记，不适用现代滑轮弓。
     */
    private fun computeTension(input: FormInput): Double {
        val ratio = clamp(input.stringLengthCm / input.limbLengthCm, FormSpec.RATIO_MIN, FormSpec.RATIO_MAX)
        val reflexBoost = 1.0 + input.reflexCm / FormSpec.REFLEX_DIVISOR
        return FormSpec.TENSION_K * input.limbLengthCm * reflexBoost * ratio
    }

    /**
     * 蓄能估算。等效拉距用弓臂长折算成米（厘米/100），弹性蓄能取拉力·拉距的折半量级；
     * 张力为 0 时蓄能自然为 0，不需要额外分支兜底。
     */
    private fun computeEnergy(limb: Double, tension: Double): Double {
        val drawMeters = limb / 100.0
        return FormSpec.ENERGY_K * tension * drawMeters
    }

    /**
     * 有效射程估算。张力为主放大项，反曲作次级增益；结果夹在 [RANGE_MIN, RANGE_MAX]，
     * 保证任何合法输入都落在器物注记区间内，不出现负射程或超巨射程。
     */
    private fun computeRange(tension: Double, reflex: Double): Double {
        val reflexGain = 1.0 + reflex / 50.0
        val raw = FormSpec.RANGE_K * tension * reflexGain
        return clamp(raw, FormSpec.RANGE_MIN_M, FormSpec.RANGE_MAX_M)
    }

    /** 失败兜底：数值字段回 0.0，错误码与注记保留，对象本身绝不返回 null */
    private fun fallback(code: FormCode, note: String): FormResult {
        return FormResult(
            tensionKgf = 0.0,
            storedEnergyJ = 0.0,
            effectiveRangeM = 0.0,
            code = code,
            note = note
        )
    }

    /** 多值 NaN 探测：任一为 NaN 即脏数，NaN 比较自身为假，不能用 == 判 */
    private fun anyNaN(vararg values: Double): Boolean {
        return values.any { it.isNaN() }
    }

    /** 多值无穷探测：正负无穷都视为非法，礼射口径不接受无限量纲 */
    private fun anyInfinite(vararg values: Double): Boolean {
        return values.any { it.isInfinite() }
    }

    /** 通用夹取：下界小于上界时使用，越界截断而非外推 */
    private fun clamp(value: Double, low: Double, high: Double): Double {
        return when {
            value < low -> low
            value > high -> high
            else -> value
        }
    }

    /** 三位小数修约：台账注记保留到克与厘米量级即可，多写小数是噪声 */
    private fun round3(value: Double): Double {
        return Math.round(value * 1000.0) / 1000.0
    }
}
