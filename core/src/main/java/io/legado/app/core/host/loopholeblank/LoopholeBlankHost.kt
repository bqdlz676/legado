package io.legado.app.core.host.loopholeblank

import kotlin.math.abs

/**
 * 六种兜底 Host。
 * 设计原则：纯函数、无平台依赖；任何异常输入都返回确定对象，不抛异常、不出 null。
 * 适用条件：三径单位毫米；夹回区间与形制包一致，NaN 先走默认值再参与夹回。
 */
object LoopholeBlankHost {

    /**
     * 单径夹回：NaN 取默认值；低于下限取下限；高于上限取上限；合法原值保留。
     * 理由：兜底不是销毁数据，能救回的合法值原样保留，只把越界部分拉回区间。
     */
    private fun clamp(value: Double, min: Double, max: Double, default: Double): Double {
        if (value.isNaN()) {
            return default
        }
        if (value < min) {
            return min
        }
        if (value > max) {
            return max
        }
        return value
    }

    /** 三径统一夹回：分别按各自区间与默认值处理，返回确定三元组。 */
    private fun sanitize(face: Double, ring: Double, bar: Double): Triple<Double, Double, Double> {
        return Triple(
            clamp(face, BLANK_FACE_MIN, BLANK_FACE_MAX, FACE_DEFAULT),
            clamp(ring, BLANK_RING_MIN, BLANK_RING_MAX, RING_DEFAULT),
            clamp(bar, BLANK_BAR_MIN, BLANK_BAR_MAX, BAR_DEFAULT)
        )
    }

