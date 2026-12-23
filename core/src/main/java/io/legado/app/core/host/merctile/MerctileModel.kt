package io.legado.app.core.host.merctile

import io.legado.app.core.globe.GlobeTileCoord

/**
 * 瓦片与像素定位纯数据模型（纯 JVM，整数口径）。
 *
 * 为什么复用既有契约：XYZ 瓦片编号体系（层级 z、列 x、行 y、原点左上、y 南向递增）
 * 已由 `core/globe/TileCoordinateContract.kt` 冻结；本包不另立一套行列定义，
 * 瓦片号直接落成既有 [GlobeTileCoord]，本包只补「世界像素 → 瓦片号 + 瓦片内像素」这一步。
 * 适用条件：px / py 为层级画布全局世界像素，z 合法域对齐 GlobeTileContract。
 */

/**
 * 定位输入：世界像素横纵坐标 + 缩放档。
 *
 * @param px 画布全局横坐标（原点左上，东向递增）
 * @param py 画布全局纵坐标（原点左上，南向递增）
 * @param z 缩放档；合法域见 GlobeTileContract.MIN_ZOOM / MAX_ZOOM
 * @param nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟
 */
data class MerctileInput(
    val px: Long,
    val py: Long,
    val z: Int,
    val nowMs: Long,
)

/**
 * 定位结果四态，禁 null 兜底。
 * Ready 携带瓦片坐标、瓦片内像素与瓦片总数；Degraded 落在瓦片边界；
 * Empty 未载入像素；Failed 携带错误码与文案键。
 */
sealed class MerctileResult {

    /** 定位成功：coord 为既有契约瓦片号，innerPx / innerPy 为瓦片内像素。 */
    data class Ready(
        val coord: GlobeTileCoord,
        val innerPx: Int,
        val innerPy: Int,
        val tileCount: Int,
        val nowMs: Long,
    ) : MerctileResult()

    /** 像素恰落在瓦片边界上，跨缝渲染需注意拼缝对齐。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MerctileResult()

    /** 像素尚未载入；本包不主动产生，保留给壳层空帧对齐四态契约。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MerctileResult()

    /** 非法输入：缩放档越界 / 像素为负 / 瓦片号越界，落 Failed 不夹紧。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MerctileResult()
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MerctileStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 处置标记：PLAIN 常规通过；BOUNDARY 跨缝边界；INVALID 非法输入；EMPTY 未载入。 */
enum class MerctileMark {
    PLAIN,
    BOUNDARY,
    INVALID,
    EMPTY,
}
