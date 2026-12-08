package io.legado.app.ui.map.planar

import io.legado.app.core.globe.GlobeTileCoord
import io.legado.app.core.host.merctile.MerctileHost
import io.legado.app.core.host.merctile.MerctileInput
import io.legado.app.core.host.merctile.MerctileResult
import io.legado.app.core.host.mercproj.MercprojBackInput
import io.legado.app.core.host.mercproj.MercprojFwdInput
import io.legado.app.core.host.mercproj.MercprojHost
import io.legado.app.core.host.mercproj.MercprojResult
import io.legado.app.core.host.mercscale.MercscaleHost
import io.legado.app.core.host.mercscale.MercscaleInput
import io.legado.app.core.host.mercscale.MercscaleResult
import kotlin.math.roundToLong

/**
 * 平面墨卡托瓦片链统一入口（app 侧唯一屏幕 ↔ 瓦片换算接缝；纯 JVM，零平台依赖）。
 *
 * 为什么收口在这一个类：视口经纬 → 世界像素 → 瓦片号、世界像素 → 经纬反算、缩放档 →
 * 比例尺，三段换算此前在 app 侧没有 Kotlin 入口（坐标换算散在 WebView 的 JS 链路里）；
 * 本类只做度 ↔ 微度归一与结果态映射，投影 / 瓦片整数 y / 地面分辨率一律委托 core 四包，
 * 不在壳层抄第二份墨卡托或网格数学，避免双源口径漂移。
 *
 * 适用条件：经纬度单位为度（Double），缩放档 0..20；时间戳 nowMs 由调用方传入，宿主不读系统时钟。
 */
class MercatorTilePipeline {

    private val projection = MercprojHost()
    private val tileLocator = MerctileHost()
    private val scaleHost = MercscaleHost()

    /**
     * 经纬度（度）+ 缩放档 → 瓦片定位：先墨卡托正算到世界像素，再由瓦片定位宿主定瓦片号
     * 与瓦片内像素；投影高纬退化 / 瓦片边界等态原样透传，非法输入落 [PipelineTileResult.Failed]。
     */
    fun tileAt(latDeg: Double, lngDeg: Double, zoom: Int, nowMs: Long): PipelineTileResult {
        val latMicro = degToMicro(latDeg)
        val lonMicro = degToMicro(lngDeg)
        val forward = projection.forward(MercprojFwdInput(lonMicro, latMicro, zoom, nowMs))
        return when (forward) {
            is MercprojResult.Ready -> locateTile(forward.x, forward.y, zoom, nowMs)
            is MercprojResult.Degraded -> PipelineTileResult.Degraded(
                reasonKey = forward.reasonKey,
                suggestionKey = forward.suggestionKey,
                worldX = forward.x,
                worldY = forward.y,
            )
            is MercprojResult.Empty -> PipelineTileResult.Empty(forward.reasonKey)
            is MercprojResult.Failed -> PipelineTileResult.Failed(forward.code, forward.reasonKey)
        }
    }

    /**
     * 世界像素 + 缩放档 → 经纬度（度）：墨卡托反算回环入口，供屏幕点击 / 瓦片中心回填使用；
     * 像素越界 / 缩放档非法落 [PipelineGeoResult.Failed]。
     */
    fun geoAt(worldX: Long, worldY: Long, zoom: Int, nowMs: Long): PipelineGeoResult {
        val back = projection.back(MercprojBackInput(worldX, worldY, zoom, nowMs))
        return when (back) {
            is MercprojResult.Ready -> PipelineGeoResult.Ready(
                x = back.x,
                y = back.y,
                latDeg = back.latMicro / MICRO_PER_DEG.toDouble(),
                lngDeg = back.lonMicro / MICRO_PER_DEG.toDouble(),
                latMicro = back.latMicro,
                lonMicro = back.lonMicro,
            )
            is MercprojResult.Degraded -> PipelineGeoResult.Degraded(
                reasonKey = back.reasonKey,
                suggestionKey = back.suggestionKey,
                x = back.x,
                y = back.y,
            )
            is MercprojResult.Empty -> PipelineGeoResult.Empty(back.reasonKey)
            is MercprojResult.Failed -> PipelineGeoResult.Failed(back.code, back.reasonKey)
        }
    }

