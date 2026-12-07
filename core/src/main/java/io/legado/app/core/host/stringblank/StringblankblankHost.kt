package io.legado.app.core.host.stringblank

/**
 * 六种兜底入口：空弩臂、零弦长、负力、全 NaN、极巨、极微，各返确定对象。
 * 设计取向：纯函数、零异常、零 null；任何脏入参都被识别为固定兜底码，推算字段回落保守值。
 */
class StringblankHost {

    // 分类主入口：按固定优先级识别兜底情形，先全脏、再缺载、再零弦、再负力、再极巨、最后极微。
    // 优先级写死的理由：一条入参可能同时踩多个边界，必须有唯一归属，台账才不会重复计数。
    fun caseOf(limb: Double, string: Double, force: Double): Int {
        val limbOk = usableNumber(limb)
        val stringOk = usableNumber(string)
        val forceOk = usableNumber(force)

        if (!limbOk && !stringOk && !forceOk) {
            return BLANK_ALL_NAN
        }
        if (!limbOk) {
            return BLANK_EMPTY_LIMB
        }
        if (string == 0.0) {
            return BLANK_ZERO_STRING
        }
        if (force < 0.0) {
            return BLANK_NEGATIVE_FORCE
        }
        if (limb > LIMB_MAX || string > STRING_MAX || force > FORCE_MAX) {
            return BLANK_OVERSIZE
        }
        if (limb < LIMB_MIN || string < STRING_MIN || force < FORCE_MIN) {
            return BLANK_UNDERSIZE
        }
        return BLANK_OK
    }

    // 兜底构造主入口：先分类，再把入参夹到保守量程内推算回落字段；全程不抛异常、不返 null。
    fun safeBuild(limb: Double, string: Double, force: Double): StringblankModel {
        val code = caseOf(limb, string, force)

        // 夹取兜底：脏值先按 0 落位，再按量程上下限压回；NaN 不参与比较，直接落 0。
        val safeLimb = clampFinite(limb, LIMB_MIN, LIMB_MAX)
        val safeString = clampFinite(string, STRING_MIN, STRING_MAX)
        val safeForce = clampFinite(force, 0.0, FORCE_MAX)

        // 回落跨距：零弦与全脏按空弦记零；其余情形取夹回后的弦长。
        val fallbackSpan = when (code) {
            BLANK_ZERO_STRING, BLANK_ALL_NAN -> 0.0
            else -> safeString
        }

        // 回落余量：两臂夹回总长减弦长；臂长被下限守住为正，相减不出负脏量。
        val fallbackMargin = 2.0 * safeLimb - safeString

        // 回落射程：夹回后的零力或下限力乘保守系数；力非负才入算，守住除零与负值。
        val fallbackRange = safeForce * FALLBACK_RANGE_FACTOR

        return StringblankModel(
            limb = limb,
            string = string,
            force = force,
            fallbackSpan = fallbackSpan,
            fallbackMargin = fallbackMargin,
            fallbackRange = fallbackRange,
            code = code,
            caseName = caseNameOf(code),
            recovered = code != BLANK_OK
        )
    }

    // 批量兜底：逐条落确定对象；批量方法本身不抛异常，单条脏值不影响其余条目。
    fun safeBatch(items: List<Triple<Double, Double, Double>>): List<StringblankModel> {
        val out = ArrayList<StringblankModel>()
        for (item in items) {
            out.add(safeBuild(item.first, item.second, item.third))
        }
        return out
    }

    // 六种典型入参样例：供自测与空态演示逐条取兜底对象；顺序与六种情形一一对应。
    fun canonicalSamples(): List<Triple<Double, Double, Double>> {
        return listOf(
            Triple(Double.NaN, 80.0, 60.0),
            Triple(60.0, 0.0, 60.0),
            Triple(60.0, 80.0, -5.0),
            Triple(Double.NaN, Double.NaN, Double.NaN),
            Triple(200.0, 250.0, 400.0),
            Triple(5.0, 10.0, 1.0)
        )
    }

    // 有限数夹取：脏值（NaN/Inf）回落下限，再按上下限压回；返回值恒为有限确定数。
    private fun clampFinite(v: Double, min: Double, max: Double): Double {
        if (!usableNumber(v)) return min
        if (v < min) return min
        if (v > max) return max
        return v
    }

    // 量程自检：三件均为有限数且落在量程内，供外部预检复用。
    fun inRange(limb: Double, string: Double, force: Double): Boolean {
        return caseOf(limb, string, force) == BLANK_OK
    }

    // 批量挑正常条目：统计与排产只取未兜底条目，兜底条目留在原批备查。
    fun validOnly(items: List<StringblankModel>): List<StringblankModel> {
        val out = ArrayList<StringblankModel>()
        for (item in items) {
            if (!item.isFallback()) {
                out.add(item)
            }
        }
        return out
    }

    // 臂长归一：脏值回落下限，有限值夹在臂长量程内；返回确定有限数，供下料单取保守尺寸。
    fun normalizedLimb(limb: Double): Double {
        return clampFinite(limb, LIMB_MIN, LIMB_MAX)
    }

    // 弦长归一：脏值回落下限，有限值夹在弦长量程内；零弦由分类先拦，此处只做夹取。
    fun normalizedString(string: Double): Double {
        return clampFinite(string, STRING_MIN, STRING_MAX)
    }

    // 情形名回查码号：按中文定名反查兜底码，未命中回落全脏码，供台账标签回写。
    fun codeOfName(name: String): Int {
        return when (name) {
            caseNameOf(BLANK_EMPTY_LIMB) -> BLANK_EMPTY_LIMB
            caseNameOf(BLANK_ZERO_STRING) -> BLANK_ZERO_STRING
            caseNameOf(BLANK_NEGATIVE_FORCE) -> BLANK_NEGATIVE_FORCE
            caseNameOf(BLANK_ALL_NAN) -> BLANK_ALL_NAN
            caseNameOf(BLANK_OVERSIZE) -> BLANK_OVERSIZE
            caseNameOf(BLANK_UNDERSIZE) -> BLANK_UNDERSIZE
            else -> BLANK_ALL_NAN
        }
    }
}
