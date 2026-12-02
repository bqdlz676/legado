package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.DeitySeedContract.DeityGroup
import io.legado.app.core.chronicle.DeitySeedContract.DeityLookupResult
import io.legado.app.core.chronicle.DeitySeedContract.DeitySystem
import io.legado.app.core.chronicle.DeitySeedContract.GroupQueryResult
import io.legado.app.core.chronicle.DeitySeedContract.LicenseMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DeitySeedContract] 46 条神仙种子索引与消歧裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源切片-27 §8.4（A 27 / B 12 / C 4 / D 3）、§8.3 字段、§8.5 许可纪律、
 * §8.6 消歧口径、冲突 8 单字不命中；每条用例标注「改坏哪条生产规则会让它红」。
 */
class DeitySeedIndexTest {

    // ---------- 条数与分组 ----------

    @Test
    fun `种子总数为四十六条`() {
        // 红点：表内条目增删漂移，总数不再等于 46，断言会红。
        assertEquals(46, DeitySeedIndex.all().size)
    }

    @Test
    fun `A组国家祀典二十七条`() {
        // 红点：A 组条目误划入别组，计数偏离 27，断言会红。
        val resolved = DeitySeedIndex.byGroup("A") as GroupQueryResult.Resolved
        assertEquals(27, resolved.entries.size)
        assertEquals(DeityGroup.A, resolved.group)
    }

    @Test
    fun `B组上古神话十二条`() {
        val resolved = DeitySeedIndex.byGroup("B") as GroupQueryResult.Resolved
        assertEquals(12, resolved.entries.size)
        assertEquals(DeityGroup.B, resolved.group)
    }

    @Test
    fun `C组道教骨架四条`() {
        val resolved = DeitySeedIndex.byGroup("C") as GroupQueryResult.Resolved
        assertEquals(4, resolved.entries.size)
        assertEquals(DeityGroup.C, resolved.group)
    }

    @Test
    fun `D组民间骨架三条`() {
        val resolved = DeitySeedIndex.byGroup("D") as GroupQueryResult.Resolved
        assertEquals(3, resolved.entries.size)
        assertEquals(DeityGroup.D, resolved.group)
    }

    @Test
    fun `四分组计数之和为四十六`() {
        // 红点：跨组条目重复登记或漏登，分组和不等于总数，断言会红。
        val sum = DeityGroup.entries.sumOf { group ->
            (DeitySeedIndex.byGroup(group.code) as GroupQueryResult.Resolved).entries.size
        }
        assertEquals(46, sum)
    }

    @Test
    fun `按体系国家祀典二十七条`() {
        assertEquals(27, DeitySeedIndex.bySystem(DeitySystem.STATE_CULT).size)
    }

    @Test
    fun `按体系上古神话十二条`() {
        assertEquals(12, DeitySeedIndex.bySystem(DeitySystem.MYTH).size)
    }

    @Test
    fun `按体系道教四条民间三条`() {
        assertEquals(4, DeitySeedIndex.bySystem(DeitySystem.TAOIST).size)
        assertEquals(3, DeitySeedIndex.bySystem(DeitySystem.FOLK).size)
    }

    // ---------- 名称 / 别名 / 职司 / 体系命中 ----------

    @Test
    fun `正名命中祀典日神`() {
        val hit = DeitySeedIndex.lookup("日神") as DeityLookupResult.Hit
        assertEquals("deity-02", hit.entry.id)
        assertEquals(DeitySystem.STATE_CULT, hit.entry.system)
        assertEquals("sun.ritual", hit.entry.duty)
    }

    @Test
    fun `别名命中屏翳`() {
        // 红点：别名表漏登，雨师只能按正名命中，别名查询落空，断言会红。
        val hit = DeitySeedIndex.lookup("屏翳") as DeityLookupResult.Hit
        assertEquals("deity-07", hit.entry.id)
    }

    @Test
    fun `别名命中太皞异写`() {
        val hit = DeitySeedIndex.lookup("太皞") as DeityLookupResult.Hit
        assertEquals("deity-18", hit.entry.id)
    }

    @Test
    fun `每条职司键非空`() {
        // 红点：某条职司被静默填空串，完整性清单漏掉它，断言会红。
        val blank = DeitySeedIndex.all().filter { it.duty.isBlank() }
        assertTrue(blank.isEmpty())
        assertTrue(DeitySeedIndex.integrityReport().missingDuty.isEmpty())
    }

    @Test
    fun `公有领域三十九待核七条`() {
        // 红点：C/D 骨架误标公有领域，或许可标记漏登，计数偏离 39 / 7，断言会红。
        val all = DeitySeedIndex.all()
        assertEquals(39, all.count { it.license == LicenseMark.PUBLIC_DOMAIN })
        assertEquals(7, all.count { it.license == LicenseMark.TO_VERIFY })
        assertTrue(DeitySeedIndex.integrityReport().missingLicense.isEmpty())
    }

