package io.legado.app.core.host.syrupcook

/**
 * 糖煮分阶模型（纯 JVM 注记，不读系统钟、不做 IO、不碰平台类型）。
 *
 * 工艺口径：按糖液糖度（Brix）把一批果料落进五阶工序：选果 / 削皮 / 糖渍 / 糖煮 / 烘干。
 * 本包只做糖煮分阶注记，绕开制糖四包（sugarcane/sugarmill/syrupboil/molasscask），
 * 不反向引用其熬煮状态。
 */

/** 分阶归因：CLASSIFIED 落阶正常；B_OUT_OF_RANGE 糖度越界；B_NAN 非有限值；INVALID 其余非法。 */
enum class CookReason {
    CLASSIFIED,
    B_OUT_OF_RANGE,
    B_NAN,
    INVALID,
}

/**
 * 五阶工序定义。
 *
 * @property order 工序序号（1 起）。
 * @property label 工序名（中文注记）。
 * @property lowerBound 区间下界（Brix，含）。
 * @property upperBound 区间上界（Brix，含；上界即下一阶下界）。
 */
enum class CookStage(
    val order: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
) {
    /** 阶 1：选果，糖度 ≤ 15。 */
    SELECT(1, "选果", 0.0, 15.0),

    /** 阶 2：削皮，15 < 糖度 ≤ 30。 */
    PEEL(2, "削皮", 15.0, 30.0),

    /** 阶 3：糖渍，30 < 糖度 ≤ 45。 */
    MACERATE(3, "糖渍", 30.0, 45.0),

    /** 阶 4：糖煮，45 < 糖度 ≤ 60。 */
    BOIL(4, "糖煮", 45.0, 60.0),

    /** 阶 5：烘干，糖度 > 60。 */
    DRY(5, "烘干", 60.0, 100.0),
}

/**
 * 落阶结论（字段全部非空，禁 null 兜底；非法糖度也返回确定对象）。
 *
 * @property reason 落阶归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property stage 落定工序；非法时为 null 安全占位——取 [CookStage.SELECT] 仅作字段占位。
 * @property stageOrder 工序序号；非法为 0。
 * @property stageLabel 工序名；非法为空串。
 * @property brix 入参糖度原值。
 * @property lowerBound 所属区间下界。
 * @property upperBound 所属区间上界。
 * @property onBoundary 是否恰好压在四道边界值之一上。
 * @property classified 是否成功落阶。
 * @property boundaryNote 边界归属说明。
 * @property nextOrder 下一工序序号；末阶或非法为 0。
 * @property nextLabel 下一工序名；末阶为「出缸」，非法为空串。
 * @property stageAdvice 本工序处置提示语。
 */
data class CookResolution(
    val reason: CookReason,
    val messageKey: String,
    val stage: CookStage,
    val stageOrder: Int,
    val stageLabel: String,
    val brix: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val onBoundary: Boolean,
    val classified: Boolean,
    val boundaryNote: String,
    val nextOrder: Int,
    val nextLabel: String,
    val stageAdvice: String,
)

/** 事件封闭集合：壳层发动作，分阶规则收口在 [SyrupCookHost]。 */
sealed interface CookEvent {

    /** 按糖度落阶；越界落 Failed，非有限值单独归因。 */
    data class Classify(
        val brix: Double,
        val nowMs: Long,
    ) : CookEvent

    /** 复位：清空落阶结论（累计统计不清零）。 */
    data object Reset : CookEvent
}

/** 收口标记：CLASSIFIED 正常落阶；OUT_OF_RANGE 糖度越界；NAN 非有限值；INVALID 其余非法。 */
enum class CookMark {
    CLASSIFIED,
    OUT_OF_RANGE,
    NAN,
    INVALID,
}

/** 宿主显式三态：Ready 落阶正常；Empty 待判；Failed 入参非法。 */
sealed interface CookStageHost {

    data object Ready : CookStageHost

    data object Empty : CookStageHost

    data object Failed : CookStageHost
}
