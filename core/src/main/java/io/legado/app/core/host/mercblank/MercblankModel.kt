package io.legado.app.core.host.mercblank

/**
 * 空态与非法态诊断纯数据模型（纯 JVM，整数口径）。
 *
 * 为什么要有这一层：地图未载入、缩放档越界、纬度超界、世界像素为负三类非法态，
 * 必须各自给出独立文案键与建议键，壳层只做翻译；判定收口在 Host，不在页面散写分支。
 * 适用条件：纯内存判定，不做 IO，不等异步，时间戳由入参带入。
 */

/**
 * 诊断输入。
 *
 * @param zoom 缩放档，合法域 [0, 20]
 * @param latMicro 纬度微度，合法域 [-85_000_000, 85_000_000]
 * @param x 世界像素横坐标；不得为负
 * @param y 世界像素纵坐标；不得为负
 * @param nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟
 */
data class MercblankInput(
    val zoom: Int,
    val latMicro: Long,
    val x: Long,
    val y: Long,
    val nowMs: Long,
)

/**
 * 诊断结果四态，禁 null 兜底。
 * Ready 装配正常文案；Degraded 高纬建议缩小档位；
 * Empty 坐标尚未载入；Failed 三类非法输入各带错误码与文案键。
 */
sealed class MercblankResult {

    /** 输入全部合法，可正常出图。 */
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercblankResult()

    /** 高纬（绝对值 ≥ 80 度）投影拉伸明显，建议缩小档位查看。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercblankResult()

    /** 坐标尚未载入；供壳层空帧引导补数据。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercblankResult()

    /** 非法输入：缩放档越界 / 纬度超界 / 像素为负，落 Failed 不夹紧。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercblankResult()
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MercblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 处置标记：PLAIN 常规通过；HIGH_LAT 高纬降级；INVALID 非法输入；EMPTY 未载入。 */
enum class MercblankMark {
    PLAIN,
    HIGH_LAT,
    INVALID,
    EMPTY,
}
