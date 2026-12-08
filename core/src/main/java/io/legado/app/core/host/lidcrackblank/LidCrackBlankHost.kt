package io.legado.app.core.host.lidcrackblank

/**
 * 印泥盒六种兜底注记——兜底层。
 * 职责：为六类异常入参各造一个确定对象。
 * 为什么兜底对象也带尺寸字段：上游台账按统一模型落表，缺哪一路就在哪一路留占位值，
 * 不必为异常单开一张表；派生量一律安全缺省，绝不从异常尺寸反推体积。
 */
class LidCrackBlankHost {

    /** 兜底一：空盒身，三路尺寸全缺，按零值占位。 */
    fun emptyBody(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_EMPTY_BODY,
        diameterMm = 0.0,
        depthMm = 0.0,
        lidDiameterMm = 0.0,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "空盒身：未登记任何尺寸，按空样留档",
    )

    /** 兜底二：零盒径，口径为 0，盒深与盖径给安全占位。 */
    fun zeroDiameter(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_ZERO_DIAMETER,
        diameterMm = 0.0,
        depthMm = REFERENCE_MIN_MM,
        lidDiameterMm = REFERENCE_MIN_MM,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "零盒径：口径为零，内腔无容积",
    )

    /** 兜底三：负盒深，深度取负向占位值，其余给安全占位。 */
    fun negativeDepth(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_NEG_DEPTH,
        diameterMm = REFERENCE_MIN_MM,
        depthMm = -1.0,
        lidDiameterMm = REFERENCE_MIN_MM,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "负盒深：深度为负，物理上不成立，按坏样留档",
    )

    /** 兜底四：参数全 NaN，三路尺寸都记 NaN；对象本身非空，派生量仍为安全缺省。 */
    fun allNaN(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_ALL_NAN,
        diameterMm = Double.NaN,
        depthMm = Double.NaN,
        lidDiameterMm = Double.NaN,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "参数全 NaN：三路尺寸均为非数值，未参与任何运算",
    )

    /** 兜底五：极巨，三路尺寸取超上限占位值，触发超上限兜底。 */
    fun tooHuge(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_TOO_HUGE,
        diameterMm = REFERENCE_MAX_MM * 100.0,
        depthMm = REFERENCE_MAX_MM * 5.0,
        lidDiameterMm = REFERENCE_MAX_MM * 100.0,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "极巨：尺寸远超工艺上限，按超规格样留档",
    )

    /** 兜底六：极微，三路尺寸取低于下限占位值，触发下限兜底。 */
    fun tooTiny(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_TOO_TINY,
        diameterMm = 0.5,
        depthMm = 0.1,
        lidDiameterMm = 0.5,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = "极微：尺寸低于工艺下限，按残微型样留档",
    )

    /**
     * 一次取全六种兜底，供自检与台账批量铺底。
     * 顺序固定为类别码 1–6，重跑结果一致，不随集合遍历顺序漂移。
     */
    fun allFallbacks(): List<LidCrackBlankModel> = listOf(
        emptyBody(),
        zeroDiameter(),
        negativeDepth(),
        allNaN(),
        tooHuge(),
        tooTiny(),
    )

    /**
     * 按类别码取兜底对象。
     * 为什么留这个分派口：上层只拿到类别码时不必知道六个工厂方法名；未知码回退空盒身，
     * 保证分派永远有确定对象返回。
     */
    fun resolve(kind: Int): LidCrackBlankModel = when (kind) {
        BLANK_ZERO_DIAMETER -> zeroDiameter()
        BLANK_NEG_DEPTH -> negativeDepth()
        BLANK_ALL_NAN -> allNaN()
        BLANK_TOO_HUGE -> tooHuge()
        BLANK_TOO_TINY -> tooTiny()
        else -> emptyBody()
    }

