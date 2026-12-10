package io.legado.app.core.host.heelwear

/**
 * 六种兜底宿主：异常输入逐条归类并钳出安全值。
 * 判定顺序写死：先拦全 NaN，再拦其余非有限值，再比符号与零值，最后比上下限；
 * 任何支路都返确定对象，不返 null、不抛异常。
 */
class HeelWearHost {

    /**
     * 兜底主入口。
     * 为什么这个顺序：NaN 与任何数比较都为 false，若先比符号或区间，脏值会漏到
     * 正常支路；故非有限值最优先。负长、零值、越界依次收口，保证每类输入只落一个类别。
     */
    fun resolve(length: Double, width: Double, height: Double): BlankOutcome {
        if (BlankFinite.allNaN(length, width, height)) {
            return fallback(BlankKind.ALL_NAN, HeelWearSpec.DEFAULT_LENGTH, HeelWearSpec.DEFAULT_WIDTH, HeelWearSpec.DEFAULT_HEIGHT)
        }
        if (BlankFinite.anyNonFinite(length, width, height)) {
            // 正负无穷按极巨支路收口，钳到上限内安全值。
            return fallback(BlankKind.OVERSIZE, clampLength(length), clampWidth(width), clampHeight(height))
        }
        if (length < 0.0 || width < 0.0 || height < 0.0) {
            // 任一尺寸为负皆归负料支路；长度为负是主口径，宽/高负向同属录入反向。
            return fallback(BlankKind.NEGATIVE_LENGTH, clampLength(length), clampWidth(width), clampHeight(height))
        }
        if (length == 0.0 && width == 0.0 && height == 0.0) {
            return fallback(BlankKind.EMPTY_BOARD, HeelWearSpec.DEFAULT_LENGTH, HeelWearSpec.DEFAULT_WIDTH, HeelWearSpec.DEFAULT_HEIGHT)
        }
        if (height == 0.0) {
            return fallback(BlankKind.ZERO_TOOTH, clampLength(length), clampWidth(width), HeelWearSpec.MIN_DIM)
        }
        if (length > HeelWearSpec.MAX_LENGTH || width > HeelWearSpec.MAX_WIDTH || height > HeelWearSpec.MAX_HEIGHT) {
            return fallback(BlankKind.OVERSIZE, clampLength(length), clampWidth(width), clampHeight(height))
        }
        if (length < HeelWearSpec.MIN_DIM || width < HeelWearSpec.MIN_DIM || height < HeelWearSpec.MIN_DIM) {
            return fallback(BlankKind.TINY, clampLength(length), clampWidth(width), clampHeight(height))
        }
        return BlankOutcome(
            kind = BlankKind.NORMAL,
            safeLength = length,
            safeWidth = width,
            safeHeight = height,
            code = BlankCode.OK,
            note = BlankNotes.noteOf(BlankKind.NORMAL)
        )
    }

    /** 兜底回执组装：类别、钳位安全值与注记一并带出，code 恒为 FALLBACK。 */
    private fun fallback(kind: BlankKind, length: Double, width: Double, height: Double): BlankOutcome {
        return BlankOutcome(
            kind = kind,
            safeLength = length,
            safeWidth = width,
            safeHeight = height,
            code = BlankCode.FALLBACK,
            note = BlankNotes.noteOf(kind)
        )
    }

    /** 板长钳位：非有限走默认值，负值与越界分别收口到下限/上限。 */
    private fun clampLength(length: Double): Double = when {
        !length.isFinite() -> HeelWearSpec.DEFAULT_LENGTH
        length < HeelWearSpec.MIN_DIM -> HeelWearSpec.MIN_DIM
        length > HeelWearSpec.MAX_LENGTH -> HeelWearSpec.MAX_LENGTH
        else -> length
    }

