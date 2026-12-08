package io.legado.app.core.host.lipchipblank

import kotlin.math.isFinite

/**
 * 六种兜底宿主。
 * 统一约定：兜底对象派生量（容水量 / 坡度 / 笔数）全部回退零值，
 * 原始异常尺寸留痕；NaN 入参先清洗为 0.0 再落字段，保证对象字段类型干净。
 * 所有方法不抛异常、不返回 null；调用方可直接拿对象做批次留痕。
 */
object LipChipBlankHost {

    /** 公共构造：派生量固定零值，错误码与判语由各场景填入。 */
    private fun build(
        case: BlankCase,
        mouth: Double,
        depth: Double,
        belly: Double,
        code: BlankErrorCode,
        note: String
    ): LipChipBlank = LipChipBlank(
        caseCode = case,
        mouth = mouth,
        depth = depth,
        belly = belly,
        capacityMl = 0.0,
        rimSlope = 0.0,
        brushCount = 0,
        errorCode = code,
        note = note
    )

    /** 浮点清洗：NaN / 无穷一律回 0.0，避免脏值透传到统计字段。 */
    private fun sanitize(value: Double): Double = if (value.isFinite()) value else 0.0

    /** 场景一：空洗身，未录入任何形制参数。 */
    fun emptyBody(): LipChipBlank = build(
        BlankCase.EMPTY_BODY, 0.0, 0.0, 0.0,
        BlankErrorCode.EMPTY_BODY,
        "空洗身：形制参数整组缺失，回退零值注记；补录口径、洗深、腹径后重算容水量与笔数"
    )

    /** 场景二：零口径，洗口没有可测量开口。 */
    fun zeroMouth(): LipChipBlank = build(
        BlankCase.ZERO_MOUTH, 0.0, 8.0, 10.0,
        BlankErrorCode.ZERO_MOUTH,
        "零口径：洗口直径为零，体积积分失去上口边界；补录正口径后再判形制"
    )

    /** 场景三：负洗深，深度方向无几何意义。 */
    fun negativeDepth(): LipChipBlank = build(
        BlankCase.NEGATIVE_DEPTH, 12.0, -6.0, 14.0,
        BlankErrorCode.NEGATIVE_DEPTH,
        "负洗深：深度为负不能蓄水，坡度与容量公式均不可用；补录正深度后重算"
    )

    /** 场景四：三径全 NaN，浮点不可信。 */
    fun allNaN(): LipChipBlank = build(
        BlankCase.ALL_NAN,
        sanitize(Double.NaN),
        sanitize(Double.NaN),
        sanitize(Double.NaN),
        BlankErrorCode.ALL_NAN,
        "参数全 NaN：三径均非有限值，已清洗为零值；待录入可信尺寸后再入形制流程"
    )

    /** 场景五：极巨，任一尺寸超工艺上限。 */
    fun oversize(): LipChipBlank = build(
        BlankCase.OVERSIZE, 42.0, 25.0, 55.0,
        BlankErrorCode.OVERSIZE,
        "极巨：尺寸超出笔洗工艺上限，已不属于常规洗形；按大件陶器另行注记"
    )

    /** 场景六：极微，任一尺寸低于工艺下限。 */
    fun undersize(): LipChipBlank = build(
        BlankCase.UNDERSIZE, 0.2, 0.1, 0.3,
        BlankErrorCode.UNDERSIZE,
        "极微：尺寸低于可成型下限，蓄水与置笔空间均不足；按微型摆件另行注记"
    )

    /** 按场景枚举统一分发；新增场景只扩枚举与本处分支。 */
    fun resolve(case: BlankCase): LipChipBlank = when (case) {
        BlankCase.EMPTY_BODY -> emptyBody()
        BlankCase.ZERO_MOUTH -> zeroMouth()
        BlankCase.NEGATIVE_DEPTH -> negativeDepth()
        BlankCase.ALL_NAN -> allNaN()
        BlankCase.OVERSIZE -> oversize()
        BlankCase.UNDERSIZE -> undersize()
    }

    /** 兜底对象是否已安全回收：六类兜底都算回收成功，供批次统计标记。 */
    fun isRecovered(blank: LipChipBlank): Boolean = blank.errorCode != BlankErrorCode.OK

    /** 兜底对象派生量是否全部回退零值；自检用，防止兜底路径误算体积。 */
    fun hasZeroDerived(blank: LipChipBlank): Boolean =
        blank.capacityMl == 0.0 && blank.rimSlope == 0.0 && blank.brushCount == 0

    /** 通用兜底构造：按场景入参，原始三径先清洗为有限值再落字段。 */
    fun fromRaw(case: BlankCase, mouth: Double, depth: Double, belly: Double): LipChipBlank =
        build(
            case = case,
            mouth = sanitize(mouth),
            depth = sanitize(depth),
            belly = sanitize(belly),
            code = errorCodeOf(case),
            note = BlankDescriptions.of(case)
        )

    /** 场景对应错误码回查；新增场景时与枚举保持一一对应。 */
    fun errorCodeOf(case: BlankCase): BlankErrorCode = when (case) {
        BlankCase.EMPTY_BODY -> BlankErrorCode.EMPTY_BODY
        BlankCase.ZERO_MOUTH -> BlankErrorCode.ZERO_MOUTH
        BlankCase.NEGATIVE_DEPTH -> BlankErrorCode.NEGATIVE_DEPTH
        BlankCase.ALL_NAN -> BlankErrorCode.ALL_NAN
        BlankCase.OVERSIZE -> BlankErrorCode.OVERSIZE
        BlankCase.UNDERSIZE -> BlankErrorCode.UNDERSIZE
    }

    /**
     * 原始三径检测：按“全 NaN → 零口径 → 负洗深 → 极巨 → 极微”的顺序短路判定。
     * 顺序有意义：NaN 最先清洗，避免脏值参与量程比较；其余命中即返回对应场景。
     * 全部通过则返回 null，表示不在六类兜底之列，交由形制宿主继续判定。
     */
    fun detect(mouth: Double, depth: Double, belly: Double): BlankCase? {
        if (!mouth.isFinite() || !depth.isFinite() || !belly.isFinite()) return BlankCase.ALL_NAN
        if (mouth == 0.0) return BlankCase.ZERO_MOUTH
        if (depth < 0.0) return BlankCase.NEGATIVE_DEPTH
        if (mouth > BlankSpec.MOUTH_MAX || depth > BlankSpec.DEPTH_MAX || belly > BlankSpec.BELLY_MAX) {
            return BlankCase.OVERSIZE
        }
        if (mouth < BlankSpec.MOUTH_MIN || depth < BlankSpec.DEPTH_MIN || belly < BlankSpec.BELLY_MIN) {
            return BlankCase.UNDERSIZE
        }
        return null
    }

    /** 检测后直接出兜底对象；detect 未命中时回退空洗身占位，保证调用方始终拿到对象。 */
    fun resolveRaw(mouth: Double, depth: Double, belly: Double): LipChipBlank {
        val case = detect(mouth, depth, belly) ?: return emptyBody()
        return fromRaw(case, mouth, depth, belly)
    }

    /** 场景默认留痕尺寸三元组；报告与自测对照默认值时统一从这里取。 */
    fun defaultRecorded(case: BlankCase): Triple<Double, Double, Double> = Triple(
        BlankDefaults.mouthOf(case),
        BlankDefaults.depthOf(case),
        BlankDefaults.bellyOf(case)
    )
}
