package io.legado.app.core.host.tuningpegblank


/**
 * 空态兜底主机：六类异常输入归成确定记录，安全值收拢到合法区间。
 * 归类顺序有优先级：全 NaN 最先判，其次空琴体 / 零琴长 / 负板厚，再判极巨、极微；
 * 顺序写死是为了同一组输入永远落到同一类，便于测试注记与事后回溯。
 * 纯 JVM：无平台依赖与协程，时间由外层入参携带，本包不读系统时钟。
 */
class TuningpegBlankHost {

    /**
     * 主入口：三路输入归类并出兜底记录。全程不抛异常；
     * 任何 NaN 在安全值计算时替换为对应下界，再逐项夹到合法区间。
     */
    fun resolve(
        lengthCm: Double,
        shoulderCm: Double,
        panelThicknessMm: Double
    ): TuningpegBlankRecord {
        // 第一类：三个参数全为 NaN，无法判方向也无法收拢，整体按缺测兜底。
        if (lengthCm.isNaN() && shoulderCm.isNaN() && panelThicknessMm.isNaN()) {
            return build(
                TuningpegBlankKind.ALL_NAN,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "三路参数均为非数值，按下界安全值兜底"
            )
        }
        // 第二类：任一路仍为 NaN（非全缺），视为琴体信息残缺，先归空琴体。
        if (lengthCm.isNaN() || shoulderCm.isNaN() || panelThicknessMm.isNaN()) {
            return build(
                TuningpegBlankKind.EMPTY_BODY,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "琴体参数残缺，按空琴体兜底"
            )
        }
        // 第三类：琴长为零，即空坯态；此时肩与板厚失去承形依据，先归此类。
        if (lengthCm == 0.0) {
            return build(
                TuningpegBlankKind.ZERO_LENGTH,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "琴长为零，按空坯兜底"
            )
        }
        // 第四类：面板厚为负，木工厚度非法；先于越界判定，避免负厚被极微吞掉。
        if (panelThicknessMm < 0.0) {
            return build(
                TuningpegBlankKind.NEGATIVE_THICKNESS,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "面板厚为负，按零厚兜底"
            )
        }
        // 第五类：任一参数超过上限，属极巨；安全值收拢到上界。
        if (isTooHigh(lengthCm, shoulderCm, panelThicknessMm)) {
            return build(
                TuningpegBlankKind.EXTREME_HIGH,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "参数超出上限，按上界安全值收拢"
            )
        }
        // 第六类：任一参数低于下限，属极微；安全值收拢到下界。
        if (isTooLow(lengthCm, shoulderCm, panelThicknessMm)) {
            return build(
                TuningpegBlankKind.EXTREME_LOW,
                lengthCm,
                shoulderCm,
                panelThicknessMm,
                "参数低于下限，按下界安全值收拢"
            )
        }
        // 正常态：输入在合法区间内，安全值即原值。
        return build(
            TuningpegBlankKind.NORMAL,
            lengthCm,
            shoulderCm,
            panelThicknessMm,
            "参数在合法区间内"
        )
    }

    /** 极巨判定：越过任一上界即成立；NaN 已在前面单独归类。 */
    private fun isTooHigh(length: Double, shoulder: Double, thick: Double): Boolean {
        return length > TuningpegBlankRecord.LENGTH_MAX || shoulder > TuningpegBlankRecord.SHOULDER_MAX || thick > TuningpegBlankRecord.THICK_MAX
    }

    /** 极微判定：琴长 / 肩宽 / 板厚任一路低于下限；负板厚已在前面单独归类。 */
    private fun isTooLow(length: Double, shoulder: Double, thick: Double): Boolean {
        return length < TuningpegBlankRecord.LENGTH_MIN || shoulder < TuningpegBlankRecord.SHOULDER_MIN || thick < TuningpegBlankRecord.THICK_MIN
    }

