package io.legado.app.core.host.bellsstep

/**
 * 节拍阶（铃鼓打击层）模型层。
 * 口径：把每分钟拍数（BPM）切成五阶——散板 / 慢板 / 中板 / 快板 / 急板；
 * 阶边界与等值归属在本层写死，Host 只做查表判定，保证全项目同一套切分口径。
 */

/** 五阶枚举：index 即阶序，由慢到快递增，便于统计层做相邻阶比较。 */
enum class BellsStepTier(val label: String, val index: Int) {
    /** 散板：自由节拍，BPM 低于慢板下限。 */
    SANBAN("散板", 0),

    /** 慢板：从容舒展。 */
    MANBAN("慢板", 1),

    /** 中板：叙事常规速度。 */
    ZHONGBAN("中板", 2),

    /** 快板：紧凑推进。 */
    KUAIBAN("快板", 3),

    /** 急板：最高速段落。 */
    JIBAN("急板", 4);

    companion object {
        /** 按阶序反查；越序返回 null，由 Host 决定兜底。 */
        fun byIndex(index: Int): BellsStepTier? = entries.firstOrNull { it.index == index }
    }
}

/** 阶边界常量：下界闭、上界开；等值归属在 [BellsStepBounds] 注释中写死。 */
object BellsStepBounds {
    /** 散板上界（不含）：BPM < 此值归散板。 */
    const val SANBAN_TOP = 40.0

    /** 慢板下界（含）：BPM = 40 归慢板，不归散板。 */
    const val MANBAN_FLOOR = 40.0

    /** 慢板上界（不含）：BPM < 此值归慢板。 */
    const val MANBAN_TOP = 60.0

    /** 中板下界（含）：BPM = 60 归中板，不归慢板。 */
    const val ZHONGBAN_FLOOR = 60.0

    /** 中板上界（不含）。 */
    const val ZHONGBAN_TOP = 90.0

    /** 快板下界（含）：BPM = 90 归快板，不归中板。 */
    const val KUAIBAN_FLOOR = 90.0

    /** 快板上界（不含）。 */
    const val KUAIBAN_TOP = 120.0

    /** 急板下界（含）：BPM = 120 归急板，不归快板。 */
    const val JIBAN_FLOOR = 120.0

    /** 极巨阈值：超过即判异常，避免统计均值被离谱值拉高。 */
    const val EXTREME = 1.0E9
}

/** 判定结果：tier 为命中阶；code 非 0 时 tier 回落散板作占位，不抛异常。 */
data class BellsStepResult(
    val bpm: Double,
    val tier: BellsStepTier,
    val tierIndex: Int,
    val lower: Double,
    val upper: Double,
    val code: Int,
    val message: String
) {
    /** 是否有效：只有 code 为 0 的阶序允许进入节奏编排。 */
    val ok: Boolean get() = code == 0
}

/** 错误码表：与 Host 判定、测试断言共用。 */
object BellsStepCode {
    /** 有效。 */
    const val OK = 0

    /** BPM 为 NaN：缺失值按非法处理，不猜阶。 */
    const val ERR_NAN = 1

    /** BPM 为负：速度不能为负。 */
    const val ERR_NEGATIVE = 2

    /** BPM 极巨：超出可统计范围。 */
    const val ERR_EXTREME = 3
}

/** 相邻阶跃迁记录：段落间从哪一阶变到哪一阶、阶距多少。 */
data class BellsStepTransition(
    val from: BellsStepTier,
    val to: BellsStepTier,
    val gap: Int
) {
    /** 是否相邻阶：阶距为 1 才算平滑衔接。 */
    val isAdjacent: Boolean get() = gap == 1
}

/** 各阶编排说明：口径写死，供界面与编排提示共用同一段文案。 */
object BellsStepDescriptions {
    /** 按阶取中文编排说明；未知阶回落通用文案。 */
    fun of(tier: BellsStepTier): String = when (tier) {
        BellsStepTier.SANBAN -> "自由节拍，随气息起落，不钉死速度"
        BellsStepTier.MANBAN -> "从容舒展，适合铺陈身段与水袖"
        BellsStepTier.ZHONGBAN -> "叙事常规速度，进退步距稳定"
        BellsStepTier.KUAIBAN -> "紧凑推进，锣鼓点加密"
        BellsStepTier.JIBAN -> "最高速段落，收束全剧情绪"
    }
}

/** 阶区间描述：供界面展示“本阶落在 [lower, upper)”。 */
data class BellsStepBand(val tier: BellsStepTier, val lower: Double, val upper: Double) {
    /** 区间是否闭下界：与切分口径一致，下界含、上界不含。 */
    val lowerInclusive: Boolean get() = true

    /** 区间是否闭上界：恒为开区间上界。 */
    val upperInclusive: Boolean get() = false
}
