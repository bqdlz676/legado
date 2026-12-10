package io.legado.app.core.host.camelliaform

/**
 * 山茶纹花形描述模型：花瓣采样点（间距 / 方位角 / 曲率）归并出对称轴数、瓣数估计与瓣宽比。
 * 纯 JVM 纯整数；本包独立声明状态与事件，不引用其他 host 包。
 *
 * 为什么采样点做成不可变 data class：采样只读参与归并，Host 内不再改字段，
 * 避免中途被回调改写导致簇数与对称轴漂移；不可变也让重复归并天然幂等。
 */

/**
 * 花形归因枚举。
 * READY 归并正常；EMPTY_SAMPLES 采样为空；SINGLE_PETAL 仅一瓣；
 * SPACING_INVALID 间距为负；ANGLE_INVALID 方位角越界；CURVATURE_INVALID 曲率越界；INVALID 其他非法。
 */
enum class FormReason {
    READY,
    EMPTY_SAMPLES,
    SINGLE_PETAL,
    SPACING_INVALID,
    ANGLE_INVALID,
    CURVATURE_INVALID,
    INVALID,
}

/**
 * 单瓣采样点。
 *
 * @property spacingMm 瓣占位宽度（毫米）；必须 ≥0，负值记 SPACING_INVALID。
 * @property angleDeg 方位角（度）；闭区间 [0, 359]，越界记 ANGLE_INVALID。
 * @property curvature 曲率（无量纲整数）；闭区间 [-CURVATURE_MAX, CURVATURE_MAX]，越界记 CURVATURE_INVALID。
 */
data class PetalSample(
    val spacingMm: Int,
    val angleDeg: Int,
    val curvature: Int,
)

/**
 * 花形描述结论（全部非空，禁 null 兜底）。
 *
 * @property reason 归并归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落山茶纹花形。
 * @property sampleCount 采样点数（入参原值个数）。
 * @property symmetryAxis 对称轴数；瓣形不对称时退化为 1。
 * @property petalEstimate 瓣数估计（方位角归并出的角度桶数）。
 * @property widthRatio 瓣宽比（百分制整数，0–100）：平均瓣宽相对参考花径占比。
 * @property avgSpacing 平均瓣宽（毫米，整数截断）。
 * @property avgCurvature 平均曲率（整数截断，向零取整）。
 * @property baseSpan 圆周分度基准（常量 360 度）。
 * @property errorCode 错误码；正常态为 0。
 * @property badIndex 首个非法采样下标；无非法为 -1。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val sampleCount: Int,
    val symmetryAxis: Int,
    val petalEstimate: Int,
    val widthRatio: Int,
    val avgSpacing: Int,
    val avgCurvature: Int,
    val baseSpan: Int,
    val errorCode: Int,
    val badIndex: Int,
)

/** 事件封闭集合：壳层发动作，花形归并规则收口在 [CamelliaformHost]。 */
sealed interface FormEvent {

    /** 按一组采样点归并花形；非法值落 Failed，空表落 Empty，单瓣落 Degraded。 */
    data class Inspect(
        val samples: List<PetalSample>,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空花形结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记，与归因一一对应，供观测打点。 */
enum class FormMark {
    READY,
    EMPTY_SAMPLES,
    SINGLE_PETAL,
    SPACING_INVALID,
    ANGLE_INVALID,
    CURVATURE_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 单瓣 / 弱对称；Empty 空采样；Failed 入参非法。 */
sealed interface FormStage {
    data object Ready : FormStage
    data object Degraded : FormStage
    data object Empty : FormStage
    data object Failed : FormStage
}
