package io.legado.app.core.host.springwellblank

/**
 * 空态兜底宿主：六类残缺与极端入参逐一折回常规尺度，产出确定模型。
 * 为什么这样做：残缺值识别与兜底常数收口在本类，壳层只交原始入参、不就地改尺度；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 * 兜底口径：非数值、非正、极巨、极微四类不可用值一律替换为兜底常数；
 * 原始值保留在 raw 字段，修复标记与注记说明替换原因，全程不返回 null、不抛异常。
 */
class SpringwellBlankHost {

    /** 兜底主入口：按情形拆三项分别修复，任一被替换即置 recovered。 */
    fun resolve(
        case: BlankCase,
        rawWidth: Double,
        rawDepth: Double,
        rawHeight: Double
    ): SpringwellBlankModel {
        val widthPair = sanitizeOne(rawWidth, SpringwellBlankModel.FALLBACK_WIDTH, "面阔")
        val depthPair = sanitizeOne(rawDepth, SpringwellBlankModel.FALLBACK_DEPTH, "进深")
        val heightPair = sanitizeOne(rawHeight, SpringwellBlankModel.FALLBACK_HEIGHT, "檐高")
        val notes = ArrayList<String>()
        notes.addAll(widthPair.second)
        notes.addAll(depthPair.second)
        notes.addAll(heightPair.second)
        val recovered = widthPair.third || depthPair.third || heightPair.third
        val note = if (notes.isEmpty()) "参数正常" else notes.joinToString("；")
        return SpringwellBlankModel(
            case = case,
            rawWidth = rawWidth,
            rawDepth = rawDepth,
            rawHeight = rawHeight,
            width = widthPair.first,
            depth = depthPair.first,
            eaveHeight = heightPair.first,
            recovered = recovered,
            note = note
        )
    }

    /**
     * 单项修复：返回 (可用值, 注记列表, 是否替换)。
     * 判定顺序：先非数值，再非正，再极巨，最后极微；命中即换兜底常数并写注记。
     */
    private fun sanitizeOne(
        raw: Double,
        fallback: Double,
        label: String
    ): Triple<Double, List<String>, Boolean> {
        when {
            raw.isNaN() || raw.isInfinite() -> return Triple(
                fallback,
                listOf("$label 非数值，折回兜底值"),
                true
            )
            raw <= 0.0 -> return Triple(
                fallback,
                listOf("$label 非正，折回兜底值"),
                true
            )
            raw > SpringwellBlankModel.HUGE_THRESHOLD -> return Triple(
                fallback,
                listOf("$label 极巨，折回常规尺度"),
                true
            )
            raw < SpringwellBlankModel.TINY_THRESHOLD -> return Triple(
                fallback,
                listOf("$label 极微，折回兜底值"),
                true
            )
            else -> return Triple(raw, emptyList(), false)
        }
    }

    /** 六类典型残缺样例：供空态清单与测试逐类核对，输入写死不依赖外部数据。 */
    fun resolveAll(): List<SpringwellBlankModel> = listOf(
        resolve(BlankCase.EMPTY_FACE, 0.0, 3.0, 2.8),
        resolve(BlankCase.ZERO_DEPTH, 3.0, 0.0, 2.8),
        resolve(BlankCase.NEGATIVE_EAVE, 3.0, 2.0, -1.5),
        resolve(BlankCase.ALL_NAN, Double.NaN, Double.NaN, Double.NaN),
        resolve(BlankCase.HUGE, 1e15, 1e15, 1e15),
        resolve(BlankCase.TINY, 1e-12, 1e-12, 1e-12)
    )

    /**
     * 安全兜底包装：再兜一层未知异常，任何意外都落成全兜底模型。
     * 适用条件：批量扫描旧数据时使用，保证空态链路绝不中断。
     */
    fun safeResolve(
        case: BlankCase,
        rawWidth: Double,
        rawDepth: Double,
        rawHeight: Double
    ): SpringwellBlankModel {
        return try {
            resolve(case, rawWidth, rawDepth, rawHeight)
        } catch (t: Throwable) {
            SpringwellBlankModel(
                case = case,
                rawWidth = rawWidth,
                rawDepth = rawDepth,
                rawHeight = rawHeight,
                width = SpringwellBlankModel.FALLBACK_WIDTH,
                depth = SpringwellBlankModel.FALLBACK_DEPTH,
                eaveHeight = SpringwellBlankModel.FALLBACK_HEIGHT,
                recovered = true,
                note = "异常已兜底：${t.javaClass.simpleName}"
            )
        }
    }

    /** 按情形取典型样例：情形未收录时返回全兜底模型，不返回空引用。 */
    fun resolveByCase(case: BlankCase): SpringwellBlankModel = resolveAll().firstOrNull {
        it.case == case
    } ?: resolve(
        case,
        SpringwellBlankModel.FALLBACK_WIDTH,
        SpringwellBlankModel.FALLBACK_DEPTH,
        SpringwellBlankModel.FALLBACK_HEIGHT
    )

