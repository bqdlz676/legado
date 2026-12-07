package io.legado.app.core.host.rovingblank

import kotlin.math.isFinite

/**
 * 六种兜底判定入口（Host 层）。
 *
 * 判定优先级写死：空值 → 全 NaN → 零锭径 → 负转速 → 极巨 → 极微 → 正常。
 * 为什么这样排：空值与非数值最上游，先挡住避免后续比较失真；零径与负转速
 * 是明确非法量，先于量级判定；量级问题再分超限与不足。同一条记录命中多类时，
 * 只报优先级最高的那一类，保证归类唯一、统计不重复计数。
 */
class RovingBlankHost {

    /**
     * 解析单条输入并返回兜底对象。
     *
     * @param lengthM 锭长（米），可为 null
     * @param diameterMm 锭径（毫米），可为 null
     * @param rpm 转速（转/分），可为 null
     * @return 确定兜底对象，字段全部有值，绝不返回 null
     */
    fun resolve(lengthM: Double?, diameterMm: Double?, rpm: Double?): BlankFallback {
        // 第一类：任一原始量为 null，视为空锭杆。
        // 空值在比较与归一化之前就必须兜住，否则下游会触发空指针。
        if (lengthM == null || diameterMm == null || rpm == null) {
            return fallback(BlankCategory.EMPTY_SPINDLE, "B_EMPTY",
                "锭杆信息缺失，先取中段安全参数稳住流程，原始记录需回查补录。")
        }

        // 第四类：三个数值全部非有限（NaN 或无穷），单独成类。
        // 只在非空之后判定，避免把空值误报成 NaN。
        if (!lengthM.isFinite() && !diameterMm.isFinite() && !rpm.isFinite()) {
            return fallback(BlankCategory.ALL_NAN, "B_NAN",
                "三项参数均为非数值，无法折算，安全值仅作占位，不得参与产量排序。")
        }

        // 第二类：锭径为 0。零径会让周长与捻度除法除零，必须在量级判定前拦截。
        if (diameterMm == 0.0) {
            return fallback(BlankCategory.ZERO_DIAMETER, "B_ZERO_DIAM",
                "锭径为零无法绕纱，改用中段锭径占位，待核实锭杆实物尺寸。")
        }

        // 第三类：转速为负。负转速在纺纱口径下无方向意义，单独归为负转速。
        if (rpm < 0.0) {
            return fallback(BlankCategory.NEG_SPEED, "B_NEG_SPEED",
                "转速为负属于录入方向错误，改用中段转速占位，需核对原始机台记录。")
        }

        // 第五类：任一参数超过上限，归极巨。极巨值会撑爆估算量纲，先按超限兜底。
        if (lengthM > BlankConst.LENGTH_MAX_M ||
            diameterMm > BlankConst.DIAMETER_MAX_MM ||
            rpm > BlankConst.SPEED_MAX_RPM
        ) {
            return fallback(BlankCategory.OVERSIZE, "B_OVERSIZE",
                "参数超出工艺上限，按极巨输入兜底，安全值待复测后再标定。")
        }

        // 第六类：任一参数低于下限，归极微。极微值同样达不到有效工艺状态。
        if (lengthM < BlankConst.LENGTH_MIN_M ||
            diameterMm < BlankConst.DIAMETER_MIN_MM ||
            rpm < BlankConst.SPEED_MIN_RPM
        ) {
            return fallback(BlankCategory.UNDERSIZE, "B_UNDERSIZE",
                "参数低于工艺下限，按极微输入兜底，安全值仅防止流程中断。")
        }

        // 对照态：三项均在边界内，原样回传并记正常。
        return BlankFallback(
            category = BlankCategory.NORMAL,
            code = "OK",
            safeLengthM = lengthM,
            safeDiameterMm = diameterMm,
            safeRpm = rpm,
            note = "参数落在工艺区间内，无需兜底。"
        )
    }

