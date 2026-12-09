package io.legado.app.help.bubble

import io.legado.app.help.chrono.Chronology

/**
 * 年号 · 同年多政权对照时间轴（切片-02 §3 年号行「公元年 + 干支 + 同期对照」；
 * §升格段「鲁隐公元年 = 前722年 = 周平王49年 = 郑庄公22年……还能左右切到同一年各诸侯」）。
 *
 * 结构两层：
 *  - [EraTimelineEntry]：同年某政权一行（国名 / 君主称号 / 在位第几年 / 在位起止）；
 *  - [EraTimelineSnapshot]：某公元年的整张对照（公元年 / 干支 / 距今 / 全部行 / 当前聚焦行下标）。
 *
 * 左右切两条轴：
 *  - [EraTimeline.focusNext] / [EraTimeline.focusPrev]：同年诸侯之间循环切换；
 *  - [EraTimeline.adjacent]：年份前后翻一年，聚焦国名在新年份仍在册则保留，否则回退首行。
 *
 * 数据口径：主表走 [Chronology.timelineReport]（C1 时空引擎唯一换算出口，本层不重算公元年 / 干支）；
 * 本文件只在春秋早期补少量公版种子行（《史记·十二诸侯年表》），Chronology 已有行优先，不覆盖。
 * 干支口径锁定：前 722 = 己未；辛酉为前 720（隐公三年），禁止回退契约错值（见
 * [Chronology.yearGanzhi] KDoc 说明）。
 */
data class EraTimelineEntry(
    val state: String,
    val ruler: String,
    val nth: Int,
    val reignStart: Int,
    val reignEnd: Int,
) {
    /** 一行展示，如「周·平王 第49年」；在位年序按阿拉伯数字，与切片-02 原文「周平王49年」口径一致。 */
    val label: String
        get() = "$state·$ruler 第${nth}年"
}

/**
 * 某年对照快照。[focusIndex] 为左右切诸侯时的当前聚焦行；空表时为 0，[focused] 返回 null。
 */
data class EraTimelineSnapshot(
    val year: Int,
    val ganzhi: String,
    val yearsAgo: Int,
    val entries: List<EraTimelineEntry>,
    val focusIndex: Int,
) {
    val focused: EraTimelineEntry? get() = entries.getOrNull(focusIndex)
    val isEmpty: Boolean get() = entries.isEmpty()
}

object EraTimeline {

    /**
     * 春秋早期（前 722 前后）公版种子：Chronology 主表未收的列国君主行。
     * 来源《史记·十二诸侯年表》公版；只补前 8 世纪中叶在位君主，超出此区间不猜。
     */
    private val supplementary: List<Chronology.PrinceRow> = listOf(
        Chronology.PrinceRow("齐", "僖公", -730, -698),
        Chronology.PrinceRow("晋", "鄂侯", -724, -718),
        Chronology.PrinceRow("楚", "武王", -740, -690),
        Chronology.PrinceRow("秦", "文公", -765, -716),
        Chronology.PrinceRow("宋", "穆公", -728, -720),
        Chronology.PrinceRow("卫", "桓公", -734, -719),
        Chronology.PrinceRow("陈", "桓公", -744, -707),
        Chronology.PrinceRow("蔡", "宣侯", -744, -715),
        Chronology.PrinceRow("曹", "桓公", -757, -702),
        Chronology.PrinceRow("燕", "穆侯", -728, -711),
    )

    /** 《春秋》记事次序：周王 → 鲁为本位 → 齐晋楚秦宋卫郑燕吴越，其余附后。 */
    private val STATE_ORDER = listOf(
        "周", "鲁", "齐", "晋", "楚", "秦", "宋", "卫", "郑", "燕", "吴", "越",
        "陈", "蔡", "曹",
    )

    /**
     * 某年对照快照。
     *
     * @param year        公元年（负数为公元前，天文纪年口径）
     * @param focusState 原文本位国（如「鲁」）；命中则聚焦该行，否则聚焦首行
     */
    fun forYear(year: Int, focusState: String? = null): EraTimelineSnapshot {
        val report = Chronology.timelineReport(year)
        val baseRows = report.rows.map { row ->
            EraTimelineEntry(row.state, row.title, row.nth, row.start, row.end)
        }
        val extra = supplementary.mapNotNull { row ->
            val nth = row.nth(year) ?: return@mapNotNull null
            EraTimelineEntry(row.state, row.title, nth, row.start, row.end)
        }
        val merged = (baseRows + extra)
            .distinctBy { it.state }
            .sortedWith(
                compareBy(
                    { STATE_ORDER.indexOf(it.state).takeIf { i -> i >= 0 } ?: STATE_ORDER.size },
                    { it.state },
                ),
            )
        val focus = focusState?.let { s -> merged.indexOfFirst { it.state == s } } ?: -1
        return EraTimelineSnapshot(
            year = year,
            ganzhi = report.ganzhi,
            yearsAgo = report.yearsAgo,
            entries = merged,
            focusIndex = if (focus >= 0) focus else 0,
        )
    }

    /** 同年诸侯右切（循环，首尾相接）；空表原样返回。 */
    fun focusNext(snap: EraTimelineSnapshot): EraTimelineSnapshot {
        if (snap.entries.isEmpty()) return snap
        return snap.copy(focusIndex = (snap.focusIndex + 1) % snap.entries.size)
    }

    /** 同年诸侯左切（循环）；空表原样返回。 */
    fun focusPrev(snap: EraTimelineSnapshot): EraTimelineSnapshot {
        if (snap.entries.isEmpty()) return snap
        val size = snap.entries.size
        return snap.copy(focusIndex = (snap.focusIndex - 1 + size) % size)
    }

    /** 年份前后翻 [delta] 年（半屏 Sheet 左右滑切年份）；聚焦国名在新年份仍在册则保留，否则回退首行。 */
    fun adjacent(snap: EraTimelineSnapshot, delta: Int): EraTimelineSnapshot =
        forYear(snap.year + delta, snap.focused?.state)
}