    /** 六类典型原始入参表：与 resolveAll 一一对应，供测试与空态清单直引。 */
    fun canonicalRaw(case: BlankCase): Triple<Double, Double, Double> = when (case) {
        BlankCase.EMPTY_FACE -> Triple(0.0, 3.0, 2.8)
        BlankCase.ZERO_DEPTH -> Triple(3.0, 0.0, 2.8)
        BlankCase.NEGATIVE_EAVE -> Triple(3.0, 2.0, -1.5)
        BlankCase.ALL_NAN -> Triple(Double.NaN, Double.NaN, Double.NaN)
        BlankCase.HUGE -> Triple(1e15, 1e15, 1e15)
        BlankCase.TINY -> Triple(1e-12, 1e-12, 1e-12)
    }

    /** 修复报告：逐字段比对原始值与可用值，列出被替换项，未替换记正常。 */
    fun repairReport(model: SpringwellBlankModel): String {
        val parts = ArrayList<String>()
        if (model.rawWidth != model.width) parts.add("面阔修复")
        if (model.rawDepth != model.depth) parts.add("进深修复")
        if (model.rawHeight != model.eaveHeight) parts.add("檐高修复")
        return if (parts.isEmpty()) "三项均正常" else parts.joinToString("、")
    }

    /** 极端归类标签：按单项原始值给出残缺类型，供统计侧分桶直引。 */
    fun classifyExtreme(raw: Double): String = when {
        raw.isNaN() || raw.isInfinite() -> "非数值"
        raw <= 0.0 -> "非正"
        raw > SpringwellBlankModel.HUGE_THRESHOLD -> "极巨"
        raw < SpringwellBlankModel.TINY_THRESHOLD -> "极微"
        else -> "正常"
    }

    /** 原始值是否极巨：超过极巨阈值即视为单位或记录错误。 */
    fun rawIsHuge(raw: Double): Boolean =
        !raw.isNaN() && !raw.isInfinite() && raw > SpringwellBlankModel.HUGE_THRESHOLD

    /** 原始值是否极微：低于极微阈值的正值视为漏录小数点。 */
    fun rawIsTiny(raw: Double): Boolean =
        !raw.isNaN() && !raw.isInfinite() && raw > 0.0 &&
            raw < SpringwellBlankModel.TINY_THRESHOLD

    /** 原始值是否非正：零与负值都不能作为工程尺度。 */
    fun rawIsNonPositive(raw: Double): Boolean =
        !raw.isNaN() && !raw.isInfinite() && raw <= 0.0

    /** 原始值是否非数值：NaN 与无穷都不可参与四则运算。 */
    fun rawIsNonNumeric(raw: Double): Boolean = raw.isNaN() || raw.isInfinite()

    /** 兜底差值：返回 (面阔, 进深, 檐高) 原始值减可用值，正值表示原始偏大。 */
    fun fallbackDelta(model: SpringwellBlankModel): Triple<Double, Double, Double> =
        Triple(
            model.rawWidth - model.width,
            model.rawDepth - model.depth,
            model.rawHeight - model.eaveHeight
        )

    /** 可修复判定：可用值三项齐备即视为空态已兜住，不依赖原始值是否残缺。 */
    fun recoverable(model: SpringwellBlankModel): Boolean = model.isUsable()

    /** 六类典型原始入参全表：按枚举顺序导出，供空态清单逐项核对。 */
    fun allCanonicalRaw(): List<Pair<BlankCase, Triple<Double, Double, Double>>> =
        BlankCase.values().map { it to canonicalRaw(it) }

    /** 注记长度：直取注记字符数，供汇总侧统计提示文案体量。 */
    fun noteLength(model: SpringwellBlankModel): Int = model.note.length

    /** 原始残缺字段数：逐项归类后统计非“正常”的字段个数。 */
    fun rawDefectCount(model: SpringwellBlankModel): Int {
        val raws = listOf(model.rawWidth, model.rawDepth, model.rawHeight)
        return raws.count { classifyExtreme(it) != "正常" }
    }

    /** 是否全字段残缺：三项原始值都非正常，归入全损样例单列。 */
    fun allFieldsDefective(model: SpringwellBlankModel): Boolean =
        rawDefectCount(model) == 3

    /** 可用字段数：三项可用值中为正有限数的个数，供修复进度直引。 */
    fun usableFieldCount(model: SpringwellBlankModel): Int {
        var count = 0
        if (model.width > 0.0) count += 1
        if (model.depth > 0.0) count += 1
        if (model.eaveHeight > 0.0) count += 1
        return count
    }

    /** 情形标签直引：供卡片按枚举取中文名，避免外部直读枚举字段。 */
    fun caseLabel(case: BlankCase): String = case.label
}
