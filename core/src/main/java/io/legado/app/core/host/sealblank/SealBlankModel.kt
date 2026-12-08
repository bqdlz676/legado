package io.legado.app.core.host.sealblank

/** 无印章空态包：纯 JVM 文案键与建议收口，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 空态分类白名单。
 *
 * @property key 文案键，供壳层 i18n 取词。
 * @property advice 给读者的处置建议（静态兜底文案，不含用户数据）。
 */
enum class BlankCase(val key: String, val advice: String) {

    /** 尚无印章可落。 */
    NONE("seal.blank.none", "请先在书页右下角择一处留白，再落朱印"),

    /** 印面边长为零或为负。 */
    ZERO_SIZE("seal.blank.zero_size", "印面边长为零，请量取印面宽高后再盖章"),

    /** 纸色色值非法（alpha 为 0）。 */
    INVALID_PAPER("seal.blank.invalid_paper", "纸色色值非法，请更换底色纸页后再试"),

    /** 印章、尺寸、纸色齐备，非空态。 */
    VALID("seal.present", "朱印已落，无需补章"),
}

/**
 * 空态判定结果（禁 null）。
 *
 * @property case 命中的空态分类。
 * @property key 文案键，逐字取自 [BlankCase.key]。
 * @property advice 处置建议，逐字取自 [BlankCase.advice]。
 * @property recovered 输入越界但被兜底口径收回（如边长超上限按上限使用）。
 */
data class BlankResult(
    val case: BlankCase,
    val key: String,
    val advice: String,
    val recovered: Boolean,
)

/** 事件封闭集合：检视、复位；时间由事件携带，Host 不取系统时钟。 */
sealed interface BlankEvent {

    /** 检视当前落章上下文；nowMs 为调用方传入的时间锚。 */
    data class Inspect(val hasSeal: Boolean, val side: Int, val paper: Int, val nowMs: Long) : BlankEvent

    /** 复位：清空判定结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 处置标记：PLAIN 常规齐备；NONE 无印章；ZERO_SIZE 尺寸为零；INVALID_PAPER 纸色非法；RECOVERED 越界兜底；REJECTED Failed 态挡回。 */
enum class BlankMark {
    PLAIN,
    NONE,
    ZERO_SIZE,
    INVALID_PAPER,
    RECOVERED,
    REJECTED,
}

/** 宿主显式四态：Ready 齐备；Degraded 发生过兜底收回；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
