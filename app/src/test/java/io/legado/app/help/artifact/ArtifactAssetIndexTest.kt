package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W19 名物资产索引纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖：三类齐备 Found；缺图 / 缺词条 / 缺出处三类 Partial 缺类清单；条目不存在 UnknownEntry；
 * 类目未收录 InsufficientData；多来源去重；来源冲突全部保留；空名；显式无资产 NoAsset；
 * 空列表未标注不冒充无资产；别名命中回读正名；字段残缺 InsufficientData。
 * 既有 W08 taxonomy 只读引用，本测试不改既有契约。
 */
class ArtifactAssetIndexTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun record(
        name: String,
        kind: ArtifactAssetKind,
        source: String,
        ref: String,
    ) = ArtifactAssetRecord(entryName = name, kind = kind, source = source, ref = ref)

    private fun entry(
        name: String,
        assets: List<ArtifactAssetRecord>,
        aliases: List<String> = emptyList(),
        noAssetReason: String? = null,
    ) = ArtifactAssetEntry(
        entryName = name,
        aliases = aliases,
        assets = assets,
        noAssetReason = noAssetReason,
    )

    private fun snapshot(
        vararg pairs: Pair<ArtifactTaxonomy, Map<String, ArtifactAssetEntry>>,
    ) = ArtifactAssetSnapshot(entries = mapOf(*pairs))

    @Test
    fun `三类资产齐备走Found且三件套计数与正名回读`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.IMAGE, "故宫藏画", "libai-01"),
            record("李白", ArtifactAssetKind.ARTICLE, "ctext", "史记·李白传"),
            record("李白", ArtifactAssetKind.SOURCE, "《史记》", "卷一百三十"),
            record("李白", ArtifactAssetKind.SOURCE, "《新唐书》", "卷二百二"),
        )
        val snap = snapshot(ArtifactTaxonomy.PERSON to mapOf("李白" to entry("李白", assets)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "李白")

        assertInstanceOf(ArtifactAssetLookup.Found::class.java, result)
        val bundle = (result as ArtifactAssetLookup.Found).bundle
        assertEquals("李白", bundle.entryName)
        assertEquals(1, bundle.images.size)
        assertEquals(1, bundle.articles.size)
        assertEquals(2, bundle.sources.size)
    }

    @Test
    fun `缺图走Partial且missing只列图词条与出处保留`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.ARTICLE, "ctext", "史记·李白传"),
            record("李白", ArtifactAssetKind.SOURCE, "《史记》", "卷一百三十"),
        )
        val snap = snapshot(ArtifactTaxonomy.PERSON to mapOf("李白" to entry("李白", assets)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "李白")

        assertInstanceOf(ArtifactAssetLookup.Partial::class.java, result)
        val partial = result as ArtifactAssetLookup.Partial
        assertEquals(listOf(ArtifactAssetKind.IMAGE), partial.missing)
        assertTrue(partial.bundle.articles.isNotEmpty())
        assertTrue(partial.bundle.sources.isNotEmpty())
        assertTrue(partial.bundle.images.isEmpty())
    }

    @Test
    fun `缺词条走Partial且missing只列词条`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.IMAGE, "故宫藏画", "libai-01"),
            record("李白", ArtifactAssetKind.SOURCE, "《史记》", "卷一百三十"),
        )
        val snap = snapshot(ArtifactTaxonomy.PERSON to mapOf("李白" to entry("李白", assets)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "李白")

        assertInstanceOf(ArtifactAssetLookup.Partial::class.java, result)
        val partial = result as ArtifactAssetLookup.Partial
        assertEquals(listOf(ArtifactAssetKind.ARTICLE), partial.missing)
        assertTrue(partial.bundle.images.isNotEmpty())
        assertTrue(partial.bundle.sources.isNotEmpty())
    }

    @Test
    fun `缺出处走Partial且missing只列出处`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.IMAGE, "故宫藏画", "libai-01"),
            record("李白", ArtifactAssetKind.ARTICLE, "ctext", "史记·李白传"),
        )
        val snap = snapshot(ArtifactTaxonomy.PERSON to mapOf("李白" to entry("李白", assets)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "李白")

        assertInstanceOf(ArtifactAssetLookup.Partial::class.java, result)
        val partial = result as ArtifactAssetLookup.Partial
        assertEquals(listOf(ArtifactAssetKind.SOURCE), partial.missing)
        assertTrue(partial.bundle.images.isNotEmpty())
        assertTrue(partial.bundle.articles.isNotEmpty())
    }

    @Test
    fun `条目不存在走UnknownEntry并回读原始检索串`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.IMAGE, "故宫藏画", "libai-01"),
            record("李白", ArtifactAssetKind.ARTICLE, "ctext", "史记·李白传"),
            record("李白", ArtifactAssetKind.SOURCE, "《史记》", "卷一百三十"),
        )
        val snap = snapshot(ArtifactTaxonomy.PERSON to mapOf("李白" to entry("李白", assets)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "杜甫")

        assertInstanceOf(ArtifactAssetLookup.UnknownEntry::class.java, result)
        val unknown = result as ArtifactAssetLookup.UnknownEntry
        assertEquals("杜甫", unknown.rawName)
        assertEquals(ArtifactTaxonomy.PERSON, unknown.taxonomy)
        assertTrue(unknown.reason.isNotBlank())
    }

    @Test
    fun `类目未收录快照走InsufficientData不猜默认类目`() {
        val result = ArtifactAssetIndex.lookup(
            snapshot(),
            ArtifactTaxonomy.PLANT,
            "梧桐",
        )

        assertInstanceOf(ArtifactAssetLookup.InsufficientData::class.java, result)
        assertTrue((result as ArtifactAssetLookup.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `同来源同引用重复记录合并去重只留一条`() {
        val records = listOf(
            record("梧桐", ArtifactAssetKind.IMAGE, "三才图会", "wutong-01"),
            record("梧桐", ArtifactAssetKind.IMAGE, "三才图会", "wutong-01"),
            record("梧桐", ArtifactAssetKind.ARTICLE, "ctext", "尔雅·释木"),
            record("梧桐", ArtifactAssetKind.SOURCE, "《尔雅》", "释木第十四"),
        )

        val merged = ArtifactAssetIndex.mergeAndDedup(records)

        assertEquals(1, merged.getValue(ArtifactAssetKind.IMAGE).size)
        assertEquals(1, merged.getValue(ArtifactAssetKind.ARTICLE).size)
        assertEquals(1, merged.getValue(ArtifactAssetKind.SOURCE).size)

        val snap = snapshot(ArtifactTaxonomy.PLANT to mapOf("梧桐" to entry("梧桐", records)))
        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PLANT, "梧桐")
        assertInstanceOf(ArtifactAssetLookup.Found::class.java, result)
        assertEquals(1, (result as ArtifactAssetLookup.Found).bundle.images.size)
    }

    @Test
    fun `来源冲突不同来源与同来源不同引用全部保留不取首条`() {
        val records = listOf(
            record("的卢", ArtifactAssetKind.SOURCE, "《三国志》", "蜀书·先主传"),
            record("的卢", ArtifactAssetKind.SOURCE, "《相马经》", "的卢篇"),
            record("的卢", ArtifactAssetKind.SOURCE, "《三国志》", "蜀书·先主传·裴注"),
            record("的卢", ArtifactAssetKind.IMAGE, "三才图会", "dilu-01"),
            record("的卢", ArtifactAssetKind.ARTICLE, "ctext", "的卢词条"),
        )

        val merged = ArtifactAssetIndex.mergeAndDedup(records)
        val sources = merged.getValue(ArtifactAssetKind.SOURCE)

        assertEquals(3, sources.size)
        assertEquals(
            listOf("蜀书·先主传", "的卢篇", "蜀书·先主传·裴注"),
            sources.map { it.ref },
        )
        assertEquals(
            listOf("《三国志》", "《相马经》", "《三国志》"),
            sources.map { it.source },
        )
    }

    @Test
    fun `空名走InsufficientData不查索引不猜名`() {
        val snap = snapshot(ArtifactTaxonomy.PERSON to emptyMap())

        val blank = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "")
        val spaces = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "   ")

        assertInstanceOf(ArtifactAssetLookup.InsufficientData::class.java, blank)
        assertInstanceOf(ArtifactAssetLookup.InsufficientData::class.java, spaces)
        assertTrue((blank as ArtifactAssetLookup.InsufficientData).reason.isNotBlank())
        assertFalse(blank is ArtifactAssetLookup.UnknownEntry)
    }

    @Test
    fun `显式标注无资产走NoAsset并回读原因与正名`() {
        val snap = snapshot(
            ArtifactTaxonomy.WINE to mapOf(
                "浊酒" to entry(
                    name = "浊酒",
                    assets = emptyList(),
                    noAssetReason = "骨架条目，按口径不收配图与释义，仅保留名物登记",
                ),
            ),
        )

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.WINE, "浊酒")

        assertInstanceOf(ArtifactAssetLookup.NoAsset::class.java, result)
        val noAsset = result as ArtifactAssetLookup.NoAsset
        assertEquals("浊酒", noAsset.entryName)
        assertEquals(ArtifactTaxonomy.WINE, noAsset.taxonomy)
        assertEquals("骨架条目，按口径不收配图与释义，仅保留名物登记", noAsset.reason)
    }

    @Test
    fun `空资产列表未标注原因走InsufficientData不冒充无资产`() {
        val snap = snapshot(
            ArtifactTaxonomy.DISH to mapOf(
                "羹汤" to entry(name = "羹汤", assets = emptyList()),
            ),
        )

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.DISH, "羹汤")

        assertInstanceOf(ArtifactAssetLookup.InsufficientData::class.java, result)
        assertTrue((result as ArtifactAssetLookup.InsufficientData).reason.isNotBlank())
        assertFalse(result is ArtifactAssetLookup.NoAsset)
    }

    @Test
    fun `别名命中回读条目正名不把别名冒充主名`() {
        val assets = listOf(
            record("李白", ArtifactAssetKind.IMAGE, "故宫藏画", "libai-01"),
            record("李白", ArtifactAssetKind.ARTICLE, "ctext", "史记·李白传"),
            record("李白", ArtifactAssetKind.SOURCE, "《史记》", "卷一百三十"),
        )
        val snap = snapshot(
            ArtifactTaxonomy.PERSON to mapOf(
                "李白" to entry("李白", assets, aliases = listOf("李太白", "谪仙人")),
            ),
        )

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.PERSON, "谪仙人")

        assertInstanceOf(ArtifactAssetLookup.Found::class.java, result)
        assertEquals("李白", (result as ArtifactAssetLookup.Found).bundle.entryName)
    }

    @Test
    fun `资产记录source或ref残缺走InsufficientData不保留残缺行`() {
        val records = listOf(
            record("凤凰", ArtifactAssetKind.IMAGE, "", "fenghuang-01"),
            record("凤凰", ArtifactAssetKind.ARTICLE, "ctext", "山海经·南山经"),
            record("凤凰", ArtifactAssetKind.SOURCE, "《山海经》", "南山经"),
        )
        val snap = snapshot(ArtifactTaxonomy.ANIMAL to mapOf("凤凰" to entry("凤凰", records)))

        val result = ArtifactAssetIndex.lookup(snap, ArtifactTaxonomy.ANIMAL, "凤凰")

        assertInstanceOf(ArtifactAssetLookup.InsufficientData::class.java, result)
        assertTrue((result as ArtifactAssetLookup.InsufficientData).reason.isNotBlank())
    }
}
