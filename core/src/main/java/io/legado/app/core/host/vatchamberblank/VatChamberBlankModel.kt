package io.legado.app.core.host.vatchamberblank

/**
 * 六种兜底场景：空酿缸、零投料、负曲比、参数全 NaN、极巨超上限、极微低于下限。
 * 为什么枚举封闭：兜底场景清单写死，新增场景必须改本枚举与宿主分支，不留隐式兜底。
 */
enum class BlankKind {
    EMPTY_VAT,
    ZERO_FEED,
    NEGATIVE_RATIO,
    ALL_NAN,
    OVER_MAX,
    UNDER_MIN
}

/** 兜底入参：场景标识加原始三参数与陈酿天数；宿主按场景归一化，不直接采用原始坏值。 */
data class BlankInput(
    val kind: BlankKind,
    val vatCapacity: Double,
    val feedKg: Double,
    val kojiRatio: Double,
    val agingDays: Long
)

/** 兜底错误码：OK 为正常入参，FALLBACK_APPLIED 表示本次走了归一化兜底分支。 */
enum class BlankErrorCode {
    OK,
    FALLBACK_APPLIED
}

/**
 * 边界复核报告：四个归一化字段是否落在合法区间，外加在档字段计数。
 * 为什么单独成对象：归一化之后还要回查一遍是否真的入档，避免钳制口径漏字段。
 */
data class BoundaryReport(
    val capacityOk: Boolean,
    val feedOk: Boolean,
    val ratioOk: Boolean,
    val agingOk: Boolean,
    val fieldCount: Int
)

/**
 * 兜底结果：归一化后的缸容、投料、曲比、天数，降级标记、边界复核与人话说明。
 * 为什么所有字段非空类型：兜底包的职责就是禁 null、禁抛异常，坏输入也要落确定对象。
 */
data class BlankResult(
    val kind: BlankKind,
    val capacity: Double,
    val feedKg: Double,
    val ratio: Double,
    val agingDays: Long,
    val degraded: Boolean,
    val note: String,
    val errorCode: BlankErrorCode,
    val report: BoundaryReport
)

/** 兜底批次汇总：处理条数、降级条数、一次入档条数、分场景计数，供上层看兜底压力分布。 */
data class BlankBatchReport(
    val processed: Int,
    val degraded: Int,
    val clean: Int,
    val byKind: Map<BlankKind, Int>
)

/** 分场景汇总：场景标识、条数、降级占比；占比按该场景内降级条数除以场景总条数。 */
data class KindSummary(
    val kind: BlankKind,
    val count: Int,
    val degradedShare: Double
)

/** 兜底阶段对外状态四态 sealed：Ready 正常，Degraded 走了归一化，Empty 无入参，Failed 场景无法识别。 */
sealed interface BlankState {
    data object Ready : BlankState
    data object Degraded : BlankState
    data object Empty : BlankState
    data object Failed : BlankState
}
