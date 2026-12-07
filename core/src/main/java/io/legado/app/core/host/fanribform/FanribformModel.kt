package io.legado.app.core.host.fanribform

// 扇骨形制注记：把一把折扇的几何参数（骨数、骨长、开度角）折算成
// 扇面弧长、糊面用纸面积、收合厚度三件可下料的数值。
// 适用条件：只做工坊内的工艺估算，不替代实样测绘；长度单位毫米，角度单位度。

/** 骨数合法下限：折扇至少两股才能定铰成扇，低于两股无法开合。 */
const val FANRIB_MIN_BONES = 2

/** 骨数合法上限：骨过密则穿面与排钉都困难，64 股已是重型聚骨扇量级。 */
const val FANRIB_MAX_BONES = 64

/** 骨长合法下限（毫米）：再短已不成扇，按零料处理不承接估算。 */
const val FANRIB_MIN_LENGTH_MM = 10.0

/** 骨长合法上限（毫米）：超出视为超大件，本形制口径不承接。 */
const val FANRIB_MAX_LENGTH_MM = 1000.0

/** 开度角合法下限（度）：0 度即收合状态，不出弧面。 */
const val FANRIB_MIN_ANGLE_DEG = 0.0

/** 开度角合法上限（度）：折扇展开不超过半圆，超 180 度属团扇口径。 */
const val FANRIB_MAX_ANGLE_DEG = 180.0

/** 单片扇骨料厚与骨长的经验比例：骨身越长越粗，取骨长的 0.8% 作料厚估值。 */
const val FANRIB_BONE_THICK_RATIO = 0.008

/** 收合叠压系数：多股叠成一束时倒角与料隙占去一部分厚度，取 0.92。 */
const val FANRIB_CLOSED_PACK_FACTOR = 0.92

/** 错误码 0：输入成立，结果三件数值可采信。 */
const val FANRIB_OK = 0

/** 错误码 1：骨数不在 [MIN_BONES, MAX_BONES] 闭区间内。 */
const val FANRIB_ERR_BONE_COUNT = 1

/** 错误码 2：骨长越界或非正数，形制不成立。 */
const val FANRIB_ERR_BONE_LENGTH = 2

/** 错误码 3：开度角越界（含 0、负角、超半圆）。 */
const val FANRIB_ERR_ANGLE = 3

/** 错误码 4：输入出现 NaN 或无穷大，无法参与几何折算。 */
const val FANRIB_ERR_NON_FINITE = 4

/** 用纸加裁比例：糊面须留修边余量，按扇面面积加裁 8%。 */
const val FANRIB_PAPER_ALLOWANCE = 0.08

/** 扇面外缘与骨身之间的包边余量（毫米）：下料时沿弧外扩。 */
const val FANRIB_EDGE_MARGIN_MM = 4.0

/**
 * 形制输入：骨数（股）、骨长（毫米，自扇钉至骨梢）、开度角（度）。
 * 为什么用基本类型而不是包装类：工艺注记不接受 null，缺参由非法码兜住。
 */
data class FanribformInput(
    val boneCount: Int,
    val boneLengthMm: Double,
    val openingAngleDeg: Double,
)

/**
 * 形制结果：弧长、用纸面积、收合厚度均为毫米口径；
 * 非法时三件数值回退 0，并带错误码，调用方凭 errorCode 判断是否采信。
 */
data class FanribformResult(
    val arcLengthMm: Double,
    val paperAreaSqMm: Double,
    val closedThicknessMm: Double,
    val errorCode: Int,
) {
    /** 成立判定：错误码为 0 才算出图，避免上层只看数值非零。 */
    val ok: Boolean
        get() = errorCode == FANRIB_OK
}

/**
 * 形制台账条目：把一次估算连同输入一并落账，便于汇总时回溯每把扇的来路。
 */
data class FanribformEntry(
    val label: String,
    val input: FanribformInput,
    val result: FanribformResult,
) {
    /** 是否有效入账：无效条目只登记原因，不参与均摊。 */
    val booked: Boolean
        get() = result.ok
}

/** 错误码到中文释义的对照：分册登记时直接取用，不在各处散写文案。 */
fun fanribformReason(code: Int): String = when (code) {
    FANRIB_OK -> "形制成立"
    FANRIB_ERR_BONE_COUNT -> "骨数越界"
    FANRIB_ERR_BONE_LENGTH -> "骨长越界"
    FANRIB_ERR_ANGLE -> "开度角越界"
    FANRIB_ERR_NON_FINITE -> "输入非有限数"
    else -> "未知错误"
}

/** 骨料规格视图：把三项原始输入归拢成一份可读规格，供台账与复算取用。 */
data class BoneSpec(
    val boneCount: Int,
    val boneLengthMm: Double,
    val openingAngleDeg: Double,
) {
    /** 是否带得动一扇面：骨数与骨长为正才视为有效规格。 */
    val feasible: Boolean
        get() = boneCount > 0 && boneLengthMm > 0.0

    /** 规格简码：落账用，只拼数值不拼中文。 */
    val slug: String
        get() = "n${boneCount}-l${boneLengthMm}-a${openingAngleDeg}"
}

/** 骨数档位文案：按疏密给排料提示，越界回“待定”。 */
fun fanribDensityLabel(boneCount: Int): String = when {
    boneCount < FANRIB_MIN_BONES -> "待定"
    boneCount <= 16 -> "疏骨"
    boneCount <= 32 -> "匀骨"
    else -> "密骨"
}

