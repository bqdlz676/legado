package io.legado.app.core.host.ritualpathblank

/**
 * 祭仪轨程空态兜底模型：六类边界输入各回确定对象，禁 null、禁抛异常。
 *
 * 为什么必须逐类兜底：礼制注记在空庙、缺龛、负向、NaN、极巨、极微六种输入下都要出一条
 * 可读结论，不能把空态甩给壳层判空。每类都有确定的安全折算值与注记文案，同输入两次结果相等。
 */

/** 输入归类：六类必兜底 + 正常态 + 三类补充负向/半 NaN 态，便于注记分账。 */
enum class BlankCase(val code: Int, val label: String) {
    EMPTY_HALL(1, "空庙室"),
    ZERO_ALCOVE(2, "零龛位"),
    NEGATIVE_WIDTH(3, "负面阔"),
    NEGATIVE_DEPTH(4, "负进深"),
    NEGATIVE_ALCOVE(5, "负龛位"),
    ZERO_DIM(6, "零面阔进深"),
    ALL_NAN(7, "参数全 NaN"),
    PARTIAL_NAN(8, "半参 NaN"),
    HUGE(9, "极巨"),
    TINY(10, "极微"),
    NORMAL(0, "正常"),
    ;

    /** 是否属于需兜底折算的非常态；正常态不进 fallback 桶。 */
    val fallback: Boolean
        get() = this != NORMAL
}

/**
 * 兜底结论（全部非 null、非 NaN 哨兵折算后的值）。
 *
 * @property case 输入归类。
 * @property note 注记文案，逐类写死。
 * @property rawWidth 面阔原值（可能 NaN，仅回读用，不参与折算）。
 * @property rawDepth 进深原值。
 * @property rawAlcove 龛位原值。
 * @property safeWidth 折算后面阔：NaN/负向回 0，极巨压到上限，其余保留。
 * @property safeDepth 折算后进深，口径同 [safeWidth]。
 * @property safeAlcove 折算后龛位，口径同 [safeWidth]。
 * @property normalizedArea 折算后室面积 = safeWidth × safeDepth。
 * @property resolved 仅正常态为 true；兜底态结论确定但不落排龛。
 * @property estimatedAlcoveFloor 折算后龛位向下取整：龛位是尊数，小数龛位不成尊。
 * @property areaNote 面积注记：按折算面积给一档可读判语，供注记层直取。
 */
data class BlankOutcome(
    val case: BlankCase,
    val note: String,
    val rawWidth: Double,
    val rawDepth: Double,
    val rawAlcove: Double,
    val safeWidth: Double,
    val safeDepth: Double,
    val safeAlcove: Double,
    val normalizedArea: Double,
    val resolved: Boolean,
    val estimatedAlcoveFloor: Int,
    val areaNote: String,
    val safeAreaPerAlcove: Double,
    val caseLabel: String,
)

/** 事件封闭集合：壳层发动作，兜底规则收口在 [RitualpathblankHost]。 */
sealed interface BlankEvent {

    /** 按面阔、进深、龛位出兜底结论；任何输入都不抛异常。 */
    data class Resolve(
        val width: Double,
        val depth: Double,
        val alcove: Double,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 宿主显式二态：Ready 正常态；Fallback 兜底态。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Fallback : BlankStage
}
