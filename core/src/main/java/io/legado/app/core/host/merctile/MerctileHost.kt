package io.legado.app.core.host.merctile

import io.legado.app.core.globe.GlobeTileContract
import io.legado.app.core.globe.GlobeTileCoord
import io.legado.app.core.globe.TileContractResult

/**
 * 瓦片与像素定位宿主（纯 JVM，全程整数，禁 Double / Float / 小数字面量）。
 *
 * 定位口径：
 * - 瓦片号 tx = px / 256，ty = py / 256；瓦片内像素 innerPx = px % 256，innerPy = py % 256；
 * - 瓦片总数 = 1 << z，层级合法性与列行数先交 [GlobeTileContract.tileCount] 判定，
 *   越界结果映射回本包 Failed；瓦片号结构直接复用既有 [GlobeTileCoord]；
 * - 像素为负、瓦片号 ≥ 瓦片总数落 Failed，不夹紧；像素压在瓦片边界落 Degraded。
 *
 * 复用边界：本包不重建 XYZ 编号体系、不另立行列定义；球面投影 / 大圆 / 背面剔除归
 * GlobeProjection，瓦片 LOD 调度归 TileLodContract，本包一概不碰。
 */
class MerctileHost {

    /** 最近一次处置标记；常规 PLAIN，边界 BOUNDARY，非法 INVALID。 */
    var lastMark: MerctileMark = MerctileMark.PLAIN
        private set

    /** 最近一次宿主显式四态；初始 Empty。 */
    var stage: MerctileStage = MerctileStage.Empty
        private set

    /** 世界像素 → 瓦片号 + 瓦片内像素。 */
    fun locate(input: MerctileInput): MerctileResult {
        val countOut = GlobeTileContract.tileCount(input.z)
        if (countOut is TileContractResult.OutOfRange) {
            return fail(CODE_ZOOM, KEY_ZOOM, SUG_ZOOM, input.nowMs)
        }
        val tileCount = (countOut as TileContractResult.Resolved).value
        if (input.px < 0 || input.py < 0) {
            return fail(CODE_PIXEL, KEY_PIXEL, SUG_PIXEL, input.nowMs)
        }
        val tx = (input.px / GlobeTileContract.DEFAULT_TILE_PX).toInt()
        val ty = (input.py / GlobeTileContract.DEFAULT_TILE_PX).toInt()
        if (tx >= tileCount || ty >= tileCount) {
            return fail(CODE_TILE, KEY_TILE, SUG_TILE, input.nowMs)
        }
        val innerPx = (input.px % GlobeTileContract.DEFAULT_TILE_PX).toInt()
        val innerPy = (input.py % GlobeTileContract.DEFAULT_TILE_PX).toInt()
        val coord = GlobeTileCoord(input.z, tx, ty)
        return if (innerPx == 0 || innerPy == 0) {
            stage = MerctileStage.Degraded
            lastMark = MerctileMark.BOUNDARY
            MerctileResult.Degraded(KEY_BOUNDARY, SUG_BOUNDARY, input.nowMs)
        } else {
            stage = MerctileStage.Ready
            lastMark = MerctileMark.PLAIN
            MerctileResult.Ready(coord, innerPx, innerPy, tileCount, input.nowMs)
        }
    }

    /** 结果对应文案键：Ready 取标题键，其余取 reason 键。 */
    fun reasonOf(result: MerctileResult): String = when (result) {
        is MerctileResult.Ready -> KEY_OK_TITLE
        is MerctileResult.Degraded -> result.reasonKey
        is MerctileResult.Empty -> result.reasonKey
        is MerctileResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：壳层按此渲染动作按钮。 */
    fun suggestionOf(result: MerctileResult): String = when (result) {
        is MerctileResult.Ready -> SUG_NONE
        is MerctileResult.Degraded -> result.suggestionKey
        is MerctileResult.Empty -> result.suggestionKey
        is MerctileResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: MerctileResult): Long = when (result) {
        is MerctileResult.Ready -> result.nowMs
        is MerctileResult.Degraded -> result.nowMs
        is MerctileResult.Empty -> result.nowMs
        is MerctileResult.Failed -> result.nowMs
    }

    private fun fail(code: Int, reasonKey: String, suggestionKey: String, nowMs: Long): MerctileResult.Failed {
        stage = MerctileStage.Failed
        lastMark = MerctileMark.INVALID
        return MerctileResult.Failed(code, reasonKey, suggestionKey, nowMs)
    }

    companion object {
        const val CODE_ZOOM = 1
        const val CODE_PIXEL = 2
        const val CODE_TILE = 3

        const val KEY_ZOOM = "merc.tile.zoom_out_of_range"
        const val KEY_PIXEL = "merc.tile.pixel_negative"
        const val KEY_TILE = "merc.tile.tile_out_of_range"
        const val KEY_BOUNDARY = "merc.tile.tile_boundary"
        const val KEY_OK_TITLE = "merc.tile.ok_title"
        const val KEY_OK_BODY = "merc.tile.ok_body"

        const val SUG_ZOOM = "merc.tile.sug_pick_zoom"
        const val SUG_PIXEL = "merc.tile.sug_check_pixel"
        const val SUG_TILE = "merc.tile.sug_check_tile"
        const val SUG_BOUNDARY = "merc.tile.sug_align_seam"
        const val SUG_NONE = "merc.tile.sug_none"
    }
}
