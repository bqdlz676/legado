package io.legado.app.core.host.wheelsetform

/**
 * 计算结果密封族：成功携带输入与派生量，失败携带校验结论。
 * 为什么用密封族而不是可空返回：调用方走 when 穷举，编译期覆盖成功与失败两支。
 */
sealed class FormResult {
    data class Success(val input: WheelsetFormInput, val stats: WheelsetFormStats) : FormResult()
    data class Failure(val check: FormCheck) : FormResult()
}

/**
 * 轮制几何 Host：输入轮径、轮距、轴长、轴载，输出转弯半径、轮压、稳定性系数。
 * 全部方法为纯函数，越界返回错误码，不抛异常、不读平台状态。
 */
object WheelsetFormHost {

    /**
     * 几何校验主入口。
     * 判定顺序：先 NaN 与无穷（数值层坏掉），再负号与零（符号层坏掉），
     * 再轮距超轴长（装配关系坏掉），最后量级上下限（物理层不合理）。
     * 顺序固定是为了让同一坏输入永远得到同一码值，保证幂等与可回源。
     */
    fun check(input: WheelsetFormInput): FormCheck {
        val fields = listOf(
            input.wheelDiameter,
            input.wheelTrack,
            input.axleLength,
            input.axleLoad
        )
        for (value in fields) {
            if (value.isNaN()) {
                return FormCheck(FormErrorCode.E_NAN, "存在非数 NaN 输入")
            }
            if (value.isInfinite()) {
                return FormCheck(FormErrorCode.E_INFINITE, "存在无穷大输入")
            }
        }
        if (input.wheelDiameter < 0.0 || input.wheelTrack < 0.0
            || input.axleLength < 0.0 || input.axleLoad < 0.0
        ) {
            return FormCheck(FormErrorCode.E_NEGATIVE, "存在负尺寸或负载重")
        }
        if (input.wheelDiameter == 0.0 || input.axleLength == 0.0) {
            return FormCheck(FormErrorCode.E_ZERO, "轮径或轴长为零，无法构成几何")
        }
        if (input.wheelTrack > input.axleLength) {
            return FormCheck(FormErrorCode.E_TRACK_EXCEED, "轮距大于轴长，轮装不到轴上")
        }
        if (!inRange(input.wheelDiameter, FormBounds.DIAMETER_MIN, FormBounds.DIAMETER_MAX)
            || !inRange(input.wheelTrack, FormBounds.TRACK_MIN, FormBounds.TRACK_MAX)
            || !inRange(input.axleLength, FormBounds.AXLE_MIN, FormBounds.AXLE_MAX)
            || !inRange(input.axleLoad, FormBounds.LOAD_MIN, FormBounds.LOAD_MAX)
        ) {
            return FormCheck(FormErrorCode.E_OUT_OF_RANGE, "尺寸或载重超出物理量级上下限")
        }
        return FormCheck(FormErrorCode.OK, "尺寸齐备")
    }

    /** 区间判定：闭区间 [min, max]；轴载下限允许恰好为 0，其余尺寸不允许贴零。 */
    private fun inRange(value: Double, min: Double, max: Double): Boolean {
        return value >= min && value <= max
    }

    /**
     * 转弯半径估算：轮距与轴长构成矩形，半对角线即几何中心到轮缘的参考半径。
     * 为什么不用轴距转角公式：本注记没有转向角输入，只能取几何包络的最小圆半径；
     * 有转角输入的车型应在更高层补入阿克曼修正。
     */
    fun turningRadius(wheelTrack: Double, axleLength: Double): Double {
        val halfTrack = wheelTrack / 2.0
        val halfAxle = axleLength / 2.0
        return Math.sqrt(halfTrack * halfTrack + halfAxle * halfAxle)
    }

