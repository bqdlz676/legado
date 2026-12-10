package io.legado.app.core.host.jamblowblank

// 宿主：六类兜底逐一归类、逐参数修复并留档；每条分支都返回确定报告，不抛异常、不留 null
class JamblowblankHost {

    private var report: BlankReport = emptyReport()
    private var inspectCount: Int = 0
    private var fallbackCount: Int = 0
    private var normalCount: Int = 0
    private var repairedFieldCount: Int = 0

    fun report(): BlankReport = report

    fun stats(): JamblowblankStats = report.toStats(
        inspectCount = inspectCount,
        fallbackCount = fallbackCount,
        normalCount = normalCount,
        repairedFieldCount = repairedFieldCount,
    )

    // 逐参数修复条目：原样透出报告留档，供上层逐件核对修复出处，不在宿主二次加工
    fun repairedEntries(): List<RepairEntry> = report.entries

    // 处置注记：透出当前归类对应的中文说明，便于回执直接引用
    fun note(): String = report.note

    fun dispatch(action: JamblowblankAction): BlankReport = when (action) {
        is JamblowblankAction.Inspect -> inspect(action.spec)
        JamblowblankAction.Reset -> reset()
    }

    // 主入口：归类 → 逐参数修复并建档 → 汇总报告；修复口径与归类阈值同源，避免两处不一致
    fun inspect(spec: BlankFanSpec): BlankReport {
        inspectCount += 1
        val kind = classify(spec)
        val diameterEntry = repairDiameter(spec.diameterM)
        val speedEntry = repairSpeed(spec.speedRpm)
        val areaEntry = repairArea(spec.ductAreaM2)
        val entries = listOf(diameterEntry, speedEntry, areaEntry)
        val fallbackUsed = kind != BlankKind.NORMAL
        val error = if (fallbackUsed) BlankError.FALLBACK else BlankError.OK
        repairedFieldCount += entries.count { it.reason != FieldReason.KEPT }
        val next = BlankReport(
            kind = kind,
            originalDiameter = spec.diameterM,
            originalSpeed = spec.speedRpm,
            originalArea = spec.ductAreaM2,
            repairedDiameter = diameterEntry.repaired,
            repairedSpeed = speedEntry.repaired,
            repairedArea = areaEntry.repaired,
            entries = entries,
            fallbackUsed = fallbackUsed,
            error = error,
            note = noteFor(kind),
        )
        if (fallbackUsed) fallbackCount += 1 else normalCount += 1
        report = next
        return next
    }

    // 归类顺序写死：全 NaN → 空风箱 → 零转速 → 负直径 → 极巨 → 极微 → 正常。
    // 前置类先吞掉后续判断，例如全 NaN 不再判极微，保证同一输入只有唯一归类
    private fun classify(spec: BlankFanSpec): BlankKind {
        if (spec.diameterM.isNaN() && spec.speedRpm.isNaN() && spec.ductAreaM2.isNaN()) {
            return BlankKind.ALL_NAN
        }
        if (allZero(spec)) {
            return BlankKind.EMPTY_FAN
        }
        if (spec.speedRpm.isFinite() && spec.speedRpm == 0.0) {
            return BlankKind.ZERO_SPEED
        }
        if (spec.diameterM.isFinite() && spec.diameterM < 0.0) {
            return BlankKind.NEGATIVE_DIAMETER
        }
        if (anyHuge(spec)) {
            return BlankKind.EXTREME_HUGE
        }
        if (anyTiny(spec)) {
            return BlankKind.EXTREME_TINY
        }
        return BlankKind.NORMAL
    }

    // 空风箱：三件都有限且恰为零；NaN 不算零，已被全 NaN 分支先行拦下
    private fun allZero(spec: BlankFanSpec): Boolean =
        spec.diameterM.isFinite() && spec.speedRpm.isFinite() && spec.ductAreaM2.isFinite() &&
            spec.diameterM == 0.0 && spec.speedRpm == 0.0 && spec.ductAreaM2 == 0.0

    // 极巨：非有限（无穷）或任一参数达到上限；归类与修复夹断共用同一上限阈值
    private fun anyHuge(spec: BlankFanSpec): Boolean = listOf(
        spec.diameterM, spec.speedRpm, spec.ductAreaM2,
    ).any { !it.isFinite() || it >= HUGE_THRESHOLD }

    // 极微：非零有限值且不超过下限量级；零值单列空风箱与零转速，不并入极微
    private fun anyTiny(spec: BlankFanSpec): Boolean = listOf(
        spec.diameterM, spec.speedRpm, spec.ductAreaM2,
    ).any { it.isFinite() && it != 0.0 && it <= TINY_THRESHOLD }

