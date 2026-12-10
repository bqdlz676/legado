package io.legado.app.core.host.hiltsocketblank

/**
 * 六种兜底宿主。
 * 为什么每类单独分支：不同脏数据的清洗策略不同——空件回默认参照、零宽抬到最小、
 * 负厚取正、NaN 替换、极巨夹到上限、极微抬到下限；混在一个泛化函数里容易互相覆盖。
 * 适用条件：输入再脏也返回确定对象，字段全部有限非空，绝不抛异常、绝不返回 null。
 */
class SwordFallbackHost {

    /** 主入口：按请求场景分发到对应清洗分支。
     * 六类脏数据各自独立收口，避免一套泛化清洗互相覆盖，清洗口径可逐类回溯。 */
    fun resolve(request: FallbackRequest): FallbackResponse = when (request.kind) {
        FallbackKind.EMPTY_BLADE -> resolveEmpty(request)
        FallbackKind.ZERO_WIDTH -> resolveZeroWidth(request)
        FallbackKind.NEGATIVE_SPINE -> resolveNegativeSpine(request)
        FallbackKind.ALL_NAN -> resolveAllNan(request)
        FallbackKind.OVERSIZED -> resolveOversized(request)
        FallbackKind.UNDERSIZED -> resolveUndersized(request)
    }

    /** 批量兜底：顺序保留，逐条调用 resolve。 */
    fun resolveAll(requests: List<FallbackRequest>): List<FallbackResponse> =
        requests.map { resolve(it) }

    /** 空剑身：三项都回默认参照，安全面积记零，注明是空件而非计算结果。 */
    private fun resolveEmpty(request: FallbackRequest): FallbackResponse = FallbackResponse(
        kind = request.kind,
        canonicalLengthMm = FallbackBounds.DEFAULT_LENGTH_MM,
        canonicalWidthMm = FallbackBounds.DEFAULT_WIDTH_MM,
        canonicalThicknessMm = FallbackBounds.DEFAULT_THICKNESS_MM,
        safeAreaSqMm = 0.0,
        message = "空剑身：暂无几何尺寸，已挂默认参照件，面积按零登记",
        code = request.kind.code
    )

    /** 零刃宽：宽度抬到最小刃宽；长宽厚其余两项取合法值，非法则回默认。 */
    private fun resolveZeroWidth(request: FallbackRequest): FallbackResponse {
        val len = sanitizeLength(request.lengthMm)
        val thick = sanitizeThickness(request.spineThicknessMm)
        val width = FallbackBounds.MIN_WIDTH_MM
        return FallbackResponse(
            kind = request.kind,
            canonicalLengthMm = len,
            canonicalWidthMm = width,
            canonicalThicknessMm = thick,
            safeAreaSqMm = len * width,
            message = "零刃宽：宽度抬到最小刃宽，其余尺寸按合法值兜底",
            code = request.kind.code
        )
    }

    /** 负脊厚：脊厚取绝对值后再夹到最小厚度，避免负体积进入台账。 */
    private fun resolveNegativeSpine(request: FallbackRequest): FallbackResponse {
        val len = sanitizeLength(request.lengthMm)
        val width = sanitizeWidth(request.widthMm)
        val absThick = if (request.spineThicknessMm.isFinite()) {
            kotlin.math.abs(request.spineThicknessMm)
        } else {
            FallbackBounds.DEFAULT_THICKNESS_MM
        }
        val thick = absThick.coerceIn(FallbackBounds.MIN_THICKNESS_MM, FallbackBounds.MAX_THICKNESS_MM)
        return FallbackResponse(
            kind = request.kind,
            canonicalLengthMm = len,
            canonicalWidthMm = width,
            canonicalThicknessMm = thick,
            safeAreaSqMm = len * width,
            message = "负脊厚：已取绝对值并夹到厚度合法区间",
            code = request.kind.code
        )
    }

    /** 参数全 NaN：三项全部回默认参照，不保留任何脏值。 */
    private fun resolveAllNan(request: FallbackRequest): FallbackResponse {
        val len = FallbackBounds.DEFAULT_LENGTH_MM
        val width = FallbackBounds.DEFAULT_WIDTH_MM
        val thick = FallbackBounds.DEFAULT_THICKNESS_MM
        return FallbackResponse(
            kind = request.kind,
            canonicalLengthMm = len,
            canonicalWidthMm = width,
            canonicalThicknessMm = thick,
            safeAreaSqMm = len * width,
            message = "参数全 NaN：已替换为默认参照尺寸，待补录实测数据",
            code = request.kind.code
        )
    }

    /** 极巨超限：三项各自夹到合法区间上限，零值也回抬到下限，保证产物在界内。 */
    private fun resolveOversized(request: FallbackRequest): FallbackResponse {
        val len = request.lengthMm.coerceFinite(
            FallbackBounds.DEFAULT_LENGTH_MM
        ).coerceIn(FallbackBounds.MIN_LENGTH_MM, FallbackBounds.MAX_LENGTH_MM)
        val width = request.widthMm.coerceFinite(
            FallbackBounds.DEFAULT_WIDTH_MM
        ).coerceIn(FallbackBounds.MIN_WIDTH_MM, FallbackBounds.MAX_WIDTH_MM)
        val thick = request.spineThicknessMm.coerceFinite(
            FallbackBounds.DEFAULT_THICKNESS_MM
        ).coerceIn(FallbackBounds.MIN_THICKNESS_MM, FallbackBounds.MAX_THICKNESS_MM)
        return FallbackResponse(
            kind = request.kind,
            canonicalLengthMm = len,
            canonicalWidthMm = width,
            canonicalThicknessMm = thick,
            safeAreaSqMm = len * width,
            message = "极巨超限：尺寸已夹到允许区间，超限部分截去",
            code = request.kind.code
        )
    }