    /**
     * 轮压估算：轴载摊到两个轮上，再除以轮径乘轮距的接地投影面积。
     * 适用条件：把轮面近似为直径乘轮距的矩形投影；轮胎接地印痕更复杂的场景需要换印痕模型。
     */
    fun wheelPressure(axleLoad: Double, wheelDiameter: Double, wheelTrack: Double): Double {
        val projectedArea = wheelDiameter * wheelTrack
        if (projectedArea <= 0.0) return 0.0
        return axleLoad / (2.0 * projectedArea)
    }

    /**
     * 稳定性系数：轮距比轴长。轮距越宽、轴越短，系数越大，侧翻余量越大。
     * 反例边界：轮距等于轴长时系数为 1；轮距收窄到轴长六成以下即归入窄险档。
     */
    fun stability(wheelTrack: Double, axleLength: Double): Double {
        if (axleLength <= 0.0) return 0.0
        return wheelTrack / axleLength
    }

    /**
     * 评估主入口：先校验，通过才算派生量；失败时返回全零 Stats 的 Failure。
     * 为什么失败分支也造 Stats：上层渲染拿到非空对象即可出兜底版式，不必判空。
     */
    fun evaluate(input: WheelsetFormInput): FormResult {
        val check = check(input)
        if (check.code != FormErrorCode.OK) {
            return FormResult.Failure(check)
        }
        val radius = turningRadius(input.wheelTrack, input.axleLength)
        val pressure = wheelPressure(input.axleLoad, input.wheelDiameter, input.wheelTrack)
        val stable = stability(input.wheelTrack, input.axleLength)
        val stats = WheelsetFormStats(radius, pressure, stable, isValid = true)
        return FormResult.Success(input, stats)
    }

    /** 供测试与排障取用当前量级上限，避免调用方散落魔数。 */
    fun boundsSnapshot(): Map<String, Double> {
        return mapOf(
            "diameterMin" to FormBounds.DIAMETER_MIN,
            "diameterMax" to FormBounds.DIAMETER_MAX,
            "trackMin" to FormBounds.TRACK_MIN,
            "trackMax" to FormBounds.TRACK_MAX,
            "axleMin" to FormBounds.AXLE_MIN,
            "axleMax" to FormBounds.AXLE_MAX,
            "loadMin" to FormBounds.LOAD_MIN,
            "loadMax" to FormBounds.LOAD_MAX
        )
    }

    /**
     * 逐字段问题清单：与总码校验并行，但按字段归集，方便上层逐格标红。
     * 为什么单列一份：总码只能拦流水线，字段清单才能支撑表单级回显，两者不互替。
     */
    fun issues(input: WheelsetFormInput): List<FormIssue> {
        val out = mutableListOf<FormIssue>()
        checkField(FormField.DIAMETER, input.wheelDiameter,
            FormBounds.DIAMETER_MIN, FormBounds.DIAMETER_MAX, out)
        checkField(FormField.TRACK, input.wheelTrack,
            FormBounds.TRACK_MIN, FormBounds.TRACK_MAX, out)
        checkField(FormField.AXLE, input.axleLength,
            FormBounds.AXLE_MIN, FormBounds.AXLE_MAX, out)
        checkField(FormField.LOAD, input.axleLoad,
            FormBounds.LOAD_MIN, FormBounds.LOAD_MAX, out)
        if (input.wheelTrack > input.axleLength && input.axleLength.isFinite()) {
            out.add(FormIssue(FormField.TRACK, FormErrorCode.E_TRACK_EXCEED, "轮距大于轴长"))
        }
        return out.toList()
    }

    /** 单字段校验：NaN、无穷、负号、零、越界依次判入清单。 */
    private fun checkField(
        field: String,
        value: Double,
        min: Double,
        max: Double,
        out: MutableList<FormIssue>
    ) {
        when {
            value.isNaN() -> out.add(FormIssue(field, FormErrorCode.E_NAN, "非数"))
            value.isInfinite() -> out.add(FormIssue(field, FormErrorCode.E_INFINITE, "无穷"))
            value < 0.0 -> out.add(FormIssue(field, FormErrorCode.E_NEGATIVE, "负值"))
            value == 0.0 && field != FormField.LOAD ->
                out.add(FormIssue(field, FormErrorCode.E_ZERO, "零值"))
            value < min || value > max ->
                out.add(FormIssue(field, FormErrorCode.E_OUT_OF_RANGE, "越界"))
        }
    }

