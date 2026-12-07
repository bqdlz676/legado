package io.legado.app.core.host.footringblank

/**
 * 六种兜底模型（footringblank）。
 * 坏样不抛异常、不返 null，统一归一成带原因标签的确定出参，供上层安全降级。
 */

/** 兜底输入：三向尺寸加空盆身标记。 */
data class FootringBlankInput(
    val mouthDia: Double,
    val baseDia: Double,
    val height: Double,
    val isEmptyBody: Boolean
) {
    companion object {
        /** 全空便捷构造。 */
        fun empty(): FootringBlankInput = FootringBlankInput(0.0, 0.0, 0.0, true)
    }
}

/**
 * 兜底原因标签。
 * OK 表示正常样；其余六种一一对应六类坏输入，标签可回源到具体兜底分支。
 */
enum class BlankReason(val label: String) {
    OK("正常"),            // 正常样，尺寸可用
    EMPTY_BODY("空盆身"),  // 空盆身：坯体尚未成型
    ZERO_MOUTH("零口径"),  // 零口径
    NEGATIVE_BASE("负底径"), // 负底径
    ALL_NAN("全NaN"),      // 参数全 NaN
    OVERSIZE("极巨"),      // 极巨：任一尺寸超上限
    UNDERSIZE("极微")      // 极微：任一尺寸低于下限
}

/** 严重度：可修复为软兜底，不可直接重试记为硬兜底。 */
enum class BlankSeverity {
    SOFT,  // 夹值后可继续走流程
    HARD   // 需重新采集坯体尺寸
}

/** 原因描述：标签、严重度、一句处置提示。 */
data class BlankReasonDescriptor(
    val reason: BlankReason,
    val severity: BlankSeverity,
    val hint: String
)

/**
 * 兜底出参：确定对象，字段永不为 null。
 * reason 固定原因；clamped* 为兜底后的安全值；recoverable 表示能否经重试恢复；
 * note 为人类可读的兜底说明。
 */
data class FootringBlankOutcome(
    val reason: BlankReason,
    val clampedMouth: Double,
    val clampedBase: Double,
    val clampedHeight: Double,
    val recoverable: Boolean,
    val note: String
) {
    /** 是否属于兜底分支（非 OK）。 */
    val isFallback: Boolean get() = reason != BlankReason.OK

    companion object {
        /** 正常样透传。 */
        fun ok(input: FootringBlankInput): FootringBlankOutcome =
            FootringBlankOutcome(
                reason = BlankReason.OK,
                clampedMouth = input.mouthDia,
                clampedBase = input.baseDia,
                clampedHeight = input.height,
                recoverable = true,
                note = "正常盆样"
            )
    }
}
