package io.legado.app.core.host.mercproj

/**
 * 墨卡托投影正反算纯数据模型（纯 JVM，禁浮点）。
 *
 * 为什么要有这一层：投影口径（微度经纬 ↔ 世界像素）必须收口在不可变值对象里，
 * 壳层只做渲染，不得就地换算；输入、结果、状态枚举各自独立声明，不引用其他 host 包。
 * 适用条件：经度 / 纬度单位为微度整数（1 度 = 1_000_000），缩放档 0..20。
 */

/**
 * 正算输入：微度经纬 + 缩放档。
 *
 * @param lonMicro 经度微度，合法域 [-180_000_000, 180_000_000]
 * @param latMicro 纬度微度，合法域 [-85_000_000, 85_000_000]
 * @param zoom 缩放档，合法域 [0, 20]
 * @param nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算
 */
data class MercprojFwdInput(
    val lonMicro: Long,
    val latMicro: Long,
    val zoom: Int,
    val nowMs: Long,
)

/**
 * 反算输入：世界像素 x / y + 缩放档。
 *
 * @param x 世界像素横坐标，合法域 [0, worldWidth]
 * @param y 世界像素纵坐标，合法域 [0, worldHeight]
 * @param zoom 缩放档，合法域 [0, 20]
 * @param nowMs 调用方传入的毫秒时间戳
 */
data class MercprojBackInput(
    val x: Long,
    val y: Long,
    val zoom: Int,
    val nowMs: Long,
)

/**
 * 投影结果四态，禁 null 兜底。
 * Ready 携带世界像素（正算）或微度经纬（反算）；
 * Degraded 高纬形变提示；Empty 未载入坐标；Failed 携带错误码与文案键。
 */
sealed class MercprojResult {

    /** 正算 / 反算成功：两套坐标同帧携带，未填方向的一侧保持 0。 */
    data class Ready(
        val x: Long,
        val y: Long,
        val lonMicro: Long,
        val latMicro: Long,
        val nowMs: Long,
    ) : MercprojResult()

    /** 高纬（绝对值 ≥ 80 度）投影拉伸明显，结果可用但精度偏粗；x / y 同步回传。 */
    data class Degraded(
        val x: Long,
        val y: Long,
        val lonMicro: Long,
        val latMicro: Long,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercprojResult()

    /** 坐标尚未载入；本包不主动产生，保留给壳层空帧对齐四态契约。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercprojResult()

    /** 非法输入：越界经纬 / 越界像素 / 非法缩放档，落 Failed 不夹紧。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercprojResult()
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MercprojStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 处置标记：PLAIN 常规通过；HIGH_LAT 高纬降级；INVALID 非法输入；EMPTY 未载入。 */
enum class MercprojMark {
    PLAIN,
    HIGH_LAT,
    INVALID,
    EMPTY,
}
