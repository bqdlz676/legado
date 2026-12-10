package io.legado.app.core.host.spirittabletform

/**
 * 庙室形制注记模型：面阔、进深、龛位数推单龛面积、进深比与可容神主数，纯 JVM 纯数值。
 *
 * 为什么用双精度度量：庙制丈量以丈为单位，面阔进深可带小数；龛位是离散尊数，仍以整数入参。
 * 越界一律回错误码，不在规则层抛异常——壳层按码位分支取提示语，规则层保持可重入、可单测。
 */

/** 形制错误码：OK 合法；其余各码对应一类越界，顺序即 Host 内校验先后次序。 */
enum class FormErrCode(val code: Int, val note: String) {
    OK(0, "入参在庙制合理区间内"),
    NAN_INPUT(1, "度量为 NaN：丈尺未立，不可入算"),
    INF_INPUT(2, "度量为无穷大：超出丈量上限"),
    INVALID_WIDTH(3, "面阔非正数：无墙不成室"),
    INVALID_DEPTH(4, "进深非正数：进深为零则龛位无落地之地"),
    INVALID_ALCOVE(5, "龛位为负：龛位只增不欠"),
    ALCOVE_ZERO(6, "龛位为零：空室待祔"),
    OVERSIZE(7, "面阔或进深超极巨上限：殿宇无此规制"),
    ;

    /** 码位是否属于可回退到空态而非失败。 */
    val recoverable: Boolean
        get() = this == ALCOVE_ZERO
}

/** 形制归因：READY 可落龛；EMPTY 空室待祔；INVALID 越界失败。 */
enum class FormReason {
    READY,
    EMPTY,
    INVALID,
}

/** 收口标记，与错误码一一对应，供壳层打点取色。 */
enum class FormMark {
    READY,
    ALCOVE_ZERO,
    NAN_INPUT,
    INF_INPUT,
    INVALID_WIDTH,
    INVALID_DEPTH,
    INVALID_ALCOVE,
    OVERSIZE,
}

/**
 * 庙室形制结论（全部非 null，非法项以 0 或 NaN 哨兵回写，绝不出空指针）。
 *
 * @property reason 形制归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排龛。
 * @property width 面阔原值（丈）。
 * @property depth 进深原值（丈）。
 * @property alcoveCount 龛位原值（尊）。
 * @property roomArea 室面积 = 面阔 × 进深（平方丈）。
 * @property singleAlcoveArea 单龛面积 = 室面积 / 龛位数；龛位为零时回 0。
 * @property depthWidthRatio 进深比 = 进深 / 面阔；面阔为零时回 0，不做除零保护外的特殊裁剪。
 * @property capacityByAlcove 按龛位计的可容神主数 = 龛位 × 每龛祔位数。
 * @property capacityByArea 按面积计的可容神主数 = 室面积 / 每主占地基准（向下取整）。
 * @property capacity 实可容神主数，取两段口径的较小值，两口径互校以防虚容。
 * @property errCode 形制错误码，合法为 OK。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val width: Double,
    val depth: Double,
    val alcoveCount: Int,
    val roomArea: Double,
    val singleAlcoveArea: Double,
    val depthWidthRatio: Double,
    val capacityByAlcove: Int,
    val capacityByArea: Int,
    val capacity: Int,
    val errCode: FormErrCode,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [SpirittabletformHost]。 */
sealed interface FormEvent {

    /** 按面阔、进深、龛位推形制；越界回错误码，不抛异常。 */
    data class Inspect(
        val width: Double,
        val depth: Double,
        val alcoveCount: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形制结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 宿主显式三态：Ready 可排龛；Empty 空室待祔；Failed 越界失败。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