    /** 板宽钳位：口径同板长，上限取板宽上限。 */
    private fun clampWidth(width: Double): Double = when {
        !width.isFinite() -> HeelWearSpec.DEFAULT_WIDTH
        width < HeelWearSpec.MIN_DIM -> HeelWearSpec.MIN_DIM
        width > HeelWearSpec.MAX_WIDTH -> HeelWearSpec.MAX_WIDTH
        else -> width
    }

    /** 齿高钳位：口径同上，上限取齿高上限。 */
    private fun clampHeight(height: Double): Double = when {
        !height.isFinite() -> HeelWearSpec.DEFAULT_HEIGHT
        height < HeelWearSpec.MIN_DIM -> HeelWearSpec.MIN_DIM
        height > HeelWearSpec.MAX_HEIGHT -> HeelWearSpec.MAX_HEIGHT
        else -> height
    }

    /** 分类别名：与 resolve 同链路，供上层按“归类”语义调用，结果一致。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun classify(length: Double, width: Double, height: Double): BlankOutcome {
        return resolve(length, width, height)
    }

    /** 安全默认料三元组：全 NaN 与空板支路共用这组定值，不各处散写默认数。 */
    fun defaults(): Triple<Double, Double, Double> {
        return Triple(HeelWearSpec.DEFAULT_LENGTH, HeelWearSpec.DEFAULT_WIDTH, HeelWearSpec.DEFAULT_HEIGHT)
    }

    /** 摘出轻量摘要：类别、回执码与注记，不含安全值，供列表展示。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun summaryOf(outcome: BlankOutcome): BlankSummary {
        return BlankSummary(
            kind = outcome.kind,
            code = outcome.code,
            note = outcome.note
        )
    }

    /** 类别中文名直出，供注记落档。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun describeKind(kind: BlankKind): String = BlankNotes.noteOf(kind)

    /** 取兜底安全值三元组：长、宽、齿高顺序与输入一致，便于上层批量落料。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun safeTriple(outcome: BlankOutcome): Triple<Double, Double, Double> {
        return Triple(outcome.safeLength, outcome.safeWidth, outcome.safeHeight)
    }

    /** 类别对应回执码：正常件 OK，其余六类 FALLBACK；与 resolve 口径一致。 */
    fun codeOf(kind: BlankKind): BlankCode {
        return if (kind == BlankKind.NORMAL) BlankCode.OK else BlankCode.FALLBACK
    }

    /** 全部兜底类别清单：六类异常加正常对照，供自检逐项核对不漏类。 */
    fun kindList(): List<BlankKind> = BlankCatalog.allKinds()

    /** 异常兜底类别清单：不含正常件，命中率统计只数这六类。 */
    fun fallbackKindList(): List<BlankKind> = BlankCatalog.fallbackKinds()

    /** 默认料注记：把安全默认长宽高拼成一行，随全 NaN 回执备查。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun defaultsNote(): String {
        val d = defaults()
        return "默认料 长 ${d.first}mm / 宽 ${d.second}mm / 齿高 ${d.third}mm"
    }

    /** 批量解析：逐条走同一兜底链路，顺序与入参一致，不并发不改原值。 */
    fun resolveBatch(inputs: List<Triple<Double, Double, Double>>): List<BlankOutcome> {
        return inputs.map { resolve(it.first, it.second, it.third) }
    }

    /** 批量报告：回执清单外加兜底数与正常数，便于上层一次对账。 */
    fun batchReport(inputs: List<Triple<Double, Double, Double>>): BatchReport {
        val outcomes = resolveBatch(inputs)
        val fallback = outcomes.count { it.code == BlankCode.FALLBACK }
        val normal = outcomes.size - fallback
        return BatchReport(outcomes = outcomes, fallbackCount = fallback, normalCount = normal)
    }

    /** 是否正常件：供上层按布尔快速分流，不必再比对枚举。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun isNormal(outcome: BlankOutcome): Boolean = outcome.kind == BlankKind.NORMAL
}
