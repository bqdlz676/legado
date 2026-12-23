package io.legado.app.core.host.mercproj

/**
 * 墨卡托投影正反算宿主（纯 JVM，全程整数，禁 Double / Float / 小数字面量）。
 *
 * 投影口径（Web Mercator，EPSG:3857）：
 * - 世界宽 worldWidth = 256 << zoom，世界高同宽；赤道像素纵坐标 = worldWidth / 2；
 * - 经度正算：x = (lonMicro + 180_000_000) * worldWidth / 360_000_000；
 * - 纬度方向采用查表法：0..85 度按 0.5 度步长预生成 171 个 Q20 定点 y 值（相对赤道，
 *   zoom 0 基准像素的 2^20 倍），表内线性插值；反算为同表逆插值；
 * - 经纬超界、像素越界、缩放档非法一律落 Failed，不做夹紧；高纬（≥80 度）落 Degraded。
 *
 * 溢出口径：正算经度乘积最大 360_000_000 × (256 << 20) ≈ 9.66e16，小于 Long 上限；
 * 反算经度同量级，均在 Long 安全域内。除法前先判缩放档与世界宽非零。
 */
class MercprojHost {

    /** 最近一次处置标记；常规 PLAIN，高纬 HIGH_LAT，非法 INVALID。 */
    var lastMark: MercprojMark = MercprojMark.PLAIN
        private set

    /** 最近一次宿主显式四态；初始 Empty。 */
    var stage: MercprojStage = MercprojStage.Empty
        private set

    /** 正算：微度经纬 + 缩放档 → 世界像素 x / y。 */
    fun forward(input: MercprojFwdInput): MercprojResult {
        if (input.zoom < MIN_ZOOM || input.zoom > MAX_ZOOM) {
            return fail(CODE_ZOOM, KEY_ZOOM, SUG_ZOOM, input.nowMs)
        }
        if (input.lonMicro < LON_MIN || input.lonMicro > LON_MAX) {
            return fail(CODE_LON, KEY_LON, SUG_LON, input.nowMs)
        }
        if (input.latMicro < LAT_MIN || input.latMicro > LAT_MAX) {
            return fail(CODE_LAT, KEY_LAT, SUG_LAT, input.nowMs)
        }
        val world = worldWidth(input.zoom)
        val x = (input.lonMicro + LON_OFFSET) * world / LON_DIVISOR
        val relPx = relPixelFromLat(input.latMicro, input.zoom)
        val y = world / 2 - relPx
        return if (absLat(input.latMicro) >= HIGH_LAT_MICRO) {
            stage = MercprojStage.Degraded
            lastMark = MercprojMark.HIGH_LAT
            MercprojResult.Degraded(
                x = x,
                y = y,
                lonMicro = input.lonMicro,
                latMicro = input.latMicro,
                reasonKey = KEY_HIGH_LAT,
                suggestionKey = SUG_HIGH_LAT,
                nowMs = input.nowMs,
            )
        } else {
            stage = MercprojStage.Ready
            lastMark = MercprojMark.PLAIN
            MercprojResult.Ready(
                x = x,
                y = y,
                lonMicro = input.lonMicro,
                latMicro = input.latMicro,
                nowMs = input.nowMs,
            )
        }
    }

    /** 反算：世界像素 x / y + 缩放档 → 微度经纬。 */
    fun back(input: MercprojBackInput): MercprojResult {
        if (input.zoom < MIN_ZOOM || input.zoom > MAX_ZOOM) {
            return fail(CODE_ZOOM, KEY_ZOOM, SUG_ZOOM, input.nowMs)
        }
        val world = worldWidth(input.zoom)
        if (input.x < 0 || input.x > world || input.y < 0 || input.y > world) {
            return fail(CODE_PIXEL, KEY_PIXEL, SUG_PIXEL, input.nowMs)
        }
        val lonMicro = input.x * LON_DIVISOR / world - LON_OFFSET
        val rel = world / 2 - input.y
        val latMicro = latMicroFromRel(rel, input.zoom)
        stage = MercprojStage.Ready
        lastMark = MercprojMark.PLAIN
        return MercprojResult.Ready(
            x = input.x,
            y = input.y,
            lonMicro = lonMicro,
            latMicro = latMicro,
            nowMs = input.nowMs,
        )
    }

