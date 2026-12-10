package io.legado.app.core.host.ancestralhallstep

/**
 * 昭穆班位注记模型：按距太祖的世次阶距落五阶，纯 JVM 纯数值。
 *
 * 礼制口径：太祖居中，昭列左、穆列右，父子异昭穆、祖孙同昭穆；阶距为 0 是太祖本人，
 * 此后奇数阶属昭、偶数阶属穆。边界归属在此写死：每阶上界闭区间，恰等于边界值归入本阶，
 * 不做“四舍五入就近入阶”——班位是礼制序列，模糊归属会颠倒昭穆。
 */

/** 五阶班位；UNASSIGNED 仅用于非法入参的兜底结论，不参与正常排序。 */
enum class StepRank(
    val index: Int,
    val title: String,
    val side: String,
    val lower: Double,
    val upper: Double,
) {
    TAI_ZU(0, "太祖", "中", 0.0, 0.0),
    ZHAO_YI(1, "昭一", "昭", 0.0, 1.0),
    MU_YI(2, "穆一", "穆", 1.0, 2.0),
    ZHAO_ER(3, "昭二", "昭", 2.0, 3.0),
    MU_ER(4, "穆二", "穆", 3.0, 4.0),
    UNASSIGNED(-1, "未序", "无", Double.NaN, Double.NaN),
    ;

    /** 是否昭班：昭一、昭二属昭；太祖居中单列，不计入昭穆任一班。 */
    val isZhao: Boolean
        get() = this == ZHAO_YI || this == ZHAO_ER

    /** 是否穆班：穆一、穆二属穆。 */
    val isMu: Boolean
        get() = this == MU_YI || this == MU_ER

    /**
     * 阶距是否落在本阶区间：上闭下开，太祖只取 0。
     * 边界归属与 [AncestralhallstepHost.rankFor] 同口径，回读时两边可互校。
     */
    fun contains(distance: Double): Boolean = when (this) {
        TAI_ZU -> distance == 0.0
        UNASSIGNED -> false
        else -> distance > lower && distance <= upper
    }
}

/** 落阶归因：READY 落阶成立；OUTER 超出二穆外延到穆二；INVALID 入参非法。 */
enum class StepReason {
    READY,
    OUTER,
    INVALID,
}

/** 收口标记，供壳层打点取色。 */
enum class StepMark {
    READY,
    OUTER,
    NEGATIVE,
    NAN_INPUT,
    INF_INPUT,
}

/**
 * 昭穆落阶结论（全部非 null，非法项回 UNASSIGNED 哨兵）。
 *
 * @property reason 落阶归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否落阶成立。
 * @property distance 阶距原值。
 * @property rank 落阶班位。
 * @property rankIndex 班位序号（0–4），未序为 -1。
 * @property extended 是否超出二穆外延：阶距大于 4 时仍归穆二，但标记外延待祧迁另议。
 * @property boundaryNote 边界归属说明，逐阶写死，供注记层回读。
 * @property sideLabel 班属注记：中 / 昭 / 穆 / 无，随结论回读。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val distance: Double,
    val rank: StepRank,
    val rankIndex: Int,
    val extended: Boolean,
    val boundaryNote: String,
    val sideLabel: String,
)

/** 事件封闭集合：壳层发动作，昭穆规则收口在 [AncestralhallstepHost]。 */
sealed interface StepEvent {

    /** 按阶距落阶；负值、NaN、无穷大回 INVALID，不抛异常。 */
    data class Assign(
        val distance: Double,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空落阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 宿主显式三态：Ready 落阶；Outer 外延；Failed 非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Outer : StepStage

    data object Failed : StepStage
}
