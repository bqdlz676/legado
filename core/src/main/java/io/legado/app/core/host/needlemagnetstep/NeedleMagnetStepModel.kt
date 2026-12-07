package io.legado.app.core.host.needlemagnetstep

/**
 * 校针分阶模型：按残余偏角把罗盘磁针归入五道工艺阶——
 * 置针 / 磁化 / 定中 / 封盘 / 校偏。
 *
 * 口径：偏角取绝对值比较，符号只表示东偏或西偏，不影响落阶；
 * 四档边界 0.5 / 2.0 / 8.0 / 30.0 度。边界归属写死：偏角恰等于上限值时，
 * 归入精度要求更高的相邻阶（精阶）。理由：工艺校验以“达到上限即合格”为口径，
 * 边界值只占一阶，避免同一颗针被两阶重复记档。
 */

/** 工艺阶：
 *  @param order 阶序，1 为终校（偏角最小），5 为初装（偏角最大）；
 *  @param label 阶名（置针/磁化/定中/封盘/校偏）；
 *  @param upperBound 本阶偏角上限（度）；开顶阶取正无穷。
 */
enum class NeedleMagnetStepStage(
    val order: Int,
    val label: String,
    val upperBound: Double
) {
    /** 校偏：偏角 ≤ 0.5 度，终校完成阶。 */
    CALIBRATE(1, "校偏", 0.5),

    /** 封盘：0.5 < 偏角 ≤ 2.0 度，封固前复测阶。 */
    SEAL(2, "封盘", 2.0),

    /** 定中：2.0 < 偏角 ≤ 8.0 度，磁针回中阶。 */
    CENTER(3, "定中", 8.0),

    /** 磁化：8.0 < 偏角 ≤ 30.0 度，充磁矫顽阶。 */
    MAGNETIZE(4, "磁化", 30.0),

    /** 置针：偏角 > 30.0 度，粗装初阶。 */
    SET_NEEDLE(5, "置针", Double.POSITIVE_INFINITY);

    companion object {
        /** 按阶名取阶；未知名回落置针，保证调用方不拿到 null。 */
        fun byLabel(label: String): NeedleMagnetStepStage {
            return values().firstOrNull { it.label == label } ?: SET_NEEDLE
        }
    }
}

/** 分阶入参：
 *  @param errorDegrees 残余偏角（度），可带正负号表示偏向；落阶按绝对值。 */
data class NeedleMagnetStepSpec(val errorDegrees: Double)

/** 分阶结果：
 *  @param ok 是否分阶成功；
 *  @param code 错误码；
 *  @param message 人读说明；
 *  @param stage 落入工艺阶；
 *  @param absoluteError 偏角绝对值；
 *  @param signedError 原始带符号偏角；
 *  @param boundaryHit 是否恰落某档边界值（容差内）。
 */
data class NeedleMagnetStepResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val stage: NeedleMagnetStepStage,
    val absoluteError: Double,
    val signedError: Double,
    val boundaryHit: Boolean
) {
    companion object {
        /** 错误工厂：阶回落置针，数值归零，不向调用方抛异常。 */
        fun error(
            code: NeedleMagnetStepCode,
            spec: NeedleMagnetStepSpec
        ): NeedleMagnetStepResult {
            return NeedleMagnetStepResult(
                ok = false,
                code = code.code,
                message = code.reason,
                stage = NeedleMagnetStepStage.SET_NEEDLE,
                absoluteError = 0.0,
                signedError = spec.errorDegrees,
                boundaryHit = false
            )
        }

        /** 成功工厂：填入阶、绝对值与边界标记。 */
        fun success(
            stage: NeedleMagnetStepStage,
            absoluteError: Double,
            signedError: Double,
            boundaryHit: Boolean
        ): NeedleMagnetStepResult {
            return NeedleMagnetStepResult(
                ok = true,
                code = NeedleMagnetStepCode.OK.code,
                message = NeedleMagnetStepCode.OK.reason,
                stage = stage,
                absoluteError = absoluteError,
                signedError = signedError,
                boundaryHit = boundaryHit
            )
        }
    }

    /** 是否终校阶（校偏）。 */
    fun isFinalCalibration(): Boolean = stage == NeedleMagnetStepStage.CALIBRATE
}

/** 错误码：0 为分阶成功，其余为入参非法。 */
enum class NeedleMagnetStepCode(val code: Int, val reason: String) {
    /** 分阶成功。 */
    OK(0, "分阶成功"),

    /** 偏角为 NaN，不可比较落阶。 */
    ERR_NAN(1, "偏角为 NaN"),

    /** 偏角为无穷大，超出任何工艺阶范围。 */
    ERR_INF(2, "偏角为无穷大"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(3, "内部兜底，不应到达");

    companion object {
        fun fromCode(code: Int): NeedleMagnetStepCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 分阶常量：边界值与容差写死在此处。 */
object NeedleMagnetStepConstants {
    /** 校偏上限（度）：恰等于此值归校偏阶。 */
    const val BOUNDARY_CALIBRATE: Double = 0.5

    /** 封盘上限（度）：恰等于此值归封盘阶。 */
    const val BOUNDARY_SEAL: Double = 2.0

    /** 定中上限（度）：恰等于此值归定中阶。 */
    const val BOUNDARY_CENTER: Double = 8.0

    /** 磁化上限（度）：恰等于此值归磁化阶。 */
    const val BOUNDARY_MAGNETIZE: Double = 30.0

    /** 边界命中容差：浮点误差在此范围内视为恰落边界。 */
    const val BOUNDARY_EPS: Double = 1e-9
}
