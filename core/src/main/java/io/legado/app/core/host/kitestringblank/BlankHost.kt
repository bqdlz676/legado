package io.legado.app.core.host.kitestringblank

/**
 * 六种兜底执行层。
 *
 * 分流顺序刻意固定，前一道接住就不再往下判：
 * 空骨架 → 全 NaN → 零翼展 → 负迎风角 → 极巨 → 极微 → 正常。
 * 为什么按这个顺序：空骨架与 NaN 属于“参数不存在”，优先于数值越界；
 * 零翼展是数值为零，先于角度符号；尺度越界（巨/微）最后判，避免误吞角度问题。
 * 任何分支都返回确定对象，不外抛异常、不回 null。
 */
class BlankHost {

    /**
     * 按兜底链路评估一条入参。
     * 为什么六类分流收口在本方法：空骨架/NaN/零值/符号/尺度越界的先后顺序只随本入口固定，
     * 外部不就地改写兜底口径，保证同一入参重复评估类别与兜底值一致，每道分支都落成确定对象。
     */
    fun evaluate(params: BlankParams): BlankResult {
        if (!params.present) {
            return BlankResult.of(
                BlankKind.EMPTY_SKELETON,
                BLANK_CODE_EMPTY,
                "空骨架：无骨架构件，按零面积零提线兜底",
                0.0,
                0.0
            )
        }

        if (params.wingspanM.isNaN() || params.angleDeg.isNaN()) {
            return BlankResult.of(
                BlankKind.ALL_NAN,
                BLANK_CODE_ALL_NAN,
                "参数全 NaN：数值不可比较，按零面积零提线兜底",
                0.0,
                0.0
            )
        }

        if (params.wingspanM == 0.0) {
            return BlankResult.of(
                BlankKind.ZERO_WINGSPAN,
                BLANK_CODE_ZERO_WING,
                "零翼展：构不成翼面，按零面积兜底",
                0.0,
                0.0
            )
        }

        if (params.angleDeg < 0.0) {
            return BlankResult.of(
                BlankKind.NEG_ANGLE,
                BLANK_CODE_NEG_ANGLE,
                "负迎风角：风向分量无物理意义，面积按零，提线取翼展基准长度",
                0.0,
                safeLine(params.wingspanM)
            )
        }

        if (params.wingspanM > BLANK_WINGSPAN_MAX) {
            return BlankResult.of(
                BlankKind.OVERSIZE,
                BLANK_CODE_OVERSIZE,
                "极巨：翼展超上限，按上限尺度给保守兜底面积与提线",
                clampArea(BLANK_WINGSPAN_MAX),
                safeLine(BLANK_WINGSPAN_MAX)
            )
        }

        if (params.wingspanM < BLANK_WINGSPAN_MIN) {
            return BlankResult.of(
                BlankKind.UNDERSIZE,
                BLANK_CODE_UNDERSIZE,
                "极微：翼展低于下限，按下限尺度给保守兜底面积与提线",
                clampArea(BLANK_WINGSPAN_MIN),
                safeLine(BLANK_WINGSPAN_MIN)
            )
        }

        return BlankResult.normal(nominalArea(params.wingspanM, params.ribCount), safeLine(params.wingspanM))
    }

    /**
     * 一次性给出六种兜底类别的标准样例结果。
     * 为什么封这个方法：验收与注记需要对照六种兜底各自的确定输出，
     * 固定样例入参可以让重复调用结果一致，也便于幂等检查。
     */
    fun evaluateSix(): Map<BlankKind, BlankResult> {
        val fixtures = listOf(
            BlankParams(0.0, 0, 0.0, present = false),
            BlankParams(0.0, 3, 45.0, present = true),
            BlankParams(2.0, 3, -6.0, present = true),
            BlankParams(Double.NaN, 3, Double.NaN, present = true),
            BlankParams(60.0, 6, 45.0, present = true),
            BlankParams(0.01, 3, 30.0, present = true)
        )
        val out = LinkedHashMap<BlankKind, BlankResult>()
        for (p in fixtures) {
            val r = evaluate(p)
            out[r.kind] = r
        }
        return out
    }

    /** 仅判类别，不带兜底数值；供路由层做快速分流。 */
    fun classifyKind(params: BlankParams): BlankKind {
        return evaluate(params).kind
    }

    /**
     * 兜底面积：尺度 × 弦长系数 0.55。
     * 与形制包的弦长口径一致，但这里只做保守估算，不参与受风角折算。
     */
    private fun clampArea(wingspanM: Double): Double {
        if (wingspanM <= 0.0) return 0.0
        return wingspanM * 0.55
    }

    /** 兜底提线：翼展 × 1.35 基准倍数；非正翼展回 0。 */
    private fun safeLine(wingspanM: Double): Double {
        if (wingspanM <= 0.0 || wingspanM.isNaN()) return 0.0
        return wingspanM * 1.35
    }

    /** 正常路径的名义面积估算；骨数非正时回 0，杜绝除零。 */
    private fun nominalArea(wingspanM: Double, ribCount: Int): Double {
        if (ribCount <= 0) return 0.0
        return wingspanM * 0.55 / ribCount
    }

    /** 判断是否命中六种兜底之一；正常路径回 false。 */
    fun isFallback(result: BlankResult): Boolean {
        return result.kind != BlankKind.NONE
    }

    /** 兜底类别是否都有确定数值：面积与提线均非 NaN。 */
    fun hasDeterminedValues(result: BlankResult): Boolean {
        return !result.fallbackArea.isNaN() && !result.fallbackLineM.isNaN()
    }

    /** 对外暴露的安全面积估算：非正或 NaN 回 0，供兜底卡片直接取数。 */
    fun safeAreaOf(wingspanM: Double): Double = clampArea(wingspanM)

    /** 对外暴露的安全提线长度；非正或 NaN 回 0。 */
    fun safeLineOf(wingspanM: Double): Double = safeLine(wingspanM)

    /** 兜底一句话注记：类别加数值，不改判定口径。 */
    fun describe(params: BlankParams): String {
        val r = evaluate(params)
        return "${r.kind.label}：${r.message}"
    }

    /** 六类兜底的标准入参清单，顺序固定，供批量验收逐个对照。 */
    fun fixtureParams(): List<BlankParams> = listOf(
        BlankParams(0.0, 0, 0.0, present = false),
        BlankParams(0.0, 3, 45.0, present = true),
        BlankParams(2.0, 3, -6.0, present = true),
        BlankParams(Double.NaN, 3, Double.NaN, present = true),
        BlankParams(60.0, 6, 45.0, present = true),
        BlankParams(0.01, 3, 30.0, present = true)
    )

    /** 是否有构件：空骨架判定的第一道闸门。 */
    fun hasSkeleton(params: BlankParams): Boolean = params.present
}
