package io.legado.app.core.host.papermouldform

/**
 * 纸模形制模型：由帘幅宽、帘条数、帘目推单张面积、滤水率与纤维截留率，纯 JVM 纯整数。
 *
 * 为什么走整数千分率：纸坊落模按整帘整目计数，比率只用于横向比较，千分率整数足够且避免浮点漂移；
 * 所有除法在分母已判零之后才进行，杜绝除零异常。
 */

/** 形制归因：READY 正常；WIDTH_ZERO 幅宽为零；STRIP_ZERO 帘条为零；MESH_ZERO 帘目为零；OVER_SIZE 超上限；INVALID 入参非法。 */
enum class FormReason {
    READY,
    WIDTH_ZERO,
    STRIP_ZERO,
    MESH_ZERO,
    OVER_SIZE,
    INVALID,
}

/**
 * 形制结论（全部整数，禁 null 兜底）。
 *
 * @property reason 形制归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落帘成纸。
 * @property widthCm 帘幅宽（入参原值，厘米）。
 * @property stripCount 帘条数（入参原值）。
 * @property meshCount 帘目数（入参原值）。
 * @property areaCm2 单张面积 = 幅宽 × 帘条（平方厘米，分母判零后计算）。
 * @property drainPerMille 滤水率千分率：条隙占比，条数越多条隙越宽滤水越快。
 * @property retentionPerMille 截留率千分率：帘目占比，目数越密截留纤维越强。
 * @property stripGapMm 条均宽 = 幅宽 / 帘条（毫米当量，整数商，判零后计算）。
 * @property remainderPerMille 弃缝损失千分率 = 1000 - 滤水 - 截留，恒非负。
 * @property advisedMesh 建议帘目：正常沿用原值，空态回落默认目数。
 * @property lowRetention 是否截留偏低（低于低留阈值），供壳层提示加密帘目。
 */
data class MoldResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val widthCm: Int,
    val stripCount: Int,
    val meshCount: Int,
    val areaCm2: Int,
    val drainPerMille: Int,
    val retentionPerMille: Int,
    val stripGapMm: Int,
    val remainderPerMille: Int,
    val advisedMesh: Int,
    val lowRetention: Boolean,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [PapermouldformHost]。 */
sealed interface MoldEvent {

    /** 按幅宽、帘条、帘目推形制；负值与超上限落 Failed，零值分条落 Empty。 */
    data class Inspect(
        val widthCm: Int,
        val stripCount: Int,
        val meshCount: Int,
        val nowMs: Long,
    ) : MoldEvent

    /** 复位：清空形制结论（累计统计不清零）。 */
    data object Reset : MoldEvent
}

/** 收口标记：与归因一一对应，便于观测打点。 */
enum class FormMark {
    READY,
    WIDTH_ZERO,
    STRIP_ZERO,
    MESH_ZERO,
    OVER_SIZE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 截留偏低；Empty 零值；Failed 入参非法或超上限。 */
sealed interface MoldStage {

    data object Ready : MoldStage

    data object Degraded : MoldStage

    data object Empty : MoldStage

    data object Failed : MoldStage
}
