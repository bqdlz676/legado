package io.legado.app.core.host.saddlestep

/**
 * 脚力分阶宿主。
 * 职责：校验里程合法性，按五档边界落阶；不持久化、不读系统钟。
 * 非法里程返回带错误码的确定状态，band 置空但对象本身不为 null。
 */
class SaddlestepHost {

    /**
     * 落阶入口。
     * @param mileageKm 日行里程（公里）；nowMs 仅作追溯入参，包内不计时。
     * @return 确定的 StepState；非法情形不抛异常。
     */
    fun classify(mileageKm: Double, nowMs: Long): StepState {
        // 校验顺序有讲究：先判 NaN，再判无穷，最后判负值。
        // NaN 参与任何大小比较都为 false，若先判区间会漏过去；
        // 无穷大虽非负，但不可度量，必须在落阶前拦下。
        if (mileageKm.isNaN()) {
            return fail(StepCode.NAN_MILEAGE, "里程为 NaN，无法落阶")
        }
        if (mileageKm.isInfinite()) {
            return fail(StepCode.INFINITE_MILEAGE, "里程为无穷大，超出可度量范围")
        }
        if (mileageKm < 0.0) {
            return fail(StepCode.NEGATIVE_MILEAGE, "里程为负，不参与分阶")
        }

        // 零里程合法：原地休整也属缓行档，不应按非法剔除。
        val band = StepBand.values().firstOrNull { band ->
            mileageKm >= band.lowerKm && mileageKm < band.upperKm
        }
        // 理论上五档覆盖 [0, 无穷)，band 必命中；兜底再判一次防止枚举被改漏。
        if (band == null) {
            return fail(StepCode.INFINITE_MILEAGE, "未匹配到档位，边界表可能不全")
        }

        return StepState(
            band = band,
            mileageKm = mileageKm,
            lowerKm = band.lowerKm,
            upperKm = band.upperKm,
            code = StepCode.OK,
            message = "落入${band.label}档（nowMs=$nowMs）"
        )
    }

    /** 空状态：band 为空、里程归零，供复位与初值使用。 */
    fun emptyState(): StepState = StepState(
        band = null,
        mileageKm = 0.0,
        lowerKm = 0.0,
        upperKm = 0.0,
        code = StepCode.NEGATIVE_MILEAGE,
        message = "空状态，未提交里程"
    )

    /** 批量落阶：逐条独立判定，单条非法不影响其余条目。 */
    fun classifyAll(mileages: List<Double>, nowMs: Long): List<StepState> =
        mileages.map { classify(it, nowMs) }

    /**
     * 边界归属直查：供测试与上层核对某个里程值落在哪一档。
     * 与 classify 同口径，单独拆出便于只查归属不构造完整状态。
     */
    fun bandOf(mileageKm: Double): StepBand? =
        if (mileageKm.isNaN() || mileageKm.isInfinite() || mileageKm < 0.0) {
            null
        } else {
            StepBand.values().firstOrNull { band ->
                mileageKm >= band.lowerKm && mileageKm < band.upperKm
            }
        }

    /**
     * 档位随行建议：按档给出换马间隔、步速描述与提示。
     * 为什么建议放宿主而不是枚举：建议口径可能随路线调整，集中在宿主便于改版；
     * 枚举只保留边界事实，不掺策略文案。
     */
    fun adviceFor(state: StepState): StepAdvice? {
        val band = state.band ?: return null
        return when (band) {
            StepBand.HOBBLE -> StepAdvice(band, 20.0, "缓步", "代步即可，不必加急")
            StepBand.STEADY -> StepAdvice(band, 40.0, "常步", "按常规驿路节奏行进")
            StepBand.TROT -> StepAdvice(band, 70.0, "小跑", "途中注意补水与蹄息")
            StepBand.EXPRESS -> StepAdvice(band, 100.0, "疾驰", "按驿传节点换马接力")
            StepBand.FLY -> StepAdvice(band, 120.0, "飞跑", "连续接力，控速防脱力")
        }
    }

    /** 步速描述直查：与建议表同口径，供只需要文案的调用方使用。 */
    fun paceLabel(band: StepBand): String = adviceFor(
        StepState(band, band.lowerKm, band.lowerKm, band.upperKm, StepCode.OK, "")
    )?.paceLabel ?: band.label

    /** 上一档：缓行没有更低档，返回 null；飞递之上无上档。 */
    fun lowerBand(band: StepBand): StepBand? {
        val index = band.ordinal
        return if (index <= 0) null else StepBand.values()[index - 1]
    }

    /** 下一档：序数加一，越界返回 null。 */
    fun upperBand(band: StepBand): StepBand? {
        val index = band.ordinal
        val values = StepBand.values()
        return if (index >= values.size - 1) null else values[index + 1]
    }