    /**
     * 批量解析：逐条独立兜底，返回顺序与入参一致。
     * 单条异常不影响其余条目，批量入口同样不抛异常。
     */
    fun resolveAll(
        lengths: List<Double?>,
        diameters: List<Double?>,
        rpms: List<Double?>
    ): List<BlankFallback> {
        // 三列按最短列对齐：缺列不补空值，避免把列错位当成空锭杆。
        val rowCount = minOf(lengths.size, diameters.size, rpms.size)
        val result = ArrayList<BlankFallback>(rowCount)
        for (i in 0 until rowCount) {
            result.add(resolve(lengths[i], diameters[i], rpms[i]))
        }
        return result
    }

    /** 统一拼装兜底对象：安全值固定取中段，注释随成因传入。 */
    private fun fallback(category: BlankCategory, code: String, note: String): BlankFallback =
        BlankFallback(
            category = category,
            code = code,
            safeLengthM = BlankConst.SAFE_LENGTH_M,
            safeDiameterMm = BlankConst.SAFE_DIAMETER_MM,
            safeRpm = BlankConst.SAFE_RPM,
            note = note
        )

    /** 是否任一原始量为空：空值是最上游异常，先于数值比较判定。 */
    fun hasNull(lengthM: Double?, diameterMm: Double?, rpm: Double?): Boolean =
        lengthM == null || diameterMm == null || rpm == null

    /** 是否三项全部非有限：NaN 与无穷统一归为全 NaN 类。 */
    fun allNonFinite(lengthM: Double, diameterMm: Double, rpm: Double): Boolean =
        !lengthM.isFinite() && !diameterMm.isFinite() && !rpm.isFinite()

    /** 是否零锭径：零径会让周长与捻度除法除零，优先级高于量级判定。 */
    fun zeroDiameter(diameterMm: Double): Boolean = diameterMm == 0.0

    /** 是否负转速：负转速无方向意义，单独成类。 */
    fun negativeSpeed(rpm: Double): Boolean = rpm < 0.0

    /** 是否任一参数超过上限：极巨值撑爆估算量纲，先按超限兜底。 */
    fun oversize(lengthM: Double, diameterMm: Double, rpm: Double): Boolean =
        lengthM > BlankConst.LENGTH_MAX_M ||
            diameterMm > BlankConst.DIAMETER_MAX_MM ||
            rpm > BlankConst.SPEED_MAX_RPM

    /** 是否任一参数低于下限：极微值达不到有效工艺状态。 */
    fun undersize(lengthM: Double, diameterMm: Double, rpm: Double): Boolean =
        lengthM < BlankConst.LENGTH_MIN_M ||
            diameterMm < BlankConst.DIAMETER_MIN_MM ||
            rpm < BlankConst.SPEED_MIN_RPM

    /**
     * 输出中段安全默认值。
     * 供上游在不经过完整解析的场景下取占位值；默认值与各成因兜底值一致。
     */
    fun safeDefaults(): BlankFallback = fallback(
        BlankCategory.NORMAL,
        "OK",
        "中段安全参数，可作为缺参占位。"
    )

    /**
     * 把有效参数原样回传为正常态对象。
     * 与 resolve 的正常分支共用同一出口，避免两处字段组装漂移。
     */
    fun echoValid(lengthM: Double, diameterMm: Double, rpm: Double): BlankFallback =
        BlankFallback(
            category = BlankCategory.NORMAL,
            code = "OK",
            safeLengthM = lengthM,
            safeDiameterMm = diameterMm,
            safeRpm = rpm,
            note = "参数落在工艺区间内，无需兜底。"
        )

    /**
     * 三项是否同处工艺区间内。
     * 纯布尔判断，供上游在回传前先自检，不拼装对象。
     */
    fun inNormalRange(lengthM: Double, diameterMm: Double, rpm: Double): Boolean =
        !oversize(lengthM, diameterMm, rpm) && !undersize(lengthM, diameterMm, rpm) &&
            !zeroDiameter(diameterMm) && !negativeSpeed(rpm)

    /**
     * 统计非空数值个数：null 记 0，有限值记 1。
     * 用于诊断一批录入里缺参的严重程度，不替代逐项兜底。
     */
    fun finiteCount(lengthM: Double?, diameterMm: Double?, rpm: Double?): Int {
        var count = 0
        if (lengthM != null && lengthM.isFinite()) count += 1
        if (diameterMm != null && diameterMm.isFinite()) count += 1
        if (rpm != null && rpm.isFinite()) count += 1
        return count
    }
}
