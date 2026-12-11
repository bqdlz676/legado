package io.legado.app.help.artifact

import io.legado.app.help.artifact.ArtifactTaxonomy.Companion.resolveByAliasIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D16 名物库十七类分类表纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 对照 `docs/实现-D16-名物库十七类注册.md` §二 F-07 十七类名单与 `docs/清点-N020-十七与十八类全仓.md:226`：
 * 十七类计数与逐字、既有十八类全覆盖映射、空名 / 未知类目 / 别名冲突 / 同名跨类消歧 / 命中 / 未命中、
 * 合并类目拆分、剔出与扩项分支。既有 [ArtifactCategory] 只读引用，本测试不改既有契约。
 */
class ArtifactTaxonomyTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    @Test
    fun `十七类枚举清点为十七项且wire逐字对齐F07名单`() {
        assertEquals(17, ArtifactTaxonomy.entries.size)

        val expected = listOf(
            "人物", "地名", "草木", "鸟兽", "药名", "名剑", "名马", "名寺(古刹)", "名道观",
            "名楼(台阁)", "名琴(乐器)", "名鼎(礼器)", "星宿(天文)", "名酒", "名食",
            "名锦(名瓷/服饰)", "山川风物",
        )
        assertEquals(expected, ArtifactTaxonomy.WIRES)
    }

    @Test
    fun `既有十八类全覆盖映射无静默兜底且分支计数符合归并口径`() {
        // 既有枚举 18 项逐一归属：15 一对一 + 1 拆分 + 1 剔出 + 1 扩项；Unmapped 必须为 0。
        val assignments = ArtifactCategory.entries.map { it.toTaxonomyAssignment() }

        val mapped = assignments.filterIsInstance<CategoryAssignment.Mapped>()
        val split = assignments.filterIsInstance<CategoryAssignment.Split>()
        val outOfScope = assignments.filterIsInstance<CategoryAssignment.OutOfScope>()
        val extension = assignments.filterIsInstance<CategoryAssignment.Extension>()
        val unmapped = assignments.filterIsInstance<CategoryAssignment.Unmapped>()

        assertEquals(18, assignments.size)
        assertEquals(15, mapped.size)
        assertEquals(1, split.size)
        assertEquals(1, outOfScope.size)
        assertEquals(1, extension.size)
        assertTrue("未映射兜底分支不得命中既有类目", unmapped.isEmpty())
    }

    @Test
    fun `空名检索走EmptyName分支不查索引`() {
        assertTrue(ArtifactTaxonomy.lookup("") is TaxonomyLookup.EmptyName)
        assertTrue(ArtifactTaxonomy.lookup("   ") is TaxonomyLookup.EmptyName)
        assertTrue(ArtifactTaxonomy.lookup("\t\n") is TaxonomyLookup.EmptyName)
    }

    @Test
    fun `未知类别名检索走Unknown分支且原始串回读`() {
        val result = ArtifactTaxonomy.lookup("飞天神兽")
        assertInstanceOf(TaxonomyLookup.Unknown::class.java, result)
        assertEquals("飞天神兽", (result as TaxonomyLookup.Unknown).raw)
    }

    @Test
    fun `当前别名库存静态校验通过无跨类重复`() {
        val validation = ArtifactTaxonomy.validateInventory()
        assertInstanceOf(InventoryValidation.Ok::class.java, validation)
    }

    @Test
    fun `人造跨类别名冲突可被冲突检出函数列出双方`() {
        // 负向自测自带正向计数：先确认人造索引里确有一个别名挂两类，再断言冲突被打中。
        val fakeIndex = mapOf(
            "古刹" to listOf(ArtifactTaxonomy.TEMPLE, ArtifactTaxonomy.DAOIST),
            "名酒" to listOf(ArtifactTaxonomy.WINE),
        )
        val conflicts = ArtifactTaxonomy.detectConflicts(fakeIndex)

        assertEquals(1, conflicts.size)
        assertEquals("古刹", conflicts.first().alias)
        assertEquals(listOf(ArtifactTaxonomy.TEMPLE, ArtifactTaxonomy.DAOIST), conflicts.first().categories)
        assertTrue(ArtifactTaxonomy.detectConflicts(emptyMap()).isEmpty())
    }

    @Test
    fun `同名跨类检索走Ambiguous分支列出全部候选不取首条`() {
        val fakeIndex = mapOf(
            "名楼" to listOf(ArtifactTaxonomy.TOWER, ArtifactTaxonomy.TEMPLE),
        )
        val result = resolveByAliasIndex("名楼", fakeIndex)

        assertInstanceOf(TaxonomyLookup.Ambiguous::class.java, result)
        val ambiguous = result as TaxonomyLookup.Ambiguous
        assertEquals("名楼", ambiguous.matchedName)
        assertEquals(
            listOf(ArtifactTaxonomy.TOWER, ArtifactTaxonomy.TEMPLE),
            ambiguous.candidates,
        )
    }

    @Test
    fun `主名逐字命中走PRIMARY_NAME途径`() {
        val byWire = ArtifactTaxonomy.byWire("人物")
        assertEquals(ArtifactTaxonomy.PERSON, byWire)

        val lookup = ArtifactTaxonomy.lookup("山川风物")
        assertInstanceOf(TaxonomyLookup.Hit::class.java, lookup)
        val hit = lookup as TaxonomyLookup.Hit
        assertEquals(ArtifactTaxonomy.LANDSCAPE, hit.taxonomy)
        assertEquals(MatchVia.PRIMARY_NAME, hit.via)
        assertEquals("山川风物", hit.matchedName)
    }

    @Test
    fun `别名命中走ALIAS途径并回读别名串`() {
        val temple = ArtifactTaxonomy.lookup("古刹")
        assertInstanceOf(TaxonomyLookup.Hit::class.java, temple)
        val templeHit = temple as TaxonomyLookup.Hit
        assertEquals(ArtifactTaxonomy.TEMPLE, templeHit.taxonomy)
        assertEquals(MatchVia.ALIAS, templeHit.via)
        assertEquals("古刹", templeHit.matchedName)

        val dish = ArtifactTaxonomy.lookup("名菜")
        assertInstanceOf(TaxonomyLookup.Hit::class.java, dish)
        assertEquals(ArtifactTaxonomy.DISH, (dish as TaxonomyLookup.Hit).taxonomy)
    }

    @Test
    fun `别名未命中仍走Unknown不降级到默认类`() {
        val result = resolveByAliasIndex("不存在的别名", emptyMap())
        assertInstanceOf(TaxonomyLookup.Unknown::class.java, result)
        assertEquals("不存在的别名", (result as TaxonomyLookup.Unknown).raw)
    }

    @Test
    fun `既有合并项名酒名食拆分到两个基线类`() {
        val assignment = ArtifactCategory.FOOD.toTaxonomyAssignment()
        assertInstanceOf(CategoryAssignment.Split::class.java, assignment)
        val split = assignment as CategoryAssignment.Split
        assertEquals(
            listOf(ArtifactTaxonomy.WINE, ArtifactTaxonomy.DISH),
            split.targets,
        )
        assertTrue(split.note.isNotBlank())
    }

    @Test
    fun `典故剔出D16神仙属基线外扩项两者均不一对一归入基线`() {
        val allusion = ArtifactCategory.ALLUSION.toTaxonomyAssignment()
        assertInstanceOf(CategoryAssignment.OutOfScope::class.java, allusion)
        assertTrue((allusion as CategoryAssignment.OutOfScope).reason.isNotBlank())

        val deity = ArtifactCategory.DEITY.toTaxonomyAssignment()
        assertInstanceOf(CategoryAssignment.Extension::class.java, deity)
        assertTrue((deity as CategoryAssignment.Extension).reason.isNotBlank())

        assertFalse(allusion is CategoryAssignment.Mapped)
        assertFalse(deity is CategoryAssignment.Mapped)
    }

    @Test
    fun `注册表登记id与十七类一一对应且无重复`() {
        assertEquals(17, ArtifactTaxonomy.REGISTRY_IDS.size)
        assertEquals(17, ArtifactTaxonomy.REGISTRY_IDS.toSet().size)
        assertEquals(
            ArtifactTaxonomy.entries.map { it.registryId },
            ArtifactTaxonomy.REGISTRY_IDS,
        )
    }
}
