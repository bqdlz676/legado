package io.legado.app.contrast

import io.legado.app.contrast.data.SeedParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SeedParsersTest {

    @Test
    fun char_dict_skips_header_and_malformed_lines() {
        val tsv = listOf(
            "# ch\tpy\tmean\tsource\tconfidence",
            "晋\tjìn\t进也，日出万物进。\tchar_dict_cn.tsv\thigh",
            "坏行只有一列",
            "鲁\tlǔ\t鲁，钝词也。\tchar_dict_cn.tsv\thigh",
        ).joinToString("\n")
        val m = SeedParsers.parseCharDict(tsv)
        assertEquals(2, m.size)
        assertNotNull(m["晋"])
        assertEquals("jìn", m["晋"]?.pinyin)
        assertNull(m[""])
    }

    @Test
    fun states_skip_non_numeric_year_rows() {
        val tsv = listOf(
            "# name\tkind\tstart\tend\tcapital\ttoday\tsource\tconfidence",
            "晋\t国\t-1046\t-376\t绛、新田\t今山西一带\t《左传》\thigh",
            "坏行\t国\t不是数字\t-1\t-\t-\t-\thigh",
        ).joinToString("\n")
        val s = SeedParsers.parseStates(tsv)
        assertEquals(1, s.size)
        assertEquals(-1046, s[0].start)
        assertEquals(-376, s[0].end)
        assertEquals("前1046—前376", s[0].spanLabel())
    }

    @Test
    fun eras_parse_all_fields() {
        val tsv = listOf(
            "# label\tstate\truler\tyearBce\tganzhi\tzodiac\tsource\tconfidence",
            "鲁隐公元年\t鲁\t隐公\t722\t己未\t羊\t《春秋》\thigh",
        ).joinToString("\n")
        val e = SeedParsers.parseEras(tsv)
        assertEquals(1, e.size)
        assertEquals(722, e[0].yearBce)
        assertEquals("己未", e[0].ganzhi)
    }
}