    // ---------- 消歧裁决 ----------

    @Test
    fun `后土同名歧义落歧义候选`() {
        // 红点：两条后土被合并成一条，或歧义退化成单命中，断言会红。
        val ambiguous = DeitySeedIndex.lookup("后土") as DeityLookupResult.Ambiguous
        assertEquals(listOf("deity-08", "deity-25"), ambiguous.candidates.map { it.id })
        assertEquals("same_name_multi_deity", ambiguous.reason)
    }

    @Test
    fun `土地民间神与社神分立消歧`() {
        val hit = DeitySeedIndex.lookup("土地") as DeityLookupResult.Hit
        assertEquals("deity-45", hit.entry.id)
        assertNotNull(hit.entry.disambiguation)
    }

    @Test
    fun `东君楚辞日神不与祀典日神合并`() {
        val hit = DeitySeedIndex.lookup("东君") as DeityLookupResult.Hit
        assertEquals("deity-34", hit.entry.id)
        assertTrue(hit.entry.relatedIds.contains("deity-02"))
    }

    @Test
    fun `句芒从属大皞`() {
        val entry = DeitySeedIndex.all().first { it.id == "deity-23" }
        assertEquals("deity-18", entry.parentId)
    }

    // ---------- 边界：未命中与非法入参 ----------

    @Test
    fun `空名未命中`() {
        val miss = DeitySeedIndex.lookup("") as DeityLookupResult.Miss
        assertEquals("empty", miss.reason)
    }

    @Test
    fun `纯标点未命中`() {
        val miss = DeitySeedIndex.lookup("，。：") as DeityLookupResult.Miss
        assertEquals("punctuation", miss.reason)
    }

    @Test
    fun `超长名未命中`() {
        // 红点：超长守卫缺失，65 字串进入匹配门，断言会红。
        val miss = DeitySeedIndex.lookup("神".repeat(65)) as DeityLookupResult.Miss
        assertEquals("too_long", miss.reason)
    }

    @Test
    fun `单字帝与神不命中`() {
        // 红点：沿冲突 8 口径，单字高频字进命中门，断言会红。
        assertEquals("single_char", (DeitySeedIndex.lookup("帝") as DeityLookupResult.Miss).reason)
        assertEquals("single_char", (DeitySeedIndex.lookup("神") as DeityLookupResult.Miss).reason)
    }

    @Test
    fun `查无此神未命中`() {
        val miss = DeitySeedIndex.lookup("不存在之神") as DeityLookupResult.Miss
        assertEquals("not_found", miss.reason)
    }

    @Test
    fun `非法分组字母落未知分组`() {
        val unknown = DeitySeedIndex.byGroup("E") as GroupQueryResult.UnknownGroup
        assertEquals("E", unknown.code)
    }

    // ---------- 确定性 / 完整性 / 占位 ----------

    @Test
    fun `全量清单按声明序稳定`() {
        // 红点：输出序受哈希遍历影响，id 不再升序，断言会红。
        val ids = DeitySeedIndex.all().map { it.id }
        assertEquals(ids, ids.sorted())
    }

    @Test
    fun `一万次查询同输入同输出`() {
        // 红点：查询夹带随机源或可变序，重复查询结果漂移，断言会红。
        val first = DeitySeedIndex.lookup("湘君")
        repeat(10_000) {
            assertEquals(first, DeitySeedIndex.lookup("湘君"))
        }
    }

    @Test
    fun `完整性自检干净无重复`() {
        val report = DeitySeedIndex.integrityReport()
        assertEquals(46, report.total)
        assertTrue(report.clean)
        assertTrue(report.duplicateNameGroup.isEmpty())
    }

    @Test
    fun `wire类别占位恒为待拍板`() {
        // 红点：未过闸门 G3 前擅自定 wire 终名，占位被替换，断言会红。
        assertTrue(DeitySeedIndex.all().all {
            it.wireCategory == DeitySeedContract.WIRE_CATEGORY_PENDING
        })
    }

    @Test
    fun `CD骨架无库内锚点AB可回源`() {
        val all = DeitySeedIndex.all()
        assertTrue(all.filter { it.group == DeityGroup.C || it.group == DeityGroup.D }
            .all { it.sourceAnchor == null })
        assertTrue(all.filter { it.group == DeityGroup.A || it.group == DeityGroup.B }
            .all { !it.sourceAnchor.isNullOrBlank() })
    }

    @Test
    fun `禁入台账态一期不使用`() {
        assertFalse(DeitySeedIndex.all().any { it.license == LicenseMark.BANNED })
    }
}
