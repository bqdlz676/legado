package io.legado.app.core.host.caissonstep

/**
 * 藻井层数落阶宿主。
 *
 * 纯函数判定，不抛异常。五阶边界写死在模型表里：下界闭区间归本阶，
 * 偶数层并入相邻阶并挂提示；越界与非数值回错误码和确定对象。
 */
class CaissonStepHost {

    // 按区间表查阶号：从第一阶顺序比对上下界，命中即回阶号；
    // 为什么顺序查表而不是算术折半：只有五阶，查表边界最直观，改边界只动模型表。
    internal fun stepIndexInRange(layers: Int): Int {
        for (i in 0 until CaissonStepModel.STEP_COUNT) {
            val lower = CaissonStepModel.STEP_LOWER[i]
            val upper = CaissonStepModel.STEP_UPPER[i]
            if (layers in lower..upper) return i + 1
        }
        return 0
    }

    // 形制提示：奇数层无提示；偶数层说明并入同阶，提示文本固定，便于测试比对。
    internal fun parityNoteOf(layers: Int): String {
        if (layers <= 0) return ""
        return if (layers % 2 == 0) "偶数层，按相邻奇数档并入本阶" else ""
    }

    // 区间错误码判定：小于 1 为下限越界，大于 9 为上限越界。
    internal fun rangeErrorCodeOf(layers: Int): Int = when {
        layers < CaissonStepModel.MIN_LAYERS -> CaissonStepStats.ERR_TOO_LOW
        layers > CaissonStepModel.MAX_LAYERS -> CaissonStepStats.ERR_TOO_HIGH
        else -> CaissonStepStats.ERR_OK
    }

    /** 主入口：按整数层数落阶；区间表只此一处查表，录入侧不另造边界，避免偶数并入口径漂移。 */
    fun classify(layers: Int): CaissonStepStats {
        val code = rangeErrorCodeOf(layers)
        if (code != CaissonStepStats.ERR_OK) {
            return CaissonStepStats.invalid(layers, code, parityNoteOf(layers))
        }
        val stepIndex = stepIndexInRange(layers)
        return CaissonStepStats.ok(
            layers = layers,
            stepIndex = stepIndex,
            note = parityNoteOf(layers)
        )
    }

    // 双精度重载：先拦 NaN 与无穷，再取整落阶。
    // 为什么给 Double 入口：录入侧可能带小数量纲，先兜住非数值，不让 NaN 渗进区间比较。
    fun classify(layers: Double): CaissonStepStats {
        if (layers.isNaN() || layers.isInfinite()) {
            return CaissonStepStats.invalid(0, CaissonStepStats.ERR_NAN, "层数非数值")
        }
        return classify(layers.toInt())
    }

    // 阶名直取：阶号非法回“未定阶”，不抛异常。
    fun stepName(stepIndex: Int): String = CaissonStepModel.stepNameOf(stepIndex)

    // 两阶比高低：阶号大者等级高；相等回 0。供排序对照使用。
    fun compareStep(a: CaissonStepStats, b: CaissonStepStats): Int =
        when {
            a.stepIndex > b.stepIndex -> 1
            a.stepIndex < b.stepIndex -> -1
            else -> 0
        }

    // 一句话回显：合法给阶名，非法给错误码说明；恒非空文本。
    fun describe(stats: CaissonStepStats): String {
        if (!stats.valid) return "层数有误，错误码 ${stats.errorCode}"
        val tail = if (stats.evenAdjusted) "（${stats.parityNote}）" else ""
        return "${stats.layers} 层·${stats.stepName}$tail"
    }

    // 阶区间回显：供录入侧展示边界；阶号非法回空区间文本。
    fun boundText(stepIndex: Int): String {
        if (stepIndex < 1 || stepIndex > CaissonStepModel.STEP_COUNT) return "未定阶"
        val lower = CaissonStepModel.STEP_LOWER[stepIndex - 1]
        val upper = CaissonStepModel.STEP_UPPER[stepIndex - 1]
        return "${lower}–${upper} 层"
    }

    // 整表导出：五阶元数据按序返回，供边界对照与渲染层画阶条。
    fun allSteps(): List<CaissonStepMeta> = caissonStepMetas()

