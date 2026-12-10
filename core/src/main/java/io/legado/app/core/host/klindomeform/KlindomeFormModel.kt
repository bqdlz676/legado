package io.legado.app.core.host.klindomeform

// 模型层：只承载原始入参、错误码、分级枚举与不可变状态，不做计算、不引平台类型。
// 为什么这样拆：Host 只认本层的 sealed 状态，Stats 只做只读快照，三层互不反向依赖，
// 便于单测在不启动宿主的情况下直接构造入参。

/**
 * 错误码：窑体几何校验逐条回传码值对象，越界不抛异常，由 Host 翻译成状态。
 * 适用条件：本包所有非法输入都必须落在这些码内，禁止用 RuntimeException 兜底。
 */
enum class KlindomeFormCode {
    /** 输入合法，几何参数完整可算。 */
    READY,

    /** 三尺寸均为零或缺省，窑室不成形，归入空态。 */
    EMPTY,

    /** 长非法：NaN、无穷、非正或越过上下限。 */
    BAD_LENGTH,

    /** 宽非法：口径与长一致。 */
    BAD_WIDTH,

    /** 拱高非法：口径与长一致。 */
    BAD_ARCH,

    /** 任一尺寸越过工程上限，视为图纸失真。 */
    OVERSIZE,

    /** 任一尺寸低于最小砌筑下限，物理上不可施工。 */
    TINY,

    /** 参数可算但比例失衡，结果仅作提示，状态降一级。 */
    DEGRADED
}

/** 容坯量分级：按基准坯件数分宽裕 / 适中 / 局促三档，只作排布提示。 */
enum class KlindomeCapacityTier(val label: String) {
    /** 宽裕：基准数高，可留火道与垛隙。 */
    SPACIOUS("宽裕"),

    /** 适中：基准数中等，常规排布。 */
    ADEQUATE("适中"),

    /** 局促：基准数低，需减坯或改窑型。 */
    CRAMP("局促")
}

/** 均匀度分级：按评分划均衡 / 一般 / 失衡三档。 */
enum class KlindomeUniformityTier(val label: String) {
    /** 均衡：评分高，升降温气流分布顺。 */
    BALANCED("均衡"),

    /** 一般：评分中等，局部温差可控。 */
    FAIR("一般"),

    /** 失衡：评分低，需调整垛位。 */
    UNEVEN("失衡")
}

/** 窑型分级：按高跨比记高瘦 / 方整 / 扁宽三档。 */
enum class KlindomeShapeTier(val label: String) {
    /** 高瘦：高跨比大于 1.2，竖向空间富余。 */
    TALL("高瘦"),

    /** 方整：高跨比 0.7 到 1.2，接近立方。 */
    SQUARE("方整"),

    /** 扁宽：高跨比低于 0.7，横向铺开。 */
    FLAT("扁宽")
}

/** 应力分级：按拱顶应力指数划安全 / 观察 / 偏险三档。 */
enum class KlindomeStressTier(val label: String) {
    /** 安全：指数低，拱脚推力在常规容忍内。 */
    SAFE("安全"),

    /** 观察：指数偏高，需复核拱脚砌筑。 */
    WATCH("观察"),

    /** 偏险：指数高，浅拱大跨，建议改拱型。 */
    RISK("偏险")
}

/**
 * 原始入参：长 / 宽 / 拱高。
 * 单位由调用方约定（毫米或厘米），本层不做换算、不记绝对物理量，只算比例与指数。
 */
data class KlindomeFormSpec(
    val length: Double,
    val width: Double,
    val arch: Double
)

/**
 * 计算结果的四态密封类：Ready / Degraded / Empty / Failed。
 * 为什么用 sealed：调用方穷尽分支即可覆盖全部兜底路径，不会漏判空态。
 * 所有状态携带的字段均非 null，失败路径也回传确定默认件。
 */
sealed class KlindomeFormState {

    /** 就绪：计算完成，快照可直接取用。 */
    data class Ready(val stats: KlindomeFormStats) : KlindomeFormState()

    /** 降级：参数可算但比例失衡，快照仍带保守结果，note 注明失衡点。 */
    data class Degraded(val stats: KlindomeFormStats, val note: String) : KlindomeFormState()

    /** 空态：三尺寸全零或缺省，没有对象可算。 */
    object Empty : KlindomeFormState()

    /** 失败：命中非法入参，code 标明哪一项越界，reason 写判定依据。 */
    data class Failed(val code: KlindomeFormCode, val reason: String) : KlindomeFormState()
}
