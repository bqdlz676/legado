package io.legado.app.core.chronicle

import io.legado.app.core.a2.chronicle2.EraConverter
import io.legado.app.core.chronicle.RegimeCalendarContract.Contract
import io.legado.app.core.chronicle.RegimeCalendarContract.RegimeResult
import io.legado.app.core.chronicle.ganzhi.GanzhiConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纪年三对照补测（纯 JVM，只用 org.junit，不引 Android / Compose / Room）。
 *
 * 回源两条纯 JVM 内核：
 *  - 干支：[GanzhiConverter] 公元年 → 年干支（锚点公元 4 年甲子，六十甲子循环）；
 *  - 政权 / 诸侯纪元：[Contract.resolveAll] 同年并立政权全部并列，每条带回政权、年号、
 *    在位者（周王 / 诸侯）与年号序年；同名年号按政权键区分不混。
 *
 * 覆盖：给定年份三值对照、年初 / 年末切年边界归属、年份缺失封闭兜底。期望值按真实
 * 注册表条目与干支算术回读，不凭想象写绿。
 */
class CoreChronologyCrosswalkTest {

    private val converter = GanzhiConverter()

    @Test
    fun `year maps to ganzhi and parallel regime eras`() {
        // 红点：干支锚点错位、并立政权被择一漏列、或年次 / 在位者串位，下列断言会红。
        // 221 年：干支辛丑；曹魏黄初二年、蜀汉章武元年并立。
        assertEquals("辛丑", converter.toGanzhi(221).label)

        val outcome = Contract.resolveAll(221)
        assertTrue(outcome is RegimeResult.Contested)
        val contested = outcome as RegimeResult.Contested
        assertEquals(2, contested.eras.size)
        // 并立清单按政权标识字典序收口：shu-han 在 wei-cao 前。
        assertEquals(listOf("shu-han", "wei-cao"), contested.eras.map { it.regime })

        val shu = contested.eras.first { it.regime == "shu-han" }
        assertEquals("蜀汉", shu.regimeLabel)
        assertEquals("章武", shu.era)
        assertEquals("汉昭烈帝 刘备", shu.ruler)
        assertEquals(1, shu.eraYear)

        val wei = contested.eras.first { it.regime == "wei-cao" }
        assertEquals("曹魏", wei.regimeLabel)
        assertEquals("黄初", wei.era)
        assertEquals("魏文帝 曹丕", wei.ruler)
        assertEquals(2, wei.eraYear)
    }

    @Test
    fun `year boundary switches between outside first year and last year`() {
        // 红点：闭区间被算成开区间、元年偏移取错、或边界年错配邻政权，年次 / 跨度断言会红。
        // 曹魏黄初 220–226：219 年越出在册跨度；220 元年序年 1；226 末年序年 7；227 越出。
        val before = Contract.resolve(219, "wei-cao")
        assertTrue(before is RegimeResult.Outside)
        assertEquals(220, (before as RegimeResult.Outside).span.lower)
        assertEquals(260, before.span.upper)

        val first = Contract.resolve(220, "wei-cao")
        assertTrue(first is RegimeResult.Resolved)
        assertEquals(1, (first as RegimeResult.Resolved).era.eraYear)

        val last = Contract.resolve(226, "wei-cao")
        assertTrue(last is RegimeResult.Resolved)
        assertEquals(7, (last as RegimeResult.Resolved).era.eraYear)

        val after = Contract.resolve(227, "wei-cao")
        assertTrue(after is RegimeResult.Outside)

        // 干支随自然年切换：相邻年干支不同；220 庚子、221 辛丑、226 丙午、227 丁未。
        assertEquals("庚子", converter.toGanzhi(220).label)
        assertEquals("辛丑", converter.toGanzhi(221).label)
        assertEquals("丙午", converter.toGanzhi(226).label)
        assertEquals("丁未", converter.toGanzhi(227).label)
        assertTrue(converter.toGanzhi(220).label != converter.toGanzhi(221).label)
        assertTrue(converter.toGanzhi(226).label != converter.toGanzhi(227).label)
    }

    @Test
    fun `missing year falls back to sealed insufficient state without crash`() {
        // 红点：非法年份 / 未登记政权被猜成默认纪年，或返 null 兜底，类型断言会红。
        val nonPositive = Contract.resolveAll(0)
        assertTrue(nonPositive is RegimeResult.InsufficientData)
        assertTrue((nonPositive as RegimeResult.InsufficientData).reason.isNotBlank())

        val beforeChrist = Contract.resolveAll(-5)
        assertTrue(beforeChrist is RegimeResult.InsufficientData)

        val unknownRegime = Contract.resolve(221, "no-such-regime")
        assertTrue(unknownRegime is RegimeResult.InsufficientData)

        val blankRegime = Contract.resolve(221, "")
        assertTrue(blankRegime is RegimeResult.InsufficientData)

        // 纪年换算层：年份缺失（null）走未知态返 null，不抛异常、不填 0 冒充。
        assertNull(EraConverter.ganZhi(null))
        assertEquals("辛丑", EraConverter.ganZhi(221)?.label)
    }
}
