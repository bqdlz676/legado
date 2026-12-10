package io.legado.app.core.host.splitstripstep

/**
 * 篾阶枚举：由粗到细五档，外加 INVALID 兜底档。
 * order 越小越细，供细度排序与加权使用；label 为工艺行话注记。
 */
enum class StepTier(val order: Int, val label: String, val usage: String) {
    /** 发丝篾：最细一档，可缠丝编花。 */
    HAIR(0, "发丝篾", "缠丝编花"),

    /** 丝篾：细如丝线，编细密花纹。 */
    SILK(1, "丝篾", "细密花纹"),

    /** 细篾：日用细器主料。 */
    FINE(2, "细篾", "日用细器主料"),

    /** 中篾：中等粗细，编常见篮筐。 */
    MEDIUM(3, "中篾", "常见篮筐壁身"),

    /** 粗篾：最粗一档，做骨架与大型器壁。 */
    ROUGH(4, "粗篾", "骨架与大型器壁"),

    /** 非法兜底档：宽度不可信，不参与分阶统计。 */
    INVALID(-1, "未分阶", "不可用")
}

/** 劈篾输入：只带篾宽一项，单位毫米。 */
data class StepInput(
    /** 篾宽：劈开后单根篾片的宽度，毫米。 */
    val widthMm: Double
)

/** 分阶结果模型：落阶档位、原始宽度、边界归属注记与错误码一次带出。 */
data class StepResult(
    /** 落阶档位；非法入参为 INVALID。 */
    val tier: StepTier,
    /** 档位次序，越小越细；INVALID 为 -1。 */
    val order: Int,
    /** 原始篾宽，毫米；非法值原样保留以便追溯。 */
    val widthMm: Double,
    /** 边界归属注记：说明该宽度落在哪两条边界之间。 */
    val boundaryNote: String,
    /** 错误码；分阶成功为 S000。 */
    val errorCode: String,
    /** 距最近一条分阶边界的距离，毫米；非法值记 NaN。 */
    val nearestBoundaryGap: Double = Double.NaN,
    /** 本档用途注记，取自档位字典。 */
    val tierUsage: String = ""
)

/** 分阶错误码字典：非有限值、非正宽度分别给码，不在分阶路径上抛异常。 */
enum class StepErrorCode(val code: String, val reason: String) {
    /** 宽度可信并已落阶。 */
    OK("S000", "篾宽有效，已落阶"),

    /** 宽度为 NaN 或 ±∞。 */
    NON_FINITE("S201", "篾宽不是有限数值"),

    /** 宽度小于等于零；篾片不可能有负宽，零宽也无从分阶。 */
    NON_POSITIVE("S202", "篾宽不是正值");

    companion object {
        /** 按码反查；缺项回退 OK，避免字典缺项空指针。 */
        fun fromCode(code: String): StepErrorCode =
            entries.firstOrNull { it.code == code } ?: OK
    }
}

/**
 * 分阶边界字典：四条边界把宽度轴切成五档。
 * 边界值 8.0 / 4.0 / 2.0 / 0.8 一律归相邻的更细一档（见 StepHost 注释）。
 */
object StepBoundaries {
    /** 粗篾与中篾分界，毫米。 */
    const val ROUGH_MEDIUM = 8.0

    /** 中篾与细篾分界，毫米。 */
    const val MEDIUM_FINE = 4.0

    /** 细篾与丝篾分界，毫米。 */
    const val FINE_SILK = 2.0

    /** 丝篾与发丝篾分界，毫米。 */
    const val SILK_HAIR = 0.8
}