    /** 主入口：按类别码分派处置；未登记类别也回默认样件，但 recovered 记 false 留痕。 */
    fun handle(request: LoopholeBlankRequest): LoopholeBlankOutcome {
        return when (request.caseCode) {
            CASE_EMPTY -> LoopholeBlankOutcome(
                caseCode = CASE_EMPTY,
                recovered = true,
                fallback = Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT),
                reason = "空铺首无任何尺寸依据，按标准中小号样件兜底",
                note = "待补录实测尺寸后替换样件值"
            )
            CASE_ZERO_RING -> {
                // 环径为零视同缺料：环夹回最小环径；兽面与截面径各自夹回，不连带清零。
                val face = clamp(request.faceDia, BLANK_FACE_MIN, BLANK_FACE_MAX, FACE_DEFAULT)
                val bar = clamp(request.barDia, BLANK_BAR_MIN, BLANK_BAR_MAX, BAR_DEFAULT)
                LoopholeBlankOutcome(
                    caseCode = CASE_ZERO_RING,
                    recovered = true,
                    fallback = Triple(face, BLANK_RING_MIN, bar),
                    reason = "零环径无圈可铸，夹回最小环径 $BLANK_RING_MIN 毫米",
                    note = "需复核环圈是否漏录尺寸"
                )
            }
            CASE_NEG_FACE -> {
                // 负兽面径判为方向录反：不沿用绝对值，直接夹回最小兽面径，避免负值进渲染。
                val ring = clamp(request.ringDia, BLANK_RING_MIN, BLANK_RING_MAX, RING_DEFAULT)
                val bar = clamp(request.barDia, BLANK_BAR_MIN, BLANK_BAR_MAX, BAR_DEFAULT)
                LoopholeBlankOutcome(
                    caseCode = CASE_NEG_FACE,
                    recovered = true,
                    fallback = Triple(BLANK_FACE_MIN, ring, bar),
                    reason = "负兽面径属录入方向错误，夹回最小兽面径 $BLANK_FACE_MIN 毫米",
                    note = "需回台账核对原记录正负号"
                )
            }
            CASE_ALL_NAN -> LoopholeBlankOutcome(
                caseCode = CASE_ALL_NAN,
                recovered = true,
                fallback = Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT),
                reason = "三径全为 NaN，解析或仪表读数缺失，按标准样件兜底",
                note = "读数恢复后需重新落形制计算"
            )
            CASE_HUGE -> {
                val fallback = sanitize(request.faceDia, request.ringDia, request.barDia)
                LoopholeBlankOutcome(
                    caseCode = CASE_HUGE,
                    recovered = true,
                    fallback = fallback,
                    reason = "极巨尺寸超上限，逐径夹回各区间上限",
                    note = "超上限多为单位错录（寸/毫米混淆），需复核来源"
                )
            }
            CASE_TINY -> {
                val fallback = sanitize(request.faceDia, request.ringDia, request.barDia)
                LoopholeBlankOutcome(
                    caseCode = CASE_TINY,
                    recovered = true,
                    fallback = fallback,
                    reason = "极微尺寸低于下限，逐径夹回各区间下限",
                    note = "低于下限多为漏录或小数点错位，需复核来源"
                )
            }
            else -> LoopholeBlankOutcome(
                caseCode = request.caseCode,
                recovered = false,
                fallback = Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT),
                reason = "未登记兜底类别码，仅按标准样件暂存，不计入已恢复",
                note = "需在类别表补登后重新分派"
            )
        }
    }

    /**
     * 便捷重载：直接传类别码与三径。
     * 为什么留重载：多数调用方手上就是裸三径，少拼一层 request 对象；口径与主入口完全一致。
     */
    fun handle(caseCode: String, face: Double, ring: Double, bar: Double): LoopholeBlankOutcome {
        return handle(LoopholeBlankRequest(caseCode, face, ring, bar))
    }

    /** 兜底三元组是否全部落在合法区间内：供验收层快速把关。 */
    fun isWithinBounds(outcome: LoopholeBlankOutcome): Boolean {
        val (face, ring, bar) = outcome.fallback
        return face >= BLANK_FACE_MIN && face <= BLANK_FACE_MAX &&
            ring >= BLANK_RING_MIN && ring <= BLANK_RING_MAX &&
            bar >= BLANK_BAR_MIN && bar <= BLANK_BAR_MAX
    }

    /** 标准样件判定：兜底值与默认样件完全一致，供空态与全 NaN 场景核对。 */
    fun isNominal(outcome: LoopholeBlankOutcome): Boolean {
        return outcome.fallback == Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT)
    }

    /** 兽面径夹回公开入口：供调用侧单独救回一径，区间与主入口一致。 */
    fun clampFace(face: Double): Double {
        return clamp(face, BLANK_FACE_MIN, BLANK_FACE_MAX, FACE_DEFAULT)
    }

    /** 环径夹回公开入口：零环径与极巨环径共用同一夹回口径。 */
    fun clampRing(ring: Double): Double {
        return clamp(ring, BLANK_RING_MIN, BLANK_RING_MAX, RING_DEFAULT)
    }

    /** 截面径夹回公开入口：极细与极粗环身共用同一夹回口径。 */
    fun clampBar(bar: Double): Double {
        return clamp(bar, BLANK_BAR_MIN, BLANK_BAR_MAX, BAR_DEFAULT)
    }

    /** 标准样件三元组：空态与全 NaN 共用，避免各处字面量漂移造成口径不一。 */
    fun nominalTriple(): Triple<Double, Double, Double> {
        return Triple(FACE_DEFAULT, RING_DEFAULT, BAR_DEFAULT)
    }

    /** 兜底值与样件值的总偏离（毫米）：三径绝对差之和，供复核优先级排序。 */
    fun deviationFromNominal(outcome: LoopholeBlankOutcome): Double {
        val (face, ring, bar) = outcome.fallback
        return abs(face - FACE_DEFAULT) + abs(ring - RING_DEFAULT) + abs(bar - BAR_DEFAULT)
    }

    /** 三径是否全部为 NaN：全 NaN 类别的判定前置，避免逐处重复 isNaN。 */
    fun allNaN(face: Double, ring: Double, bar: Double): Boolean {
        return face.isNaN() && ring.isNaN() && bar.isNaN()
    }

    /** 是否存在超上限径：极巨类别的前置识别，NaN 不参与大小比较。 */
    fun anyHuge(face: Double, ring: Double, bar: Double): Boolean {
        if (face.isNaN() || ring.isNaN() || bar.isNaN()) {
            return false
        }
        return face > BLANK_FACE_MAX || ring > BLANK_RING_MAX || bar > BLANK_BAR_MAX
    }

    /** 是否存在低于下限径：极微类别的前置识别，零值与负值均判为极微。 */
    fun anyTiny(face: Double, ring: Double, bar: Double): Boolean {
        if (face.isNaN() || ring.isNaN() || bar.isNaN()) {
            return false
        }
        return face < BLANK_FACE_MIN || ring < BLANK_RING_MIN || bar < BLANK_BAR_MIN
    }

    /**
     * 异常类别启发式识别：按三径现状推断最贴近的登记类别。
     * 判定顺序：全 NaN → 零环 → 负兽面 → 超上限 → 低于下限 → 正常；
     * 顺序不可颠倒，否则零环会被极微先截走，负兽面会被极微先截走。
     */
    fun detectCase(face: Double, ring: Double, bar: Double): String {
        if (allNaN(face, ring, bar)) {
            return CASE_ALL_NAN
        }
        if (ring == 0.0) {
            return CASE_ZERO_RING
        }
        if (face < 0.0) {
            return CASE_NEG_FACE
        }
        if (anyHuge(face, ring, bar)) {
            return CASE_HUGE
        }
        if (anyTiny(face, ring, bar)) {
            return CASE_TINY
        }
        return CASE_EMPTY
    }
}
