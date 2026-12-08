package io.legado.app.core.host.mumeblank

/**
 * 梅纹空态兜底模型：样本为空 / 单瓣 / 全同色 / 坐标全 NaN / 极密 / 极疏六种输入各落确定结果对象，
 * 禁 null、禁崩。纯 JVM；本包独立声明状态与事件，不引用其他 host 包。
 *
 * 为什么坐标允许 NaN：采集中断时 x/y 可能缺数，全 NaN 是要被识别的兜底场景之一；
 * 但间距、明度、饱和度走整数区间校验，NaN 不渗进加权与归并。
 */

/** 空态场景枚举：NONE 非空态；EMPTY 样本为空；SINGLE 单瓣；MONO_CHROME 全同色；ALL_NAN 坐标全 NaN；TOO_DENSE 极密；TOO_SPARSE 极疏；INVALID 入参非法。 */
enum class BlankKind {
    NONE,
    EMPTY,
    SINGLE,
    MONO_CHROME,
    ALL_NAN,
    TOO_DENSE,
    TOO_SPARSE,
    INVALID,
}

/**
 * 兜底采样点。
 *
 * @property x 横坐标（允许 NaN，供全 NaN 场景识别）。
 * @property y 纵坐标（允许 NaN）。
 * @property spacingMm 瓣间距（毫米）；必须 ≥0，负值记 INVALID。
 * @property lightness 明度 0–100；越界记 INVALID。
 * @property saturation 饱和度 0–100；越界记 INVALID。
 */
data class BlankSample(
    val x: Double,
    val y: Double,
    val spacingMm: Int,
    val lightness: Int,
    val saturation: Int,
)

/**
 * 兜底结论（全部非空，禁 null 兜底对象）。
 *
 * @property kind 命中的空态场景。
 * @property code 场景码；正常态为 0。
 * @property messageKey 文案键，供壳层取提示语。
 * @property suggestion 处置建议文案键。
 * @property resolved 是否可正常落梅纹（非空态为 true）。
 * @property sampleCount 采样个数（入参原值）。
 * @property fallbackKey 兜底取值键：空态下壳层按此取缓存 / 复制 / 均值等替代样本。
 * @property avgSpacing 平均瓣间距（整数截断）；空表为 0。
 * @property errorCode 错误码；正常态为 0。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class BlankResolution(
    val kind: BlankKind,
    val code: Int,
    val messageKey: String,
    val suggestion: String,
    val resolved: Boolean,
    val sampleCount: Int,
    val fallbackKey: String,
    val avgSpacing: Int,
    val errorCode: Int,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，空态识别收口在 [MumeblankHost]。 */
sealed interface BlankEvent {

    /** 按一组采样点识别空态；非法值落 Failed，六种场景各落确定结论。 */
    data class Inspect(
        val samples: List<BlankSample>,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空兜底结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记，与场景一一对应，供观测打点。 */
enum class BlankMark {
    NONE,
    EMPTY,
    SINGLE,
    MONO_CHROME,
    ALL_NAN,
    TOO_DENSE,
    TOO_SPARSE,
    INVALID,
}

/** 宿主显式四态：Ready 非空态；Empty 空样本 / 单瓣；Degraded 其他兜底场景；Failed 入参非法。 */
sealed interface BlankStage {
    data object Ready : BlankStage
    data object Empty : BlankStage
    data object Degraded : BlankStage
    data object Failed : BlankStage
}