    /** 缩放档 + 屏幕 dpi + 可视宽（px）→ 比例尺结果；委托 MercscaleHost 算地面分辨率与整刻度档。 */
    fun scale(zoom: Int, dpi: Int, viewWidth: Int, nowMs: Long): MercscaleResult =
        scaleHost.calculate(MercscaleInput(zoom, dpi, viewWidth, nowMs))

    /** 世界像素 → 瓦片号 + 瓦片内像素；瓦片边界 / 越界分支由定位宿主裁决，本层不二次判网格。 */
    private fun locateTile(worldX: Long, worldY: Long, zoom: Int, nowMs: Long): PipelineTileResult {
        val located = tileLocator.locate(MerctileInput(worldX, worldY, zoom, nowMs))
        return when (located) {
            is MerctileResult.Ready -> PipelineTileResult.Ready(
                PipelineTile(
                    coord = located.coord,
                    innerPx = located.innerPx,
                    innerPy = located.innerPy,
                    worldX = worldX,
                    worldY = worldY,
                    tileCount = located.tileCount,
                ),
            )
            is MerctileResult.Degraded -> PipelineTileResult.Degraded(
                reasonKey = located.reasonKey,
                suggestionKey = located.suggestionKey,
                worldX = worldX,
                worldY = worldY,
            )
            is MerctileResult.Empty -> PipelineTileResult.Empty(located.reasonKey)
            is MerctileResult.Failed -> PipelineTileResult.Failed(located.code, located.reasonKey)
        }
    }

    /** 度 → 微度整数（1 度 = 1_000_000 微度）；四舍五入到 Long，投影宿主再做越界裁决。 */
    private fun degToMicro(deg: Double): Long = (deg * MICRO_PER_DEG).roundToLong()

    private companion object {
        /** 度与微度换算基数：1 度 = 1_000_000 微度，与 core 投影输入口径一致。 */
        const val MICRO_PER_DEG: Long = 1_000_000L
    }
}

/**
 * 瓦片定位成功载荷：契约瓦片号 [coord]、瓦片内像素 [innerPx] / [innerPy]、所属世界像素与瓦片总数。
 * 纯不可变快照，壳层按它去取图与贴屏，不持缓存 / 句柄。
 */
data class PipelineTile(
    val coord: GlobeTileCoord,
    val innerPx: Int,
    val innerPy: Int,
    val worldX: Long,
    val worldY: Long,
    val tileCount: Int,
)

/** 瓦片定位结果四态：Ready 携带载荷；Degraded 落瓦片缝边界；Empty 坐标未载入；Failed 携带错误码与文案键。 */
sealed interface PipelineTileResult {

    /** 定位成功：瓦片号 + 瓦片内像素 + 世界像素齐备。 */
    data class Ready(val tile: PipelineTile) : PipelineTileResult

    /** 像素压在瓦片缝边界，跨缝渲染需对齐拼缝。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val worldX: Long,
        val worldY: Long,
    ) : PipelineTileResult

    /** 坐标尚未载入；保留给壳层空帧对齐四态契约。 */
    data class Empty(val reasonKey: String) : PipelineTileResult

    /** 非法输入：缩放档越界 / 像素为负 / 瓦片号越界，不夹紧。 */
    data class Failed(val code: Int, val reasonKey: String) : PipelineTileResult
}

/** 经纬反算结果四态：Ready 携带度与微度两套坐标；其余态语义同 [PipelineTileResult]。 */
sealed interface PipelineGeoResult {

    /** 反算成功：世界像素与经纬（度 / 微度）同帧携带。 */
    data class Ready(
        val x: Long,
        val y: Long,
        val latDeg: Double,
        val lngDeg: Double,
        val latMicro: Long,
        val lonMicro: Long,
    ) : PipelineGeoResult

    /** 高纬退化：结果可用但拉伸明显。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val x: Long,
        val y: Long,
    ) : PipelineGeoResult

    /** 坐标尚未载入；保留给壳层空帧对齐四态契约。 */
    data class Empty(val reasonKey: String) : PipelineGeoResult

    /** 非法输入：缩放档越界 / 像素越界，不夹紧。 */
    data class Failed(val code: Int, val reasonKey: String) : PipelineGeoResult
}