    /** 是否压线：里程恰好等于四个边界之一。压线归属按下界归本档处理。 */
    fun isOnBoundary(mileageKm: Double): Boolean =
        !mileageKm.isNaN() && !mileageKm.isInfinite() &&
            StepTable.boundaryValues().any { boundary -> boundary == mileageKm }

    /** 档位区间描述：把上下界拼成可读区间，供列表与测试对照。 */
    fun describeBand(band: StepBand): String =
        if (band.upperKm.isInfinite()) {
            "${band.label} [${band.lowerKm}, 无限)"
        } else {
            "${band.label} [${band.lowerKm}, ${band.upperKm})"
        }

    /** 档位序数：缓行为零，逐级递增，便于排序与进度展示。 */
    fun orderIndex(band: StepBand): Int = band.ordinal

    /**
     * 档位中位里程：有限区间取上下界中点；飞递无上界，按下界加三十公里作预估参照。
     * 为什么用中点：排班预估需要一个代表值，中点对上下界偏差对称。
     */
    fun medianMileage(band: StepBand): Double =
        if (band.upperKm.isInfinite()) band.lowerKm + 30.0
        else (band.lowerKm + band.upperKm) / 2.0

    /** 两档快慢比较：序数大者更快，返回正数、负数或零，便于档位排序。 */
    fun compareBand(a: StepBand, b: StepBand): Int = when {
        a.ordinal > b.ordinal -> 1
        a.ordinal < b.ordinal -> -1
        else -> 0
    }

    /** 里程是否可参与分阶：非 NaN、非无穷、非负，与 classify 校验口径一致。 */
    fun acceptable(mileageKm: Double): Boolean =
        !mileageKm.isNaN() && !mileageKm.isInfinite() && mileageKm >= 0.0

    /** 档位画像：汇总中位里程、换马间隔与步速，供排班预估视图取用。 */
    fun profileFor(band: StepBand): StepProfile {
        val advice = adviceFor(
            StepState(band, band.lowerKm, band.lowerKm, band.upperKm, StepCode.OK, "")
        )
        return StepProfile(
            band = band,
            medianKm = medianMileage(band),
            relayEveryKm = advice?.relayEveryKm ?: 0.0,
            paceLabel = advice?.paceLabel ?: band.label
        )
    }

    /** 批量建议：对一批已落阶状态提取建议表，非法条目自动跳过。 */
    fun adviceAll(states: List<StepState>): List<StepAdvice> =
        states.mapNotNull { adviceFor(it) }

    /** 档位总数：供上层校验边界表是否仍是五档，枚举被改时这里同步暴露。 */
    fun bandCount(): Int = StepBand.values().size

    /** 边界表直述：把四个边界值拼成一行，供帮助文案与测试对照。 */
    fun boundaryText(): String =
        StepTable.boundaries.joinToString("，") { "${it.name} ${it.mileageKm}公里" }

    /** 某档建议换马间隔：无建议时返回零，不抛空指针。 */
    fun relayIntervalOf(band: StepBand): Double = adviceFor(
        StepState(band, band.lowerKm, band.lowerKm, band.upperKm, StepCode.OK, "")
    )?.relayEveryKm ?: 0.0

    /** 全部档位画像：供排班表一次展开五档参照，顺序与枚举序数一致。 */
    fun profileAll(): List<StepProfile> = StepBand.values().map { profileFor(it) }

    /** 压线条目计数：批量状态中恰好落在四个边界之一的条数，供边界归属复核。 */
    fun boundaryHits(states: List<StepState>): Int =
        states.count { it.band != null && isOnBoundary(it.mileageKm) }

    /** 是否最快档：序数等于枚举末位即飞递，供进度条顶档判断。 */
    fun isTopBand(band: StepBand): Boolean = band.ordinal == StepBand.values().size - 1

    /** 状态文案直述：成功落阶给档位区间，非法给错误说明，供列表展示。 */
    fun describeState(state: StepState): String =
        if (state.band != null) describeBand(state.band) else "不可分阶：${state.message}"

    /** 最慢档：缓行，供起步档与进度条起点判断。 */
    fun bottomBand(): StepBand = StepBand.HOBBLE

    /** 是否成功落阶：code 为 OK 且档位非空，供批量过滤直接调用。 */
    fun isClassified(state: StepState): Boolean =
        state.code == StepCode.OK && state.band != null

    /** 统一失败构造：band 置空，边界归零，错误码与文案随附。 */
    private fun fail(code: StepCode, message: String): StepState = StepState(
        band = null,
        mileageKm = 0.0,
        lowerKm = 0.0,
        upperKm = 0.0,
        code = code,
        message = message
    )
}
