package io.legado.app.core.host.mercblank

/**
 * 空态与非法态诊断宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定优先级：先卡缩放档，再卡纬度，再卡像素；任一非法落 Failed，不夹紧、不回退默认值。
 * 全部为零落 Empty（坐标未载入）；纬度绝对值 ≥ 80 度落 Degraded；其余落 Ready。
 */
class MercblankHost {

    /** 最近一次处置标记；常规 PLAIN，高纬 HIGH_LAT，非法 INVALID，未载入 EMPTY。 */
    var lastMark: MercblankMark = MercblankMark.PLAIN
        private set

    /** 最近一次宿主显式四态；初始 Empty。 */
    var stage: MercblankStage = MercblankStage.Empty
        private set

    /** 诊断入口：按优先级依次判定缩放档 / 纬度 / 像素。 */
    fun diagnose(input: MercblankInput): MercblankResult {
        if (input.zoom < MIN_ZOOM || input.zoom > MAX_ZOOM) {
            return fail(CODE_ZOOM, KEY_ZOOM, SUG_ZOOM, input.nowMs)
        }
        if (input.latMicro < LAT_MIN || input.latMicro > LAT_MAX) {
            return fail(CODE_LAT, KEY_LAT, SUG_LAT, input.nowMs)
        }
        if (input.x < 0 || input.y < 0) {
            return fail(CODE_PIXEL, KEY_PIXEL, SUG_PIXEL, input.nowMs)
        }
        if (input.zoom == 0 && input.latMicro == 0L && input.x == 0L && input.y == 0L) {
            stage = MercblankStage.Empty
            lastMark = MercblankMark.EMPTY
            return MercblankResult.Empty(KEY_NOT_LOADED, SUG_NOT_LOADED, input.nowMs)
        }
        if (absLat(input.latMicro) >= HIGH_LAT_MICRO) {
            stage = MercblankStage.Degraded
            lastMark = MercblankMark.HIGH_LAT
            return MercblankResult.Degraded(KEY_HIGH_LAT, SUG_HIGH_LAT, input.nowMs)
        }
        stage = MercblankStage.Ready
        lastMark = MercblankMark.PLAIN
        return MercblankResult.Ready(KEY_OK_TITLE, KEY_OK_BODY, SUG_NONE, input.nowMs)
    }

    /** 结果对应文案键：Ready 取标题键，其余取 reason 键。 */
    fun reasonOf(result: MercblankResult): String = when (result) {
        is MercblankResult.Ready -> result.titleKey
        is MercblankResult.Degraded -> result.reasonKey
        is MercblankResult.Empty -> result.reasonKey
        is MercblankResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：壳层按此渲染动作按钮。 */
    fun suggestionOf(result: MercblankResult): String = when (result) {
        is MercblankResult.Ready -> result.suggestionKey
        is MercblankResult.Degraded -> result.suggestionKey
        is MercblankResult.Empty -> result.suggestionKey
        is MercblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: MercblankResult): Long = when (result) {
        is MercblankResult.Ready -> result.nowMs
        is MercblankResult.Degraded -> result.nowMs
        is MercblankResult.Empty -> result.nowMs
        is MercblankResult.Failed -> result.nowMs
    }

    /** 空态 / 非法态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: MercblankResult): Boolean = when (result) {
        is MercblankResult.Ready -> false
        is MercblankResult.Degraded -> true
        is MercblankResult.Empty -> true
        is MercblankResult.Failed -> true
    }

    private fun fail(code: Int, reasonKey: String, suggestionKey: String, nowMs: Long): MercblankResult.Failed {
        stage = MercblankStage.Failed
        lastMark = MercblankMark.INVALID
        return MercblankResult.Failed(code, reasonKey, suggestionKey, nowMs)
    }

    private fun absLat(latMicro: Long): Long = if (latMicro < 0L) -latMicro else latMicro

    companion object {
        private const val MIN_ZOOM = 0
        private const val MAX_ZOOM = 20
        private const val LAT_MIN = -85_000_000L
        private const val LAT_MAX = 85_000_000L
        private const val HIGH_LAT_MICRO = 80_000_000L

        const val CODE_ZOOM = 1
        const val CODE_LAT = 2
        const val CODE_PIXEL = 3

        const val KEY_ZOOM = "merc.blank.zoom_out_of_range"
        const val KEY_LAT = "merc.blank.lat_out_of_range"
        const val KEY_PIXEL = "merc.blank.pixel_negative"
        const val KEY_HIGH_LAT = "merc.blank.high_latitude"
        const val KEY_NOT_LOADED = "merc.blank.not_loaded"
        const val KEY_OK_TITLE = "merc.blank.ok_title"
        const val KEY_OK_BODY = "merc.blank.ok_body"

        const val SUG_ZOOM = "merc.blank.sug_pick_zoom"
        const val SUG_LAT = "merc.blank.sug_check_lat"
        const val SUG_PIXEL = "merc.blank.sug_check_pixel"
        const val SUG_HIGH_LAT = "merc.blank.sug_zoom_out"
        const val SUG_NOT_LOADED = "merc.blank.sug_load_map"
        const val SUG_NONE = "merc.blank.sug_none"
    }
}