    // 直径修复：返回修复值与出处；NaN 与负值回默认直径，极巨夹上限，极微抬下限，零值也回默认
    private fun repairDiameter(value: Double): RepairEntry {
        val (repaired, reason) = when {
            value.isNaN() || value < 0.0 || value == 0.0 ->
                DEFAULT_DIAMETER to FieldReason.DEFAULT_DIAMETER
            !value.isFinite() || value > DIAMETER_MAX ->
                DIAMETER_MAX to FieldReason.CLAMP_MAX
            value < DIAMETER_MIN ->
                DIAMETER_MIN to FieldReason.RAISE_MIN
            else -> value to FieldReason.KEPT
        }
        return RepairEntry("扇叶直径", value, repaired, reason)
    }

    // 转速修复：NaN、负值、零转速回默认转速；极巨夹上限；极微抬到最低转动门槛
    private fun repairSpeed(value: Double): RepairEntry {
        val (repaired, reason) = when {
            value.isNaN() || value < 0.0 || value == 0.0 ->
                DEFAULT_SPEED to FieldReason.DEFAULT_SPEED
            !value.isFinite() || value > SPEED_MAX ->
                SPEED_MAX to FieldReason.CLAMP_MAX
            value < SPEED_MIN ->
                SPEED_MIN to FieldReason.RAISE_MIN
            else -> value to FieldReason.KEPT
        }
        return RepairEntry("主轴转速", value, repaired, reason)
    }

    // 截面修复：NaN、负值、零截面回默认截面；极巨夹上限；极微抬到最小开度
    private fun repairArea(value: Double): RepairEntry {
        val (repaired, reason) = when {
            value.isNaN() || value < 0.0 || value == 0.0 ->
                DEFAULT_AREA to FieldReason.DEFAULT_AREA
            !value.isFinite() || value > AREA_MAX ->
                AREA_MAX to FieldReason.CLAMP_MAX
            value < AREA_MIN ->
                AREA_MIN to FieldReason.RAISE_MIN
            else -> value to FieldReason.KEPT
        }
        return RepairEntry("风道截面", value, repaired, reason)
    }

    // 处置说明：每类兜底留一句中文注记，便于上层回溯修复出处，不把原因混进数值
    private fun noteFor(kind: BlankKind): String = when (kind) {
        BlankKind.NORMAL -> "参数在形制区间内，原样采用"
        BlankKind.EMPTY_FAN -> "风箱三件全零，回默认形制兜底"
        BlankKind.ZERO_SPEED -> "主轴零转速，回默认转速兜底"
        BlankKind.NEGATIVE_DIAMETER -> "扇叶直径为负，回默认直径兜底"
        BlankKind.ALL_NAN -> "三件参数全 NaN，全部回默认形制兜底"
        BlankKind.EXTREME_HUGE -> "参数超上限或无穷，夹到上限兜底"
        BlankKind.EXTREME_TINY -> "参数低于下限，抬到下限兜底"
    }

    private fun reset(): BlankReport {
        report = emptyReport()
        inspectCount = 0
        fallbackCount = 0
        normalCount = 0
        repairedFieldCount = 0
        return report
    }

    // 空态报告：归类空风箱占位，修复值取默认形制；统计件据此给出 valid=false
    private fun emptyReport(): BlankReport = BlankReport(
        kind = BlankKind.EMPTY_FAN,
        originalDiameter = 0.0,
        originalSpeed = 0.0,
        originalArea = 0.0,
        repairedDiameter = DEFAULT_DIAMETER,
        repairedSpeed = DEFAULT_SPEED,
        repairedArea = DEFAULT_AREA,
        entries = emptyList(),
        fallbackUsed = true,
        error = BlankError.FALLBACK,
        note = noteFor(BlankKind.EMPTY_FAN),
    )

    companion object {
        // 默认形制：直径 0.6 米、转速 240 转/分、截面 0.25 平方米，作为兜底安全口径
        const val DEFAULT_DIAMETER = 0.6
        const val DEFAULT_SPEED = 240.0
        const val DEFAULT_AREA = 0.25
        // 形制上下界与极微量级：与形制模块口径对齐，本包内闭合，不跨包引用
        const val DIAMETER_MIN = 0.05
        const val DIAMETER_MAX = 5.0
        const val SPEED_MIN = 1.0
        const val SPEED_MAX = 3000.0
        const val AREA_MIN = 0.001
        const val AREA_MAX = 2.0
        const val TINY_THRESHOLD = 1e-12
        const val HUGE_THRESHOLD = 1e15
    }
}