    /** 构造记录：先把 NaN 替成下界，再逐项夹到合法区间，保证安全值永不出界。 */
    private fun build(
        kind: TuningpegBlankKind,
        length: Double,
        shoulder: Double,
        thick: Double,
        note: String
    ): TuningpegBlankRecord {
        val safeLength = sanitize(length, TuningpegBlankRecord.LENGTH_MIN, TuningpegBlankRecord.LENGTH_MAX)
        val safeShoulder = sanitize(shoulder, TuningpegBlankRecord.SHOULDER_MIN, TuningpegBlankRecord.SHOULDER_MAX)
        val safeThick = sanitize(thick, TuningpegBlankRecord.THICK_MIN, TuningpegBlankRecord.THICK_MAX)
        return TuningpegBlankRecord(
            kind = kind,
            safeLengthCm = safeLength,
            safeShoulderCm = safeShoulder,
            safeThicknessMm = safeThick,
            note = note
        )
    }

    /** 单点清洗：NaN 取下界，再夹到 [min, max]；不产生 NaN 与无穷大。 */
    private fun sanitize(value: Double, min: Double, max: Double): Double {
        val base = if (value.isNaN()) min else value
        return base.coerceIn(min, max)
    }

    /** 批量兜底：逐条归类，顺序与输入一致；单条异常不影响其余条目。 */
    fun resolveAll(inputs: List<Triple<Double, Double, Double>>): List<TuningpegBlankRecord> {
        return inputs.map { (length, shoulder, thick) -> resolve(length, shoulder, thick) }
    }

    /**
     * 四态映射：NORMAL 走 Ready；空琴体 / 零琴长 / 负板厚走 Degraded；
     * 全 NaN / 极巨 / 极微走 Failed；批次无条目时由调用方另包 Empty。
     */
    fun resolveState(record: TuningpegBlankRecord): TuningpegBlankState {
        return when (record.kind) {
            TuningpegBlankKind.NORMAL -> TuningpegBlankState.Ready(record)
            TuningpegBlankKind.EMPTY_BODY,
            TuningpegBlankKind.ZERO_LENGTH,
            TuningpegBlankKind.NEGATIVE_THICKNESS -> TuningpegBlankState.Degraded(record, record.note)
            TuningpegBlankKind.ALL_NAN,
            TuningpegBlankKind.EXTREME_HIGH,
            TuningpegBlankKind.EXTREME_LOW -> TuningpegBlankState.Failed(record, record.note)
        }
    }

    /**
     * 严重度分级：0 正常，1 提示态（空琴体 / 零琴长），2 警戒态（负板厚），
     * 3 危急态（全 NaN / 极巨 / 极微）。分级供展示层选配色与告警级别。
     */
    fun severity(kind: TuningpegBlankKind): Int {
        return when (kind) {
            TuningpegBlankKind.NORMAL -> 0
            TuningpegBlankKind.EMPTY_BODY, TuningpegBlankKind.ZERO_LENGTH -> 1
            TuningpegBlankKind.NEGATIVE_THICKNESS -> 2
            TuningpegBlankKind.ALL_NAN,
            TuningpegBlankKind.EXTREME_HIGH,
            TuningpegBlankKind.EXTREME_LOW -> 3
        }
    }

    /** 只归类不出记录：供需要先判类别再决定文案的调用方使用。 */
    fun classify(lengthCm: Double, shoulderCm: Double, panelThicknessMm: Double): TuningpegBlankKind {
        return resolve(lengthCm, shoulderCm, panelThicknessMm).kind
    }

    /** 琴长安全值：单独暴露清洗口径，供表单层在提交前预收拢数值。 */
    fun safeLength(value: Double): Double = sanitize(value, TuningpegBlankRecord.LENGTH_MIN, TuningpegBlankRecord.LENGTH_MAX)

    /** 肩宽安全值：单独暴露清洗口径。 */
    fun safeShoulder(value: Double): Double = sanitize(value, TuningpegBlankRecord.SHOULDER_MIN, TuningpegBlankRecord.SHOULDER_MAX)

    /** 面板厚安全值：单独暴露清洗口径。 */
    fun safeThickness(value: Double): Double = sanitize(value, TuningpegBlankRecord.THICK_MIN, TuningpegBlankRecord.THICK_MAX)
}
