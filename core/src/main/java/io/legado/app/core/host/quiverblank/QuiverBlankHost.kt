package io.legado.app.core.host.quiverblank

/** 极巨上限：任一几何量越过此值判 EXTREME_MAX，夹紧到该上限。 */
private const val EXTREME_MAX = 1.0e6

/** 极微下限：任一非零几何量低于此值判 EXTREME_MIN，抬到该下限。 */
private const val EXTREME_MIN = 1.0e-9

/** 默认零值对象：全 NaN 清洗后的回落值；固定不变，保证空态结果确定。 */
private val DEFAULT_CASE = BlankCase(0.0, 0.0, 0.0, 0.0)

/**
 * quiverblank 清洗宿主：六类空态各归一桶，清洗后给出确定对象。
 * 适用条件：单条入参逐项分档；条目列表为空单独记 EMPTY。全程不抛异常、不返 null。
 */
object QuiverBlankHost {

    /** 批次入口：空列表单独挂 EMPTY 结果；非空逐条 classify，结果次序与原表一致。 */
    fun classifyAll(cases: List<BlankCase>): List<BlankOutcome> {
        if (cases.isEmpty()) {
            return listOf(
                BlankOutcome(BlankBucket.EMPTY, DEFAULT_CASE, DEFAULT_CASE, false, "空甲片：条目列表为空")
            )
        }
        return cases.map { classify(it) }
    }

    /** 单条分档：按全 NaN → 零厚度 → 负叠量 → 极巨 → 极微 → 正常的顺序判定，先命中先归桶。 */
    fun classify(case: BlankCase): BlankOutcome {
        val bucket = bucketOf(case)
        val sanitized = sanitize(case, bucket)
        val recovered = bucket != BlankBucket.OK && bucket != BlankBucket.EMPTY
        return BlankOutcome(
            bucket = bucket,
            original = case,
            sanitized = sanitized,
            recovered = recovered,
            message = messageOf(bucket)
        )
    }

    /** 桶位判定：纯分档不落清洗逻辑，便于单测逐档核对边界口径。 */
    fun bucketOf(case: BlankCase): BlankBucket {
        // 第一档：四项均为 NaN，几何量全部不可用，不再参与比较。
        if (isAllNaN(case)) return BlankBucket.ALL_NAN
        val coerced = coerceNaN(case)
        // 第二档：厚度为零，甲片无叠厚；零厚度合法保留。
        if (coerced.thickness == 0.0) return BlankBucket.ZERO_THICKNESS
        // 第三档：叠量为负；负值不向其他字段扩散。
        if (coerced.overlap < 0.0) return BlankBucket.NEGATIVE_OVERLAP
        // 第四档：任一几何量越过上限。
        if (anyBeyondMax(coerced)) return BlankBucket.EXTREME_MAX
        // 第五档：任一非零几何量低于下限。
        if (anyBelowMin(coerced)) return BlankBucket.EXTREME_MIN
        return BlankBucket.OK
    }

    /** 清洗入口：按桶位给出确定对象；全 NaN 回落默认值，负叠量夹零，极巨夹紧，极微抬升。 */
    fun sanitize(case: BlankCase, bucket: BlankBucket): BlankCase {
        return when (bucket) {
            BlankBucket.ALL_NAN -> DEFAULT_CASE
            BlankBucket.NEGATIVE_OVERLAP -> coerceNaN(case).copy(overlap = 0.0)
            BlankBucket.EXTREME_MAX -> clampToMax(coerceNaN(case))
            BlankBucket.EXTREME_MIN -> floorToMin(coerceNaN(case))
            BlankBucket.ZERO_THICKNESS -> coerceNaN(case)
            BlankBucket.EMPTY -> DEFAULT_CASE
            BlankBucket.OK -> coerceNaN(case)
        }
    }

    /** 桶位记记文案：每档一句固定说明；不含随机量，重复调用一致。 */
    private fun messageOf(bucket: BlankBucket): String {
        return when (bucket) {
            BlankBucket.EMPTY -> "空甲片：条目列表为空"
            BlankBucket.ZERO_THICKNESS -> "厚度为零，记零厚度档"
            BlankBucket.NEGATIVE_OVERLAP -> "负叠量夹回零"
            BlankBucket.ALL_NAN -> "四项均为 NaN，回落默认零值"
            BlankBucket.EXTREME_MAX -> "极巨值夹紧到上限"
            BlankBucket.EXTREME_MIN -> "极微值抬到下限"
            BlankBucket.OK -> "正常入参，原值放行"
        }
    }

    /** 确定性描述串：桶位中文名加清洗后四项，供记记留痕。 */
    fun describe(outcome: BlankOutcome): String {
        val s = outcome.sanitized
        return outcome.bucket.label + "(" + s.length + "," + s.width + "," + s.thickness + "," + s.overlap + ")"
    }