    // 取某阶代表层数；阶号非法回 0，不抛异常。
    fun representativeOf(stepIndex: Int): Int {
        if (stepIndex < 1 || stepIndex > CaissonStepModel.STEP_COUNT) return 0
        return CaissonStepModel.STEP_REPRESENTATIVES[stepIndex - 1]
    }

    // 上一阶阶号：已在初阶回 1；阶号非法回 0。
    fun previousStep(stepIndex: Int): Int {
        if (stepIndex < 1 || stepIndex > CaissonStepModel.STEP_COUNT) return 0
        return (stepIndex - 1).coerceAtLeast(1)
    }

    // 下一阶阶号：已在顶级回 5；阶号非法回 0。
    fun nextStep(stepIndex: Int): Int {
        if (stepIndex < 1 || stepIndex > CaissonStepModel.STEP_COUNT) return 0
        return (stepIndex + 1).coerceAtMost(CaissonStepModel.STEP_COUNT)
    }

    // 边界等值归属判定：层数恰好等于某阶下界时归本阶。
    // 为什么单独给布尔：测试与录入提示都要确认“3 归阶二”这类写死规则。
    fun isLowerBoundary(layers: Int): Boolean =
        CaissonStepModel.STEP_LOWER.contains(layers)

    // 边界等值归属判定：层数恰好等于某阶上界时归本阶，不并入上一阶。
    fun isUpperBoundary(layers: Int): Boolean =
        CaissonStepModel.STEP_UPPER.contains(layers)

    // 全部下界边界值导出：供渲染层画阶界刻线。
    fun lowerBoundaries(): List<Int> = CaissonStepModel.STEP_LOWER.toList()

    // 全部上界边界值导出：与下界成对使用。
    fun upperBoundaries(): List<Int> = CaissonStepModel.STEP_UPPER.toList()

    // 是否标准奇数层：直接查模型表，宿主不另造序列。
    fun isStandard(layers: Int): Boolean = CaissonStepModel.isStandardLayer(layers)

    // 到代表层数的差值直取：结果对象已算好，这里给便捷读取入口。
    fun distanceToRepresentative(stats: CaissonStepStats): Int =
        stats.distanceToRepresentative

    // 阶名序列导出：五阶名分按序返回，供图例渲染。
    fun stepNames(): List<String> = CaissonStepModel.STEP_NAMES.toList()

    // 录入原因回显：直取模型表，宿主不另造文案。
    fun reasonOf(layers: Int): String = CaissonStepModel.reasonOf(layers)

    // 边界位置回显：直取结果对象的边界字段，非法回“未定”。
    fun boundaryKindOf(stats: CaissonStepStats): String = stats.boundaryKind

    // 等级高低比较：阶号大者为尊；相等回 0。与 compareStep 同口径，名分侧再用一次。
    fun compareGrade(a: CaissonStepStats, b: CaissonStepStats): Int =
        when {
            a.rankWeight > b.rankWeight -> 1
            a.rankWeight < b.rankWeight -> -1
            else -> 0
        }

    // 批量落阶：逐条判定，输入列表为空时回空表；不抛异常，单条非法不影响其余。
    fun classifyAll(layersList: List<Int>): List<CaissonStepStats> {
        if (layersList.isEmpty()) return emptyList()
        val out = ArrayList<CaissonStepStats>(layersList.size)
        for (layers in layersList) {
            out.add(classify(layers))
        }
        return out
    }

    // 标准奇数层序列导出：供校验层画标准档刻度。
    fun standardLayers(): List<Int> = CaissonStepModel.STANDARD_LAYERS.toList()

    // 阶数常量回读：外部不必再摸模型表，宿主给单一入口。
    fun stepCount(): Int = CaissonStepModel.STEP_COUNT

    // 代表层数—阶名成对表：供图例逐阶标注，顺序与阶表一致。
    fun representativeTable(): List<Pair<Int, String>> =
        CaissonStepModel.STEP_REPRESENTATIVES.toList()
            .zip(CaissonStepModel.STEP_NAMES.toList())

    // 覆盖区间回显：五阶整体覆盖 1..9 层，越界值不在此区间内。
    fun coveredRange(): String =
        "${CaissonStepModel.MIN_LAYERS}–${CaissonStepModel.MAX_LAYERS} 层"
}
