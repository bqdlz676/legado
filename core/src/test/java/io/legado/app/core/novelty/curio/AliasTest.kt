package io.legado.app.core.novelty.curio.alias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AliasRegistry] / [AliasGrouper] / [AliasCluster] 归并规则单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：规范化主键同族归并；主名短名 → 字典序 → 先录入；独存留痕；
 * 重复别称不重复追加；容量超限拒收；时刻由 nowMs 入参；空输入不造簇。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class AliasTestLegacy {

    @Test
    fun `同键两种表面形态并入同一簇`() {
        // 红点：清洗噪声未归并到主键，两条各自独存，簇大小 / 主键断言会红。
        val registry = AliasRegistry()
        registry.add("青铜剑", 1_000L)
        val second = registry.add("青 铜 剑", 1_001L)
        assertEquals(true, second is AliasDecision.Merged)
        val cluster = (second as AliasDecision.Merged).cluster
        assertEquals(2, cluster.size)
        assertEquals("青铜剑", cluster.canonicalKey)
        assertTrue(cluster.aliases.contains("青铜剑"))
        assertTrue(cluster.aliases.contains("青 铜 剑"))
    }

    @Test
    fun `簇主名取短称`() {
        // 红点：主名规则改成取长名或取后录入者，主名断言会红。
        val registry = AliasRegistry()
        registry.add(" 偃 月 刀 ", 2_000L)
        val second = registry.add("偃月刀", 2_001L)
        val cluster = (second as AliasDecision.Merged).cluster
        assertEquals("偃月刀", cluster.primary)
    }

    @Test
    fun `主名同长按字典序平局`() {
        // 红点：平局第二把尺子丢失，主名落到后录入者，断言会红。
        val entries = listOf(
            AliasEntry("乙", "k", 1, 0L),
            AliasEntry("甲", "k", 0, 0L),
        )
        val cluster = AliasGrouper.group(entries).first()
        assertEquals("甲", cluster.primary)
    }

    @Test
    fun `主键不同各自成簇不归并`() {
        // 红点：分组口径过松把近义器物并为一物，快照簇数断言会红。
        val registry = AliasRegistry()
        registry.add("青铜剑", 3_000L)
        registry.add("铁胎弓", 3_001L)
        assertEquals(2, registry.snapshot().size)
    }

    @Test
    fun `首入条目独存并留痕`() {
        // 红点：独存被误判成并入，或留痕缺失，决策态 / trace 断言会红。
        val registry = AliasRegistry()
        val first = registry.add("龙纹镜", 4_000L)
        assertEquals(true, first is AliasDecision.KeptAlone)
        val alone = first as AliasDecision.KeptAlone
        assertEquals(0, alone.entry.sourceOrder)
        assertTrue(alone.trace.isNotEmpty())
    }

    @Test
    fun `空原文拒收且不占登记位`() {
        // 红点：空名被兜底成独存条目，拒收态 / 条数断言会红。
        val registry = AliasRegistry()
        val rejected = registry.add("", 5_000L)
        assertEquals(true, rejected is AliasDecision.Rejected)
        assertEquals(0, registry.size())
    }

    @Test
    fun `重复别称成员不重复追加`() {
        // 红点：重复别称被二次入簇，成员条数膨胀，大小断言会红。
        val registry = AliasRegistry()
        registry.add("青铜剑", 6_000L)
        val again = registry.add("青铜剑", 6_001L)
        assertEquals(true, again is AliasDecision.Merged)
        assertEquals(1, (again as AliasDecision.Merged).cluster.size)
    }

    @Test
    fun `按表面别称反查所属簇`() {
        // 红点：反查未走规范化清洗，同键噪声别称查不到，非空断言会红。
        val registry = AliasRegistry()
        registry.add("青铜剑", 7_000L)
        val found = registry.findByRaw(" 青 铜 剑 ")
        assertNotNull(found)
        assertEquals("青铜剑", found?.canonicalKey)
    }

    @Test
    fun `超登记容量后整版拒收`() {
        // 红点：容量闸被绕过，超限条目仍入库，拒收态 / 条数断言会红。
        val registry = AliasRegistry(maxEntries = 1)
        val first = registry.add("青铜剑", 8_000L)
        val second = registry.add("铁胎弓", 8_001L)
        assertEquals(true, first is AliasDecision.KeptAlone)
        assertEquals(true, second is AliasDecision.Rejected)
        assertEquals(1, registry.size())
    }

    @Test
    fun `登记时刻取调用方入参不读系统钟`() {
        // 红点：条目内部自取系统时钟，入参时刻未透传，notedAt 断言会红。
        val registry = AliasRegistry()
        registry.add("玉琮", 9_999_999_999_999L)
        val cluster = registry.snapshot().first()
        assertEquals(9_999_999_999_999L, cluster.members.first().notedAt)
    }

    @Test
    fun `簇内成员按确定性次序排列`() {
        // 红点：成员次序依赖哈希 / 录入随机态，次序断言会红。
        val entries = listOf(
            AliasEntry("丙丙", "k", 2, 0L),
            AliasEntry("甲", "k", 0, 0L),
            AliasEntry("乙乙", "k", 1, 0L),
        )
        val cluster = AliasGrouper.group(entries).first()
        assertEquals("甲", cluster.members[0].alias)
        assertEquals("乙乙", cluster.members[1].alias)
        assertEquals("丙丙", cluster.members[2].alias)
    }

    @Test
    fun `快照簇次序保持首入次序`() {
        // 红点：快照重排打乱首入次序，快照顺序断言会红。
        val registry = AliasRegistry()
        registry.add("铁胎弓", 10_000L)
        registry.add("青铜剑", 10_001L)
        val snapshot = registry.snapshot()
        assertEquals("铁胎弓", snapshot[0].primary)
        assertEquals("青铜剑", snapshot[1].primary)
    }

    @Test
    fun `拒收回执带回原始坏串与原因`() {
        // 红点：拒收原因丢失或坏串被覆盖，原因 / 原始串断言会红。
        val registry = AliasRegistry()
        val rejected = registry.add("，！？", 11_000L)
        assertEquals(true, rejected is AliasDecision.Rejected)
        assertEquals("，！？", (rejected as AliasDecision.Rejected).raw)
        assertTrue(rejected.reason.isNotEmpty())
    }

    @Test
    fun `空输入分组返空表且未登记别称查不到簇`() {
        // 红点：空输入被造空簇或反查查空指针，空表 / 空值断言会红。
        val clusters = AliasGrouper.group(emptyList())
        assertEquals(0, clusters.size)
        val registry = AliasRegistry()
        assertNull(registry.findByRaw("不存在的器物"))
    }
}
