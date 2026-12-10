package io.legado.app.core.host.hucksterblank

/**
 * 空态兜底 Host：对六种异常输入给出确定归类与规整数值。
 *
 * 归类优先级自上而下，先命中先返回；每条优先级的理由写在分支注释里。
 * 本对象的方法永不抛异常、永不返回 null，所有出参数值经 [normalize] 规整为有限值。
 */
object HucksterblankHost {

    /** 极巨上界（米 / 档）：超过该量级视为把整条街区或整座城填进了摊面字段。 */
    const val OVERSIZE_BOUND = 1_000_000.0

    /** 极微下界：有限正值低于该粒度时，测量误差已压倒数值本身。 */
    const val TINY_BOUND = 1.0e-9

    /**
     * 主入口：归类 + 规整一步完成。
     * 输入可以是任意双精度值，包括 NaN、正负无穷、负值与极端量级。
     * 归类与规整同出一帧，展示层拿到的 kind 与数值口径一致，不会出现类别已兜底而数值仍留脏值的错位。
     */
    fun classify(input: BlankInput): BlankReport {
        val kind = classifyKind(input)
        return BlankReport(
            kind = kind,
            normalizedWidth = normalize(input.width),
            normalizedDepth = normalize(input.depth),
            normalizedStalls = normalize(input.stalls),
            note = noteFor(kind, input)
        )
    }

    /**
     * 归类判定。
     * 优先级理由：全 NaN 是“无数据”，比任何量级异常都更根本，须最先挡下；
     * 极巨与极微是量级问题，先于符号/零值问题，避免极端值被零值分支截走；
     * 负档位、空摊面、零进深是常规几何/计数语义问题，排在最后依次判定。
     */
    private fun classifyKind(input: BlankInput): BlankKind {
        if (input.width.isNaN() && input.depth.isNaN() && input.stalls.isNaN()) {
            return BlankKind.ALL_NAN
        }
        if (isOversize(input.width) || isOversize(input.depth) || isOversize(input.stalls)) {
            return BlankKind.OVERSIZE
        }
        if (isTiny(input.width) || isTiny(input.depth) || isTiny(input.stalls)) {
            return BlankKind.TINY
        }
        if (input.stalls < 0.0) {
            return BlankKind.NEGATIVE_STALL
        }
        if (input.width == 0.0) {
            return BlankKind.EMPTY_SURFACE
        }
        if (input.depth == 0.0) {
            return BlankKind.ZERO_DEPTH
        }
        return BlankKind.NORMAL
    }

    /** 极巨判定：无穷大或超过上界；负值不按极巨处理，交给语义分支。 */
    private fun isOversize(value: Double): Boolean =
        value.isInfinite() || value > OVERSIZE_BOUND

    /** 极微判定：有限正值且小于粒度下界；0 与负值不归极微。 */
    private fun isTiny(value: Double): Boolean =
        value.isFinite() && value > 0.0 && value < TINY_BOUND

    /**
     * 数值规整：NaN 记 0；正负无穷钳制到上界（保留符号）；有限值原样带回。
     * 为什么 NaN 记 0 而不是另存标记：归类已由 kind 承担，报告数值只供展示兜底，
     * 0 是最不会误导后续加法/比较的缺省值。
     */
    fun normalize(value: Double): Double = when {
        value.isNaN() -> 0.0
        value == Double.POSITIVE_INFINITY -> OVERSIZE_BOUND
        value == Double.NEGATIVE_INFINITY -> -OVERSIZE_BOUND
        else -> value
    }

    /** 归类说明：按 kind 生成固定口径文案，附带原始量级提示。 */
    private fun noteFor(kind: BlankKind, input: BlankInput): String = when (kind) {
        BlankKind.EMPTY_SURFACE -> "宽为 0，摊面不存在，按空摊面兜底展示"
        BlankKind.ZERO_DEPTH -> "进深为 0，不构成可经营铺位，按零进深兜底展示"
        BlankKind.NEGATIVE_STALL -> "档位数为负（${input.stalls}），与计数语义冲突，按负档位兜底"
        BlankKind.ALL_NAN -> "三项参数全部缺值（NaN），无任何可计算数据"
        BlankKind.OVERSIZE -> "存在超过规模上界 $OVERSIZE_BOUND 的指标，按极巨输入兜底"
        BlankKind.TINY -> "存在低于计量粒度 $TINY_BOUND 的正值，按极微输入兜底"
        BlankKind.NORMAL -> "常规输入，未命中兜底类"
    }

