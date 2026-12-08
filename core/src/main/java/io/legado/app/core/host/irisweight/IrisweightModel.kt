package io.legado.app.core.host.irisweight

/**
 * 鸢尾纹花色加权模型：明度 / 饱和度双通道加权，输出主色排序与权重贡献分解；两套权重可切换。
 * 纯 JVM 纯整数；本包独立声明状态与事件，不引用其他 host 包。
 *
 * 为什么系数按十分制拆：明度、饱和度各占一通道，权重写成 4/6 或 6/4，
 * 贡献分解可直接回到整数乘积，不必引入浮点比例，跨样本排序稳定可复算。
 */

/** 加权归因：READY 排序正常；EMPTY 样本为空；LIGHTNESS_INVALID 明度越界；SATURATION_INVALID 饱和度越界；INVALID 其他非法。 */
enum class WeightReason {
    READY,
    EMPTY,
    LIGHTNESS_INVALID,
    SATURATION_INVALID,
    INVALID,
}

/**
 * 两套权重方案。
 * VIBRANCY 艳色：饱和 6 / 明度 4，突出花色浓艳；SOFTNESS 柔色：明度 6 / 饱和 4，突出浅淡温润。
 * 系数按十分制，合计恒为 10，便于整数分解与方案对照。
 */
enum class WeightScheme(
    val lightWeight: Int,
    val satWeight: Int,
) {
    VIBRANCY(lightWeight = 4, satWeight = 6),
    SOFTNESS(lightWeight = 6, satWeight = 4),
    ;

    companion object {
        /** 按名取方案；未知名回落 VIBRANCY，保证方案查询不返回 null。 */
        fun of(name: String): WeightScheme = if (name == "softness") SOFTNESS else VIBRANCY
    }
}

/**
 * 单色采样。
 *
 * @property name 色名；非空串，并列时按名升序兜底。
 * @property lightness 明度 0–100；越界记 LIGHTNESS_INVALID。
 * @property saturation 饱和度 0–100；越界记 SATURATION_INVALID。
 */
data class ColorSample(
    val name: String,
    val lightness: Int,
    val saturation: Int,
)

/**
 * 单色加权结果（贡献分解 + 排序名次）。
 *
 * @property name 色名。
 * @property lightness 入参明度原值。
 * @property saturation 入参饱和度原值。
 * @property lightContrib 明度通道贡献 = 明度 × 明度系数（未除十的整数乘积）。
 * @property satContrib 饱和度通道贡献 = 饱和度 × 饱和度系数。
 * @property total 合成权重 =（明度贡献 + 饱和贡献）/ 10，整数截断。
 * @property rank 名次，从 1 起。
 */
data class ColorWeight(
    val name: String,
    val lightness: Int,
    val saturation: Int,
    val lightContrib: Int,
    val satContrib: Int,
    val total: Int,
    val rank: Int,
)

/**
 * 排序结论（全部非空，禁 null 兜底）。
 *
 * @property reason 加权归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property resolved 是否正常出排序。
 * @property scheme 本次加权所用方案。
 * @property sampleCount 采样个数（入参原值）。
 * @property topName 主色名；无样本为空串。
 * @property items 排序后的单色加权结果（名次 1 起）。
 * @property errorCode 错误码；正常态为 0。
 * @property badIndex 首个非法采样下标；无非法为 -1。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val resolved: Boolean,
    val scheme: WeightScheme,
    val sampleCount: Int,
    val topName: String,
    val items: List<ColorWeight>,
    val errorCode: Int,
    val badIndex: Int,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，加权规则收口在 [IrisweightHost]。 */
sealed interface WeightEvent {

    /** 按样本与方案加权排序；越界落 Failed，空表落 Empty。 */
    data class Analyze(
        val samples: List<ColorSample>,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空加权结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记，与归因一一对应，供观测打点。 */
enum class WeightMark {
    READY,
    EMPTY,
    LIGHTNESS_INVALID,
    SATURATION_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 预留；Empty 空样本；Failed 入参非法。 */
sealed interface WeightStage {
    data object Ready : WeightStage
    data object Degraded : WeightStage
    data object Empty : WeightStage
    data object Failed : WeightStage
}