    /**
     * 对一路原始尺寸做兜底归类。
     * 判定顺序（为什么）：先拦非有限值，再看全零空身，再看零径、负深，最后比上下限；
     * 每一类只归一个兜底，便于台账定位坏样属于哪一路。
     *
     * @return 命中的兜底对象；三路尺寸都在工艺档内时返回 kind 为 [BLANK_CLEAN] 的占位对象
     */
    fun sanitize(diameterMm: Double, depthMm: Double, lidDiameterMm: Double): LidCrackBlankModel {
        if (!diameterMm.isFinite() || !depthMm.isFinite() || !lidDiameterMm.isFinite()) {
            return allNaN()
        }
        if (diameterMm == 0.0 && depthMm == 0.0 && lidDiameterMm == 0.0) {
            return emptyBody()
        }
        if (diameterMm == 0.0) {
            return zeroDiameter()
        }
        if (depthMm < 0.0) {
            return negativeDepth()
        }
        if (diameterMm > REFERENCE_MAX_MM || depthMm > REFERENCE_MAX_MM || lidDiameterMm > REFERENCE_MAX_MM) {
            return tooHuge()
        }
        if (diameterMm < REFERENCE_MIN_MM || depthMm < REFERENCE_MIN_MM || lidDiameterMm < REFERENCE_MIN_MM) {
            return tooTiny()
        }
        // 正常工艺档内的输入不属兜底，给哨兵对象，调用方据此转正常流程。
        return LidCrackBlankModel(
            kind = BLANK_CLEAN,
            diameterMm = diameterMm,
            depthMm = depthMm,
            lidDiameterMm = lidDiameterMm,
            capacityMl = 0.0,
            rimWidthMm = 0.0,
            stamps = 0L,
            note = "参数在工艺档内，可走正常形制流程",
        )
    }

    /** 取指定类别的说明文案；类别码越界返回空串。 */
    fun describe(kind: Int): String {
        return FALLBACK_DESCRIPTIONS[kind] ?: ""
    }

    /** 判断类别码是否属于六类兜底；哨兵 BLANK_CLEAN 不在其内。 */
    fun isFallback(kind: Int): Boolean {
        return kind in BLANK_EMPTY_BODY..BLANK_TOO_TINY
    }

    /**
     * 只返回原始尺寸命中的兜底类别码。
     * 口径与 [sanitize] 一致，供上层只要分类、不要对象的场景使用；正常档内返回 [BLANK_CLEAN]。
     */
    fun kindOf(diameterMm: Double, depthMm: Double, lidDiameterMm: Double): Int {
        return sanitize(diameterMm, depthMm, lidDiameterMm).kind
    }

    /**
     * 生成兜底台账：类别码、尺寸占位、说明一表打平。
     * 用途：自检与文档铺底时一次取全，顺序固定，重跑结果不漂移。
     */
    fun ledger(): List<LidCrackBlankModel> = allFallbacks().map { fallback ->
        fallback.copy(note = "${fallback.note}；${describe(fallback.kind)}")
    }

    /** 兜底类别总数，供上层定表宽与遍历上界。 */
    fun fallbackCount(): Int = FALLBACK_KIND_COUNT

    /** 六类说明文案按类别码顺序排成表，供文案清单一次取全。 */
    fun describeAll(): List<String> = FALLBACK_KINDS.map { describe(it) }

    /**
     * 取某类兜底的占位尺寸三元组（盒径，盒深，盖径）。
     * 用途：缺对象只需要尺寸占位的场景，避免直接碰工厂返回的整条模型。
     */
    fun defaultDimensions(kind: Int): Triple<Double, Double, Double> {
        val model = resolve(kind)
        return Triple(model.diameterMm, model.depthMm, model.lidDiameterMm)
    }

    /** 判断一条兜底对象是否落在六类兜底范围内，供入账前复核。 */
    fun matchesFallback(model: LidCrackBlankModel): Boolean = isFallback(model.kind)

    /** 三路尺寸字段名表，与模型字段顺序一致。 */
    fun dimensionLabels(): List<String> = DIMENSION_LABELS

    /** 哨兵对象：标记输入可走正常流程，供上游分支判断。 */
    fun cleanMarker(): LidCrackBlankModel = LidCrackBlankModel(
        kind = BLANK_CLEAN,
        diameterMm = 0.0,
        depthMm = 0.0,
        lidDiameterMm = 0.0,
        capacityMl = 0.0,
        rimWidthMm = 0.0,
        stamps = 0L,
        note = CLEAN_NOTE,
    )

    /** 兜底类别码表的只读拷贝，供遍历分派。 */
    fun fallbackKinds(): List<Int> = FALLBACK_KINDS

    /** 兜底派生量统一说明，供兜底卡片脚注直接取用。 */
    fun derivedNote(): String = FALLBACK_DERIVED_NOTE

    /** 兜底台账版本标记，随台账一起留档。 */
    fun ledgerVersion(): String = BLANK_LEDGER_VERSION

    /** 兜底分组标签，供台账归类取数。 */
    fun fallbackTag(): String = FALLBACK_TAG
}