    /** 结果对应文案键：Ready 取标题键，其余取 reason 键。 */
    fun reasonOf(result: MercprojResult): String = when (result) {
        is MercprojResult.Ready -> KEY_OK_TITLE
        is MercprojResult.Degraded -> result.reasonKey
        is MercprojResult.Empty -> result.reasonKey
        is MercprojResult.Failed -> result.reasonKey
    }

    /** 结果对应建议键：壳层按此渲染动作按钮。 */
    fun suggestionOf(result: MercprojResult): String = when (result) {
        is MercprojResult.Ready -> SUG_NONE
        is MercprojResult.Degraded -> result.suggestionKey
        is MercprojResult.Empty -> result.suggestionKey
        is MercprojResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: MercprojResult): Long = when (result) {
        is MercprojResult.Ready -> result.nowMs
        is MercprojResult.Degraded -> result.nowMs
        is MercprojResult.Empty -> result.nowMs
        is MercprojResult.Failed -> result.nowMs
    }

    private fun fail(code: Int, reasonKey: String, suggestionKey: String, nowMs: Long): MercprojResult.Failed {
        stage = MercprojStage.Failed
        lastMark = MercprojMark.INVALID
        return MercprojResult.Failed(code, reasonKey, suggestionKey, nowMs)
    }

    private fun worldWidth(zoom: Int): Long = BASE_TILE_PX.toLong() shl zoom

    private fun absLat(latMicro: Long): Long = if (latMicro < 0) -latMicro else latMicro

    /** 纬度微度 → 相对赤道的像素偏移（北向为正），查表线性插值后按缩放档移位。 */
    private fun relPixelFromLat(latMicro: Long, zoom: Int): Long {
        val micro = absLat(latMicro)
        val stepMicro = STEP_DEG_MICRO
        val i = ((micro / stepMicro)).toInt().coerceAtMost(TABLE_SIZE - 2)
        val fracMicro = micro - i * stepMicro
        val t0 = LAT_TABLE[i]
        val t1 = LAT_TABLE[i + 1]
        val q = t0 + (t1 - t0) * fracMicro / stepMicro
        val rel = ((q shl zoom) + HALF) shr Q20
        return if (latMicro < 0) -rel else rel
    }

    /** 相对赤道的像素偏移 → 纬度微度，同表逆插值；符号在末尾统一回填。 */
    private fun latMicroFromRel(rel: Long, zoom: Int): Long {
        val q = (if (rel < 0) -rel else rel) shl Q20 shr zoom
        val signed = if (rel < 0) -1L else 1L
        if (q <= 0L) return 0L
        if (q >= LAT_TABLE[TABLE_SIZE - 1]) return signed * LAT_MAX
        var i = 0
        while (i < TABLE_SIZE - 2 && LAT_TABLE[i + 1] < q) {
            i += 1
        }
        val t0 = LAT_TABLE[i]
        val t1 = LAT_TABLE[i + 1]
        val fracMicro = if (t1 == t0) 0L else (q - t0) * STEP_DEG_MICRO / (t1 - t0)
        val latMicro = i * STEP_DEG_MICRO + fracMicro
        return signed * latMicro
    }

