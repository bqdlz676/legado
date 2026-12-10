package io.legado.app.core.host.ritualpathblank

/**
 * 空态兜底宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：六类边界输入各出一条确定结论，安全折算值有界、非 null、非 NaN；
 * 归类次序写死在 [classify] 里——NaN 先于正负（NaN 比较恒假），负向先于零值，
 * 零值空室先于零龛位，极巨先于极微，避免一类输入落进两个桶。
 * nowMs 仅透传，不取系统时钟。
 */
class RitualpathblankHost {

    /** 最近一次兜底结论（不可变，外部只读）。 */
    var state: BlankOutcome = BlankOutcome(
        case = BlankCase.NORMAL,
        note = "",
        rawWidth = 0.0,
        rawDepth = 0.0,
        rawAlcove = 0.0,
        safeWidth = 0.0,
        safeDepth = 0.0,
        safeAlcove = 0.0,
        normalizedArea = 0.0,
        resolved = false,
        estimatedAlcoveFloor = 0,
        areaNote = "",
        safeAreaPerAlcove = 0.0,
        caseLabel = "",
    )
        private set

    /** 宿主显式二态：Ready 正常态；Fallback 兜底态。 */
    var stage: BlankStage = BlankStage.Fallback
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RitualpathblankStats = RitualpathblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Resolve -> onResolve(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onResolve(e: BlankEvent.Resolve): BlankOutcome {
        val width = e.width
        val depth = e.depth
        val alcove = e.alcove
        val case = classify(width, depth, alcove)

        val safeWidth = clamp(width)
        val safeDepth = clamp(depth)
        val safeAlcove = clamp(alcove)
        val normalizedArea = safeWidth * safeDepth
        // 龛位向下取整：尊数不成半尊；面积注记按折算面积分档，供注记层直取。
        val alcoveFloor = Math.floor(safeAlcove).toInt()
        val areaNote = areaNoteFor(normalizedArea)
        // 每龛折算面积：龛位为零时回 0，先判除零再相除，避免空室除零出 Inf。
        val areaPerAlcove = if (safeAlcove > 0.0) normalizedArea / safeAlcove else 0.0

        // 分账统计：非常态统一进 fallbackCount，再按细类记一笔供对症提示。
        stats = when (case) {
            BlankCase.NORMAL -> stats.copy(normalCount = stats.normalCount + 1)
            BlankCase.EMPTY_HALL -> stats.copy(
                emptyHallCount = stats.emptyHallCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.ZERO_ALCOVE -> stats.copy(
                zeroAlcoveCount = stats.zeroAlcoveCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.ZERO_DIM -> stats.copy(
                zeroDimCount = stats.zeroDimCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.NEGATIVE_WIDTH,
            BlankCase.NEGATIVE_DEPTH,
            BlankCase.NEGATIVE_ALCOVE,
            -> stats.copy(
                negativeCount = stats.negativeCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.ALL_NAN,
            BlankCase.PARTIAL_NAN,
            -> stats.copy(
                nanCount = stats.nanCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.HUGE -> stats.copy(
                hugeCount = stats.hugeCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
            BlankCase.TINY -> stats.copy(
                tinyCount = stats.tinyCount + 1,
                fallbackCount = stats.fallbackCount + 1,
            )
        }

        stage = if (case == BlankCase.NORMAL) BlankStage.Ready else BlankStage.Fallback
        state = BlankOutcome(
            case = case,
            note = noteFor(case),
            rawWidth = width,
            rawDepth = depth,
            rawAlcove = alcove,
            safeWidth = safeWidth,
            safeDepth = safeDepth,
            safeAlcove = safeAlcove,
            normalizedArea = normalizedArea,
            resolved = case == BlankCase.NORMAL,
            estimatedAlcoveFloor = alcoveFloor,
            areaNote = areaNote,
            safeAreaPerAlcove = areaPerAlcove,
            caseLabel = case.label,
        )
        return state
    }

    /**
     * 归类次序即判定次序，逐档互斥：
     * 全 NaN → 半 NaN → 负面阔 → 负进深 → 负龛位 → 空庙室 → 零龛位 → 零面阔进深 → 极巨 → 极微 → 正常。
     * 无穷大并入极巨：它超过任何有限丈量上限，折算时压到上限。
     */
    private fun classify(width: Double, depth: Double, alcove: Double): BlankCase = when {
        width.isNaN() && depth.isNaN() && alcove.isNaN() -> BlankCase.ALL_NAN
        width.isNaN() || depth.isNaN() || alcove.isNaN() -> BlankCase.PARTIAL_NAN
        width < 0.0 -> BlankCase.NEGATIVE_WIDTH
        depth < 0.0 -> BlankCase.NEGATIVE_DEPTH
        alcove < 0.0 -> BlankCase.NEGATIVE_ALCOVE
        width == 0.0 && depth == 0.0 && alcove == 0.0 -> BlankCase.EMPTY_HALL
        alcove == 0.0 -> BlankCase.ZERO_ALCOVE
        width == 0.0 || depth == 0.0 -> BlankCase.ZERO_DIM
        width.isInfinite() || depth.isInfinite() || alcove.isInfinite() -> BlankCase.HUGE
        width >= HUGE_THRESHOLD || depth >= HUGE_THRESHOLD || alcove >= HUGE_THRESHOLD -> BlankCase.HUGE
        isTiny(width) || isTiny(depth) || isTiny(alcove) -> BlankCase.TINY
        else -> BlankCase.NORMAL
    }

    /** 极微口径：非零正数但不超过微度阈值；零值已在前面档位归走，不会在此重复命中。 */
    private fun isTiny(v: Double): Boolean = v > 0.0 && v <= TINY_THRESHOLD

    /**
     * 安全折算：NaN 与负向回 0；无穷与超巨压到 HUGE_CAP；微度与正常值保留。
     * 折算结果恒为有限非负，结论里不出 null、不出 NaN。
     */
    private fun clamp(v: Double): Double = when {
        v.isNaN() -> 0.0
        v < 0.0 -> 0.0
        v.isInfinite() -> HUGE_CAP
        v > HUGE_CAP -> HUGE_CAP
        else -> v
    }

    /** 注记文案逐类写死，供壳层直取，不再拼串。 */
    private fun noteFor(case: BlankCase): String = when (case) {
        BlankCase.NORMAL -> "度量齐备，可入排龛"
        BlankCase.EMPTY_HALL -> "庙室未立龛位，空室待祔"
        BlankCase.ZERO_ALCOVE -> "室成而龛位为零，待奉神主入龛"
        BlankCase.NEGATIVE_WIDTH -> "面阔为负，墙基方向反向，折算为零待核"
        BlankCase.NEGATIVE_DEPTH -> "进深为负，折算为零待核"
        BlankCase.NEGATIVE_ALCOVE -> "龛位为负，折算为零待核"
        BlankCase.ZERO_DIM -> "面阔或进深为零，室形不全，折算待核"
        BlankCase.ALL_NAN -> "三项度量皆未立，折算为零待补"
        BlankCase.PARTIAL_NAN -> "有度量未立，缺项折算为零待补"
        BlankCase.HUGE -> "度量极巨，压到丈量上限注记"
        BlankCase.TINY -> "度量极微，按微度保留注记"
    }

    private fun onReset(): BlankOutcome {
        stage = BlankStage.Fallback
        state = BlankOutcome(
            case = BlankCase.NORMAL,
            note = "",
            rawWidth = 0.0,
            rawDepth = 0.0,
            rawAlcove = 0.0,
            safeWidth = 0.0,
            safeDepth = 0.0,
            safeAlcove = 0.0,
            normalizedArea = 0.0,
            resolved = false,
            estimatedAlcoveFloor = 0,
            areaNote = "",
            safeAreaPerAlcove = 0.0,
            caseLabel = "",
        )
        return state
    }

    /** 归类码直取：供壳层按码位分支取提示，不再反查枚举。 */
    fun caseCode(): Int = state.case.code

    /** 是否兜底态：非常态结论确定但不落排龛。 */
    fun isFallback(): Boolean = stage == BlankStage.Fallback

    /** 折算后每龛面积直取；空龛回 0。 */
    fun areaPerAlcove(): Double = state.safeAreaPerAlcove

    /** 折算后龛位整数直取：尊数不成半尊，回向下取整值。 */
    fun safeAlcoveInt(): Int = state.estimatedAlcoveFloor

    /** 面积分档注记直取；空结论回空串。 */
    fun areaBandNote(): String = state.areaNote

    /** 归类标签直取；空结论回空串。 */
    fun caseLabel(): String = state.caseLabel

    /** 是否空庙室：面阔进深龛位三者皆零的常态待祔档。 */
    fun isEmptyHall(): Boolean = state.case == BlankCase.EMPTY_HALL

    /** 折算后室面积直取；空结论回 0。 */
    fun normalizedArea(): Double = state.normalizedArea

    /** 归类注记直取；空结论回空串。 */
    fun caseNote(): String = state.note

    /** 兜底占比：非常态条目占已处置条目之比；无事件回 0，先判除零再相除。 */
    fun fallbackRate(): Double = if (stats.eventTotal == 0) 0.0 else stats.fallbackCount.toDouble() / stats.eventTotal

    /** 面积分档注记：按折算面积给可读判语，档位写死，不随输入漂移。 */
    private fun areaNoteFor(area: Double): String = when {
        area <= 0.0 -> "室面积为零，无立足之地"
        area < 1.0 -> "面积极狭，仅容一二龛"
        area < 10.0 -> "室面积中等，可列数龛"
        else -> "室面积宽绰，可布多龛"
    }

    /** 收口摘要：归类码与注记拼成一行，供壳层列表直显。 */
    fun summary(): String = "${state.case.code}:${state.case.label}｜${state.note}"

    companion object {
        /** 极巨阈值：达到或超过此值判极巨；上限折算值同此档，取有限大数不溢出双精度。 */
        const val HUGE_THRESHOLD = 1e9

        /** 极巨折算上限：超巨与无穷大都压到此值，保证结论数值有界。 */
        const val HUGE_CAP = 1e9

        /** 极微阈值：非零正数不超过此值判极微，低于常规丈量精度但仍保留注记。 */
        const val TINY_THRESHOLD = 1e-6
    }
}