    /** 轮周长度：π 乘轮径，用于推算每转行进距离；纯几何量，不涉动力。 */
    fun wheelCircumference(wheelDiameter: Double): Double {
        if (!wheelDiameter.isFinite() || wheelDiameter <= 0.0) return 0.0
        return Math.PI * wheelDiameter
    }

    /** 单轮承重：轴载摊到两轮；零载重时回退零，不造除零。 */
    fun loadPerWheel(axleLoad: Double): Double {
        if (!axleLoad.isFinite() || axleLoad < 0.0) return 0.0
        return axleLoad / 2.0
    }

    /** 轮径相对参考车的比值：大于 1 为大轮，小于 1 为小轮。 */
    fun diameterRatio(wheelDiameter: Double): Double {
        if (!wheelDiameter.isFinite() || FormReference.DIAMETER_REF <= 0.0) return 0.0
        return wheelDiameter / FormReference.DIAMETER_REF
    }

    /** 轮距相对参考值的比值：宽于参考即大于 1。 */
    fun trackRatio(wheelTrack: Double): Double {
        if (!wheelTrack.isFinite() || FormReference.TRACK_REF <= 0.0) return 0.0
        return wheelTrack / FormReference.TRACK_REF
    }

    /** 轴长相对参考值的比值：用于横向对比不同注记的轴系尺度。 */
    fun axleRatio(axleLength: Double): Double {
        if (!axleLength.isFinite() || FormReference.AXLE_REF <= 0.0) return 0.0
        return axleLength / FormReference.AXLE_REF
    }

    /** 轴系投影包络：轮距乘轴长，估算车架占位矩形面积。 */
    fun envelopeArea(wheelTrack: Double, axleLength: Double): Double {
        if (!wheelTrack.isFinite() || !axleLength.isFinite()) return 0.0
        if (wheelTrack <= 0.0 || axleLength <= 0.0) return 0.0
        return wheelTrack * axleLength
    }

    /** 参考基准快照：供排障对照比值口径，避免上层自行取常量。 */
    fun referenceSnapshot(): Map<String, Double> {
        return mapOf(
            "diameterRef" to FormReference.DIAMETER_REF,
            "trackRef" to FormReference.TRACK_REF,
            "axleRef" to FormReference.AXLE_REF,
            "loadRef" to FormReference.LOAD_REF
        )
    }

    /** 轮径可读标签：带单位米；非法非有限值回退“—”。 */
    fun diameterLabel(diameter: Double): String {
        if (!diameter.isFinite()) return "—"
        return String.format("%.2f 米", diameter)
    }

    /** 轮距可读标签：口径与轮径标签一致，单位统一为米。 */
    fun trackLabel(track: Double): String {
        if (!track.isFinite()) return "—"
        return String.format("%.2f 米", track)
    }

    /** 轴长可读标签：非法值回退“—”，不把 NaN 拼进文案。 */
    fun axleLabel(axleLength: Double): String {
        if (!axleLength.isFinite()) return "—"
        return String.format("%.2f 米", axleLength)
    }

    /** 比值快照：三项几何量对参考值的比值并列，供横向对比不同注记。 */
    fun ratioSnapshot(input: WheelsetFormInput): Map<String, Double> {
        return mapOf(
            "diameter" to diameterRatio(input.wheelDiameter),
            "track" to trackRatio(input.wheelTrack),
            "axle" to axleRatio(input.axleLength)
        )
    }

    /** 综合可用判定：校验通过且派生量成型可用，两支都过才算可上车。 */
    fun isComposable(input: WheelsetFormInput): Boolean {
        val result = evaluate(input)
        val stats = (result as? FormResult.Success)?.stats ?: return false
        return stats.isUsable()
    }
}