    /** 批量归类辅助：逐条走 [classify]，不抛异常。 */
    fun classifyAll(inputs: List<BlankInput>): List<BlankReport> =
        inputs.map { classify(it) }

    /**
     * 单字段异常判定。
     * 判定顺序与总体归类一致：先缺值/无穷，再量级，再符号与零值；
     * 同一字段只记一种最根本的异常，避免一个值挂多个标签。
     */
    fun fieldIssue(value: Double): FieldIssue = when {
        value.isNaN() -> FieldIssue.NAN
        value.isInfinite() -> FieldIssue.INFINITE
        value > OVERSIZE_BOUND -> FieldIssue.OVERSIZE
        value.isFinite() && value > 0.0 && value < TINY_BOUND -> FieldIssue.TINY
        value < 0.0 -> FieldIssue.NEGATIVE
        value == 0.0 -> FieldIssue.ZERO
        else -> FieldIssue.OK
    }

    /** 逐字段诊断：总体报告与三份字段报告同时给出，字段名固定为宽/进深/档位。 */
    fun diagnose(input: BlankInput): BlankDiagnosis {
        val overall = classify(input)
        val width = fieldReport("宽", input.width)
        val depth = fieldReport("进深", input.depth)
        val stalls = fieldReport("档位", input.stalls)
        return BlankDiagnosis(overall, width, depth, stalls)
    }

    /** 字段报告装配：异常类型 + 原始值 + 规整值。 */
    private fun fieldReport(field: String, raw: Double): FieldReport =
        FieldReport(
            field = field,
            issue = fieldIssue(raw),
            raw = raw,
            normalized = normalize(raw)
        )

    /** 批量诊断辅助：逐条走 [diagnose]，不抛异常。 */
    fun diagnoseAll(inputs: List<BlankInput>): List<BlankDiagnosis> =
        inputs.map { diagnose(it) }

    /**
     * 规整结果自检：三项数值都必须有限且落在规模上界之内。
     * 供兜底链路收尾前复查，防止钳制遗漏把无穷值带进展示层。
     */
    fun isNormalized(report: BlankReport): Boolean =
        report.normalizedWidth.isFinite() &&
            report.normalizedDepth.isFinite() &&
            report.normalizedStalls.isFinite() &&
            kotlin.math.abs(report.normalizedWidth) <= OVERSIZE_BOUND &&
            kotlin.math.abs(report.normalizedDepth) <= OVERSIZE_BOUND &&
            kotlin.math.abs(report.normalizedStalls) <= OVERSIZE_BOUND

    /** 诊断是否任一字段异常：三个字段异常类型全为 OK 才算整份干净。 */
    fun hasAnyAnomaly(diagnosis: BlankDiagnosis): Boolean =
        diagnosis.width.issue != FieldIssue.OK ||
            diagnosis.depth.issue != FieldIssue.OK ||
            diagnosis.stalls.issue != FieldIssue.OK

    /**
     * 按兜底类给修复提示：提示面向补录环节，不自动改数。
     * 常规输入返回空提示；各类提示口径固定，便于测试逐条对照。
     */
    fun repairHint(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_SURFACE -> "补录摊面宽度，宽度为零无法构成摊面"
        BlankKind.ZERO_DEPTH -> "补录进深，进深为零仅为临街皮面"
        BlankKind.NEGATIVE_STALL -> "核对档位数，计数不允许为负"
        BlankKind.ALL_NAN -> "三项参数均缺值，需重新采集摊面数据"
        BlankKind.OVERSIZE -> "指标超出规模上界，确认是否误填整条街区数据"
        BlankKind.TINY -> "指标低于计量粒度，确认单位是否换算错误"
        BlankKind.NORMAL -> ""
    }
}