    /** 极微不足：三项各自抬到下限，同时夹到上限，防止近零件被误判为成剑。 */
    private fun resolveUndersized(request: FallbackRequest): FallbackResponse {
        val len = request.lengthMm.coerceFinite(
            FallbackBounds.DEFAULT_LENGTH_MM
        ).coerceIn(FallbackBounds.MIN_LENGTH_MM, FallbackBounds.MAX_LENGTH_MM)
        val width = request.widthMm.coerceFinite(
            FallbackBounds.DEFAULT_WIDTH_MM
        ).coerceIn(FallbackBounds.MIN_WIDTH_MM, FallbackBounds.MAX_WIDTH_MM)
        val thick = request.spineThicknessMm.coerceFinite(
            FallbackBounds.DEFAULT_THICKNESS_MM
        ).coerceIn(FallbackBounds.MIN_THICKNESS_MM, FallbackBounds.MAX_THICKNESS_MM)
        return FallbackResponse(
            kind = request.kind,
            canonicalLengthMm = len,
            canonicalWidthMm = width,
            canonicalThicknessMm = thick,
            safeAreaSqMm = len * width,
            message = "极微不足：尺寸已抬到允许区间，不足部分补足",
            code = request.kind.code
        )
    }

    /** 长度清洗：非有限回默认，负值取反后再夹区间。 */
    private fun sanitizeLength(value: Double): Double {
        if (!value.isFinite()) return FallbackBounds.DEFAULT_LENGTH_MM
        val positive = if (value < 0.0) -value else value
        return positive.coerceIn(FallbackBounds.MIN_LENGTH_MM, FallbackBounds.MAX_LENGTH_MM)
    }

    /** 宽度清洗：规则同长度，独立函数便于后续单独调阈值。 */
    private fun sanitizeWidth(value: Double): Double {
        if (!value.isFinite()) return FallbackBounds.DEFAULT_WIDTH_MM
        val positive = if (value < 0.0) -value else value
        return positive.coerceIn(FallbackBounds.MIN_WIDTH_MM, FallbackBounds.MAX_WIDTH_MM)
    }

    /** 厚度清洗：规则同长度，独立函数便于后续单独调阈值。 */
    private fun sanitizeThickness(value: Double): Double {
        if (!value.isFinite()) return FallbackBounds.DEFAULT_THICKNESS_MM
        val positive = if (value < 0.0) -value else value
        return positive.coerceIn(FallbackBounds.MIN_THICKNESS_MM, FallbackBounds.MAX_THICKNESS_MM)
    }

    /** 从原始脏数据判定场景：供录入侧先归类再走对应兜底。 */
    fun detectKind(lengthMm: Double, widthMm: Double, spineThicknessMm: Double): FallbackKind {
        val allNan = !lengthMm.isFinite() && !widthMm.isFinite() && !spineThicknessMm.isFinite()
        if (allNan) return FallbackKind.ALL_NAN
        if (lengthMm == 0.0 && widthMm == 0.0 && spineThicknessMm == 0.0) {
            return FallbackKind.EMPTY_BLADE
        }
        if (widthMm == 0.0 || (widthMm.isFinite() && widthMm < 0.0)) return FallbackKind.ZERO_WIDTH
        if (spineThicknessMm.isFinite() && spineThicknessMm < 0.0) return FallbackKind.NEGATIVE_SPINE
        val over = lengthMm > FallbackBounds.MAX_LENGTH_MM ||
            widthMm > FallbackBounds.MAX_WIDTH_MM ||
            spineThicknessMm > FallbackBounds.MAX_THICKNESS_MM
        if (over) return FallbackKind.OVERSIZED
        val under = lengthMm < FallbackBounds.MIN_LENGTH_MM ||
            widthMm < FallbackBounds.MIN_WIDTH_MM ||
            spineThicknessMm < FallbackBounds.MIN_THICKNESS_MM
        if (under) return FallbackKind.UNDERSIZED
        return FallbackKind.EMPTY_BLADE
    }

    /** 场景码反查枚举：台账按码回显时使用；无匹配返回 null，由调用方记未知码。 */
    fun kindFromCode(code: Int): FallbackKind? =
        enumValues<FallbackKind>().firstOrNull { it.code == code }

    /** 构造默认请求：给定场景时三项置零，由对应分支给默认参照尺寸。 */
    fun defaultRequest(kind: FallbackKind): FallbackRequest =
        FallbackRequest(kind, 0.0, 0.0, 0.0)

    /** 批量识别：对原始三元组逐条归类，顺序保留。 */
    fun detectAll(raw: List<Triple<Double, Double, Double>>): List<FallbackKind> =
        raw.map { detectKind(it.first, it.second, it.third) }
}

/** Double 扩展：非有限回默认值，有限则保留原值。 */
private fun Double.coerceFinite(default: Double): Double =
    if (this.isFinite()) this else default