    /** 默认零值访问器：供上层在空态下取确定兜底对象，不暴露内部可变状态。 */
    fun defaultCase(): BlankCase = DEFAULT_CASE

    /** 极巨上限访问器：统计与展示统一从这里取阈值，避免常量散落。 */
    fun extremeMax(): Double = EXTREME_MAX

    /** 极微下限访问器：与极巨上限成对，口径一致。 */
    fun extremeMin(): Double = EXTREME_MIN

    /** 是否可回收：非 OK 且非 EMPTY 才算经清洗回收；EMPTY 是列表级空态，无单条可修。 */
    fun isRecoverable(bucket: BlankBucket): Boolean {
        return bucket != BlankBucket.OK && bucket != BlankBucket.EMPTY
    }

    /** 桶位按中文名反查：未知名返回 null，避免上层把文案误当桶位。 */
    fun bucketByLabel(label: String): BlankBucket? {
        return BlankBucket.values().firstOrNull { it.label == label }
    }

    /** 批量清洗入口：返回每条清洗后的确定对象表；次序与原表一致，空表返回空表。 */
    fun sanitizeAll(cases: List<BlankCase>): List<BlankCase> {
        return classifyAll(cases).map { it.sanitized }
    }

    /** 是否正常档：桶位判定为 OK 即真；供上层在不构造结果对象时快速预检。 */
    fun isNormal(case: BlankCase): Boolean {
        return bucketOf(case) == BlankBucket.OK
    }

    /** 桶位序编号：对外暴露枚举 order，便于展示排序与落档核对。 */
    fun orderOf(bucket: BlankBucket): Int {
        return bucket.order
    }

    /** 首条清洗对象：批次首条的清洗结果；空表返回 null，由上层走默认值分支。 */
    fun firstSanitized(cases: List<BlankCase>): BlankCase? {
        if (cases.isEmpty()) return null
        return classifyAll(cases).firstOrNull()?.sanitized
    }

    /** 桶位全集：按 order 序返回全部桶位，供分布表初始化与展示遍历。 */
    fun allBuckets(): List<BlankBucket> {
        return BlankBucket.values().sortedBy { it.order }
    }

    /** 全 NaN 判定：四项同时为 NaN 才归 ALL_NAN；部分 NaN 走预处理夹零分支。 */
    private fun isAllNaN(case: BlankCase): Boolean {
        return case.length.isNaN() && case.width.isNaN() && case.thickness.isNaN() && case.overlap.isNaN()
    }

    /** NaN 清洗：单字段 NaN 夹为零；有限值原样保留，保证后续比较拿到确定数。 */
    private fun coerceNaN(case: BlankCase): BlankCase {
        return BlankCase(
            length = if (case.length.isNaN()) 0.0 else case.length,
            width = if (case.width.isNaN()) 0.0 else case.width,
            thickness = if (case.thickness.isNaN()) 0.0 else case.thickness,
            overlap = if (case.overlap.isNaN()) 0.0 else case.overlap
        )
    }

    /** 极巨判定：任一字段大于上限即命中；叠量与厚度同口径参与。 */
    private fun anyBeyondMax(case: BlankCase): Boolean {
        return case.length > EXTREME_MAX || case.width > EXTREME_MAX ||
            case.thickness > EXTREME_MAX || case.overlap > EXTREME_MAX
    }

    /** 极巨夹紧：逐字段与上限取小；未越界字段保持原值。 */
    private fun clampToMax(case: BlankCase): BlankCase {
        return BlankCase(
            length = case.length.coerceAtMost(EXTREME_MAX),
            width = case.width.coerceAtMost(EXTREME_MAX),
            thickness = case.thickness.coerceAtMost(EXTREME_MAX),
            overlap = case.overlap.coerceAtMost(EXTREME_MAX)
        )
    }

    /** 极微判定：任一字段非零且低于下限即命中；零值跳过，避免把零厚度误判成极微。 */
    private fun anyBelowMin(case: BlankCase): Boolean {
        return isTiny(case.length) || isTiny(case.width) || isTiny(case.thickness) || isTiny(case.overlap)
    }

    /** 单字段极微判定：非零且绝对值小于下限；负值已在负叠量档先行处理。 */
    private fun isTiny(value: Double): Boolean {
        return value != 0.0 && value < EXTREME_MIN
    }

    /** 极微抬升：逐字段非零且低于下限者抬到下限；零值与正常值保持不变。 */
    private fun floorToMin(case: BlankCase): BlankCase {
        return BlankCase(
            length = floorField(case.length),
            width = floorField(case.width),
            thickness = floorField(case.thickness),
            overlap = floorField(case.overlap)
        )
    }

    /** 单字段抬升：零值保留，极微值抬到下限，其余原样。 */
    private fun floorField(value: Double): Double {
        if (value == 0.0) return 0.0
        if (value < EXTREME_MIN) return EXTREME_MIN
        return value
    }
}