    companion object {
        private const val MIN_ZOOM = 0
        private const val MAX_ZOOM = 20
        private const val BASE_TILE_PX = 256
        private const val LON_OFFSET = 180_000_000L
        private const val LON_DIVISOR = 360_000_000L
        private const val LON_MIN = -180_000_000L
        private const val LON_MAX = 180_000_000L
        private const val LAT_MIN = -85_000_000L
        private const val LAT_MAX = 85_000_000L
        private const val HIGH_LAT_MICRO = 80_000_000L
        private const val STEP_DEG_MICRO = 500_000L
        private const val Q20 = 20
        private const val HALF = 1 shl 19
        private const val TABLE_SIZE = 171

        const val CODE_ZOOM = 1
        const val CODE_LON = 2
        const val CODE_LAT = 3
        const val CODE_PIXEL = 4

        const val KEY_ZOOM = "merc.proj.zoom_out_of_range"
        const val KEY_LON = "merc.proj.lon_out_of_range"
        const val KEY_LAT = "merc.proj.lat_out_of_range"
        const val KEY_PIXEL = "merc.proj.pixel_out_of_range"
        const val KEY_HIGH_LAT = "merc.proj.high_latitude"
        const val KEY_OK_TITLE = "merc.proj.ok_title"
        const val KEY_OK_BODY = "merc.proj.ok_body"

        const val SUG_ZOOM = "merc.proj.sug_pick_zoom"
        const val SUG_LON = "merc.proj.sug_check_lon"
        const val SUG_LAT = "merc.proj.sug_check_lat"
        const val SUG_PIXEL = "merc.proj.sug_check_pixel"
        const val SUG_HIGH_LAT = "merc.proj.sug_zoom_out"
        const val SUG_NONE = "merc.proj.sug_none"

        /** 171 档查表：纬度 0..85 度、0.5 度步长；Q20 定点，zoom 0 基准相对赤道像素。 */
        private val LAT_TABLE = longArrayOf(
            0L, 186416L, 372846L, 559304L, 745806L, 932363L, 1118992L, 1305707L, 1492521L, 1679449L, 1866506L, 2053705L,
            2241062L, 2428591L, 2616306L, 2804222L, 2992355L, 3180718L, 3369328L, 3558198L, 3747344L, 3936781L, 4126525L, 4316592L,
            4506996L, 4697753L, 4888880L, 5080392L, 5272306L, 5464638L, 5657405L, 5850623L, 6044309L, 6238481L, 6433154L, 6628349L,
            6824080L, 7020368L, 7217230L, 7414684L, 7612749L, 7811444L, 8010789L, 8210803L, 8411505L, 8612916L, 8815057L, 9017948L,
            9221610L, 9426065L, 9631335L, 9837442L, 10044408L, 10252258L, 10461013L, 10670699L, 10881340L, 11092960L, 11305586L, 11519242L,
            11733956L, 11949755L, 12166666L, 12384717L, 12603937L, 12824357L, 13046004L, 13268912L, 13493111L, 13718634L, 13945513L, 14173783L,
            14403478L, 14634634L, 14867288L, 15101477L, 15337239L, 15574615L, 15813644L, 16054368L, 16296830L, 16541074L, 16787145L, 17035090L,
            17284957L, 17536795L, 17790655L, 18046589L, 18304652L, 18564899L, 18827387L, 19092176L, 19359327L, 19628903L, 19900969L, 20175594L,
            20452847L, 20732800L, 21015528L, 21301109L, 21589623L, 21881153L, 22175786L, 22473612L, 22774723L, 23079216L, 23387192L, 23698756L,
            24014016L, 24333086L, 24656083L, 24983132L, 25314359L, 25649901L, 25989896L, 26334490L, 26683838L, 27038099L, 27397442L, 27762042L,
            28132084L, 28507762L, 28889280L, 29276853L, 29670706L, 30071076L, 30478216L, 30892389L, 31313876L, 31742973L, 32179994L, 32625271L,
            33079158L, 33542030L, 34014287L, 34496355L, 34988688L, 35491772L, 36006127L, 36532311L, 37070923L, 37622607L, 38188058L, 38768025L,
            39363321L, 39974824L, 40603493L, 41250369L, 41916590L, 42603404L, 43312179L, 44044424L, 44801808L, 45586179L, 46399596L, 47244359L,
            48123053L, 49038590L, 49994270L, 50993857L, 52041663L, 53142665L, 54302648L, 55528391L, 56827903L, 58210748L, 59688473L, 61275190L,
            62988409L, 64850217L, 66889027L,
        )
    }
}
