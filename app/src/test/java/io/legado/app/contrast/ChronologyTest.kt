package io.legado.app.contrast

import io.legado.app.contrast.data.Chronology
import org.junit.Assert.assertEquals
import org.junit.Test

class ChronologyTest {

    @Test
    fun bce722_is_jiwei_sheep() {
        // 灵魂闭环锚点：鲁隐公元年 = 前722 = 己未（与主仓 calendar/ganzhi_years.tsv 的 -721 行一致）
        assertEquals("己未", Chronology.ganzhiOf(722, true))
        assertEquals("羊", Chronology.zodiacOf(722, true))
        assertEquals(55, Chronology.cycleIndex(722, true))
    }

    @Test
    fun bce630_is_xinmao_rabbit() {
        // 僖公三十年 = 前630 = 辛卯（与 ganzhi_years.tsv 的 -629 行一致）
        assertEquals("辛卯", Chronology.ganzhiOf(630, true))
        assertEquals("兔", Chronology.zodiacOf(630, true))
    }

    @Test
    fun ad4_is_jiazi_and_2026_is_bingwu() {
        assertEquals("甲子", Chronology.ganzhiOf(4, false))
        assertEquals("丙午", Chronology.ganzhiOf(2026, false))
    }

    @Test
    fun signed_entry_matches_bce_entry() {
        assertEquals("己未", Chronology.ganzhiOfSigned(-722))
        assertEquals("甲子", Chronology.ganzhiOfSigned(4))
    }
}