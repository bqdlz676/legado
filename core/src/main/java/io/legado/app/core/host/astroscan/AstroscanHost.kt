package io.legado.app.core.host.astroscan

/**
 * 星宿定位状态机迁移器（纯 JVM，可单测）。
 *
 * 定位要点（对应派单主题：星宿定位）：
 * - 赤经古度整圆 365，按二十八宿距度分界表顺序落宿；赤经 / 赤纬越界先夹紧再落宿；
 * - 距度内偏移 = 夹紧赤经 - 本宿下界；赤纬 0 记赤道，正记北、负记南；
 * - 任一坐标夹紧即落 Degraded 并计 clampedCount；空输入落 Empty；源缺失落 Failed。
 */
class AstroscanHost {

    /** 当前定位快照（不可变，外部只读）。 */
    var state: ScanState = ScanState(emptyList(), 0, 0)
        private set

    /** 宿主显式状态。 */
    var stage: ScanStage = ScanStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScanMark = ScanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AstroscanStats = AstroscanStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AstroscanEvent): ScanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AstroscanEvent.DataReady -> onDataReady(event.list)
            is AstroscanEvent.DataMissing -> onDataMissing(event.reason)
            AstroscanEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<SkyPoint>) {
        val entries = mutableListOf<ScanEntry>()
        var clamped = 0
        list.forEach { point ->
            val ra = clampInt(point.ra, RA_MIN, RA_MAX)
            val dec = clampInt(point.dec, DEC_MIN, DEC_MAX)
            val raClamped = ra != point.ra
            val decClamped = dec != point.dec
            val mansion = mansionAt(ra)
            val within = ra - mansion.start
            entries.add(
                ScanEntry(
                    source = point,
                    ra = ra,
                    dec = dec,
                    mansionName = mansion.name,
                    withinSpan = within,
                    clamped = raClamped || decClamped,
                    hemisphere = hemisphereOf(dec),
                ),
            )
            if (raClamped || decClamped) {
                clamped += 1
            }
        }
        state = ScanState(entries, entries.size, clamped)
        stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        reason = null
        when {
            entries.isEmpty() -> {
                stage = ScanStage.Empty
                lastMark = ScanMark.PLAIN
            }
            clamped > 0 -> {
                stage = ScanStage.Degraded
                lastMark = ScanMark.DEGRADED
            }
            else -> {
                stage = ScanStage.Ready
                lastMark = ScanMark.PLAIN
            }
        }
    }

    private fun onDataMissing(reason: String) {
        state = ScanState(emptyList(), 0, 0)
        stage = ScanStage.Failed
        this.reason = reason
        lastMark = ScanMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = ScanState(emptyList(), 0, 0)
        stage = ScanStage.Empty
        reason = null
        lastMark = ScanMark.PLAIN
    }

    private fun mansionAt(ra: Int): Mansion {
        for (mansion in MANSIONS) {
            if (ra >= mansion.start && ra < mansion.end) {
                return mansion
            }
        }
        return MANSIONS.last()
    }

    private fun hemisphereOf(dec: Int): String =
        when {
            dec > 0 -> HEMI_NORTH
            dec < 0 -> HEMI_SOUTH
            else -> HEMI_EQUATOR
        }

    private fun clampInt(value: Int, min: Int, max: Int): Int =
        when {
            value < min -> min
            value > max -> max
            else -> value
        }

    companion object {
        /** 赤经古度下界（含）。 */
        const val RA_MIN: Int = 0

        /** 赤经古度上界（含），整圆 365 度记 0..364。 */
        const val RA_MAX: Int = 364

        /** 赤纬下界（含）。 */
        const val DEC_MIN: Int = -90

        /** 赤纬上界（含）。 */
        const val DEC_MAX: Int = 90

        const val HEMI_NORTH: String = "北"
        const val HEMI_SOUTH: String = "南"
        const val HEMI_EQUATOR: String = "赤道"

        /** 二十八宿距度（古度），顺序角宿起，合计 365。 */
        private val SPANS: List<Int> = listOf(
            12, 9, 15, 5, 5, 18, 11, 26, 8, 12, 10, 17, 16, 9,
            16, 12, 14, 11, 16, 2, 9, 33, 4, 15, 7, 18, 18, 17,
        )

        /** 二十八宿名，与 [SPANS] 同位。 */
        private val NAMES: List<String> = listOf(
            "角", "亢", "氐", "房", "心", "尾", "箕", "斗", "牛", "女",
            "虚", "危", "室", "壁", "奎", "娄", "胃", "昴", "毕", "觜",
            "参", "井", "鬼", "柳", "星", "张", "翼", "轸",
        )

        /** 由距度表展开的分界条目，下界按累加距度排布。 */
        val MANSIONS: List<Mansion> = buildList {
            var cursor = 0
            SPANS.forEachIndexed { index, span ->
                val start = cursor
                val end = cursor + span
                add(Mansion(index = index, name = NAMES[index], span = span, start = start, end = end))
                cursor = end
            }
        }
    }
}
