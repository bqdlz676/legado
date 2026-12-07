package io.legado.app.core.host.vinegarform

/**
 * 酿缸形制测算的输入规格：缸容、投料量、曲比三者缺一不可。
 * 为什么用纯 data class：形制计算是无状态纯函数，入参收拢成一件便于幂等复算与测试断言。
 */
data class FormSpec(
    val vatCapacity: Double,
    val feedKg: Double,
    val kojiRatio: Double
)

/** 曲比档位：LOW 偏薄、BALANCED 适中、HIGH 偏厚；档位只作观察提示，不参与错误判码。 */
enum class RatioBand {
    LOW,
    BALANCED,
    HIGH
}

/** 料液比档位：THICK 偏浓、MODERATE 适中、THIN 偏稀；按液相体积与粮料折算体积之比划分。 */
enum class LiquidBand {
    THICK,
    MODERATE,
    THIN
}

/**
 * 形制测算错误码：越界与非有限值全部走码，不抛异常。
 * 适用条件：上层按码分支展示兜底值；码序即校验先后顺序，先拦非有限再拦区间。
 */
enum class FormErrorCode {
    OK,
    VAT_INVALID,
    FEED_INVALID,
    RATIO_INVALID,
    OVER_CAPACITY,
    NON_FINITE
}

/**
 * 形制测算结果：料液比、发酵强度、预计出品率均为有限值；出错时给安全兜底值而非 null。
 * 为什么出错也返回完整对象：调用方不需要 try/catch，按 errorCode 取字段即可，空态由 Stats 兜。
 * feedVol/liquidVol/fillRatio 是测算中间量回带，便于上层复核料液平衡是否合理。
 */
data class FormResult(
    val liquidSolidRatio: Double,
    val intensity: Double,
    val yieldRate: Double,
    val feedVol: Double,
    val liquidVol: Double,
    val fillRatio: Double,
    val ratioBand: RatioBand,
    val liquidBand: LiquidBand,
    val warnings: List<String>,
    val errorCode: FormErrorCode,
    val message: String
)

/** 形制适配度：SUITABLE 装料适中，TIGHT 偏满，LOOSE 偏空，UNFIT 入参不成立。 */
enum class FormFit {
    SUITABLE,
    TIGHT,
    LOOSE,
    UNFIT
}

/** 批量形制汇总：总数、成功/不成立/超装缸容计数与平均出品率，供上层一屏览批次健康度。 */
data class FormBatchSummary(
    val total: Int,
    val ok: Int,
    val invalid: Int,
    val overCapacity: Int,
    val avgYield: Double
)

/**
 * 形制阶段对外状态，四态 sealed：Ready 测算成功，Degraded 有兜底但可继续，
 * Empty 尚无任何测算，Failed 入参不成立。为什么 sealed：状态集合封闭，when 可穷尽。
 */
sealed interface FormState {
    data object Ready : FormState
    data object Degraded : FormState
    data object Empty : FormState
    data object Failed : FormState
}
