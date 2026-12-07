package io.legado.app.core.host.tenonfitstep

/**
 * 榫合分阶模型（案作工艺注记，纯 JVM，不读系统钟、不做 IO）。
 *
 * 口径：工艺切五阶——选料、刨光、开榫、拼装、烫蜡；按实测配合间隙（μm）落四档榫卯
 * 配合等级，并判定当前阶是否合格。间隙单位取微米：传统木工以「丝」（0.01 mm）估隙，
 * 微米计数更细，便于边界值归属写死。
 * 边界归属（写死）：30 / 60 / 100 / 150 μm 一律归入更低一档（配合更紧的一档）。
 * 理由：工匠验收取严，临界值即按更好档记，防止擦边料被降档省工；150 μm 是四档上界，
 * 恰值仍归粗合档，超过 150 才判拒收。
 */

/** 工艺五阶：选料 → 刨光 → 开榫 → 拼装 → 烫蜡。 */
enum class FitStep(val index: Int, val label: String) {
    SELECT(1, "选料"),
    PLANE(2, "刨光"),
    TENON(3, "开榫"),
    ASSEMBLE(4, "拼装"),
    WAX(5, "烫蜡"),
    ;

    companion object {
        /** 按阶号取阶；越界返回 null，由 Host 收口为非法入参，不在模型内抛异常。 */
        fun byIndex(index: Int): FitStep? = entries.firstOrNull { it.index == index }
    }
}

/** 配合四档加拒收：一档严缝、二档细作、三档常作、四档粗合、超界拒收。 */
enum class FitGrade(val gradeIndex: Int, val label: String) {
    G1_TIGHT(1, "严缝"),
    G2_FINE(2, "细作"),
    G3_COMMON(3, "常作"),
    G4_COARSE(4, "粗合"),
    GX_REJECT(5, "拒收"),
}

/** 分阶归因：READY 本阶合格；INVALID_STAGE 阶号越界；NEGATIVE_CLEARANCE 间隙为负；
 *  NAN_CLEARANCE 间隙为 NaN；REJECT_GRADE 超拒收界；STAGE_NOT_MET 本阶等级不足；
 *  DEFECT_EXCESS 选料瑕疵超标。 */
enum class StepReason {
    READY,
    INVALID_STAGE,
    NEGATIVE_CLEARANCE,
    NAN_CLEARANCE,
    REJECT_GRADE,
    STAGE_NOT_MET,
    DEFECT_EXCESS,
}

/** 收口标记，与归因一一对应。 */
enum class StepMark {
    READY,
    INVALID_STAGE,
    NEGATIVE_CLEARANCE,
    NAN_CLEARANCE,
    REJECT_GRADE,
    STAGE_NOT_MET,
    DEFECT_EXCESS,
}

/** 宿主显式四态：Ready 本阶合格；Degraded 等级不足待返工；Empty 未评估；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}

/**
 * 分阶结论（全部字段非空，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 本阶是否合格收口。
 * @property stageIndex 入参阶号原值。
 * @property step 落定工艺阶；非法阶记 [FitStep.SELECT] 占位，由 reason 标明非法。
 * @property grade 配合等级。
 * @property gradeIndex 等级序号 1–5，便于排序与打点。
 * @property clearanceUm 实测间隙原值（μm）。
 * @property defectCount 选料瑕疵点数原值。
 * @property stagePass 本阶是否通过。
 * @property expectedMaxUm 本阶允许的最大间隙（μm）；选料/刨光阶不看间隙，记零。
 * @property boundaryNote 边界归属说明，固定写死口径备查。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val stageIndex: Int,
    val step: FitStep,
    val grade: FitGrade,
    val gradeIndex: Int,
    val clearanceUm: Double,
    val defectCount: Int,
    val stagePass: Boolean,
    val expectedMaxUm: Double,
    val boundaryNote: String,
)

/** 事件封闭集合：壳层发动作，分阶规则收口在 [TenonfitstepHost]。 */
sealed interface StepEvent {

    /** 按阶号、实测间隙、瑕疵点数评估；nowMs 仅透传，不取系统时钟。 */
    data class Assess(
        val stageIndex: Int,
        val clearanceUm: Double,
        val defectCount: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空分阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}
