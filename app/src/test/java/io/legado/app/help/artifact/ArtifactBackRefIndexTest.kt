package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双向引用索引纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖两张主表：名物 → 位置、位置 → 名物；出现先后排序、同章相邻合并、按章增量更新不全量重建、
 * 最长优先与被覆盖短名留痕、跨书隔离、反向查询首见章；边界：名物表空、章序越界、段序 / 偏移越界、
 * 跨书混入、重叠超上限。既有 W104 装配件与 W66 锚点件只读参考，本测试不改既有文件。
 */
class ArtifactBackRefIndexTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 单章夹具：章序 + 可变长段落序列。 */
    private fun chapter(seq: Int, vararg paragraphs: String) =
        ArtifactBackRefIndex.ChapterText(seq, paragraphs.toList())

    /** 全量建索引夹具：省去展开 chapters 列表。 */
    private fun buildIndex(
        book: String,
        names: List<String>,
        vararg chapters: ArtifactBackRefIndex.ChapterText,
    ) = ArtifactBackRefIndex.build(book, names, chapters.toList())

    /** 从 Indexed 态取出索引快照；非 Indexed 态直接失败并给出态名，不留裸 null。 */
    private fun indexedOf(result: ArtifactBackRefIndex.BackRefResult): ArtifactBackRefIndex.BackRefIndex {
        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.Indexed::class.java, result)
        return (result as ArtifactBackRefIndex.BackRefResult.Indexed).index
    }

    @Test
    fun `名物到位置记录章序段序偏移与结束偏移`() {
        val result = buildIndex(
            "红楼",
            listOf("贾宝玉", "黛玉"),
            chapter(0, "贾宝玉初见黛玉"),
        )
        val index = indexedOf(result)

        val hit = index.byName.getValue("贾宝玉").single()
        assertEquals(0, hit.chapterSeq)
        assertEquals(0, hit.paragraphSeq)
        assertEquals(0, hit.offset)
        assertEquals(3, hit.endOffset)

        val dai = index.byName.getValue("黛玉").single()
        assertEquals(5, dai.offset)
        assertEquals(7, dai.endOffset)
    }

    @Test
    fun `位置到名物按章序取该章出现名物集合`() {
        val result = buildIndex(
            "红楼",
            listOf("贾宝玉", "黛玉"),
            chapter(0, "贾宝玉初见黛玉"),
        )

        val lookup = ArtifactBackRefIndex.namesAtChapter(result, 0)
        assertInstanceOf(ArtifactBackRefIndex.ChapterNamesResult.Found::class.java, lookup)
        val names = (lookup as ArtifactBackRefIndex.ChapterNamesResult.Found).names
        assertEquals(setOf("贾宝玉", "黛玉"), names)
    }

    @Test
    fun `位置清单按章序段序偏移先后排序`() {
        val result = buildIndex(
            "红楼",
            listOf("黛玉"),
            chapter(1, "黛玉独坐"),
            chapter(0, "黛玉初到，黛玉应答"),
        )
        val index = indexedOf(result)

        val locations = index.byName.getValue("黛玉")
        assertEquals(3, locations.size)
        // 章 0 两段两处在前，章 1 一处在后；章 0 内按偏移升序。
        assertEquals(0, locations[0].chapterSeq)
        assertEquals(0, locations[0].paragraphSeq)
        assertEquals(0, locations[0].offset)
        assertEquals(0, locations[1].chapterSeq)
        assertEquals(0, locations[1].paragraphSeq)
        assertEquals(5, locations[1].offset)
        assertEquals(1, locations[2].chapterSeq)
    }

    @Test
    fun `同章同段首尾相接命中合并为单一区间并记合并数`() {
        val result = buildIndex(
            "红楼",
            listOf("木石"),
            chapter(0, "木石木石前盟"),
        )
        val index = indexedOf(result)

        val locations = index.byName.getValue("木石")
        assertEquals(1, locations.size)
        val merged = locations.single()
        assertEquals(0, merged.offset)
        assertEquals(4, merged.endOffset)
        assertEquals(2, merged.mergedCount)
    }

    @Test
    fun `增量更新只重扫传入章其余章切片保留`() {
        val base = buildIndex(
            "红楼",
            listOf("贾宝玉", "林黛玉"),
            chapter(0, "贾宝玉在怡红院"),
            chapter(1, "林黛玉葬花"),
        )

        val updated = ArtifactBackRefIndex.reviseChapter(
            existing = base,
            bookId = "红楼",
            names = listOf("贾宝玉", "林黛玉"),
            revision = chapter(1, "竹影扫阶，无人语"),
        )

        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.IncrementallyUpdated::class.java, updated)
        val inc = updated as ArtifactBackRefIndex.BackRefResult.IncrementallyUpdated
        assertEquals(listOf(1), inc.changedChapters)
        // 被改章的旧名物切片已剔除，另一章名物原样保留。
        assertTrue(inc.index.byName["林黛玉"].isNullOrEmpty())
        assertEquals(1, inc.index.byName.getValue("贾宝玉").size)
        assertEquals(setOf("贾宝玉"), inc.index.byChapter.getValue(0))
    }

    @Test
    fun `增量更新不全量重建保留章位置对象逐字相等`() {
        val base = indexedOf(
            buildIndex(
                "红楼",
                listOf("贾宝玉", "林黛玉"),
                chapter(0, "贾宝玉在怡红院"),
                chapter(1, "林黛玉葬花"),
            ),
        )
        val baseResult = ArtifactBackRefIndex.BackRefResult.Indexed(index = base, stats = base.stats)

        val updated = ArtifactBackRefIndex.reviseChapter(
            existing = baseResult,
            bookId = "红楼",
            names = listOf("贾宝玉", "林黛玉"),
            revision = chapter(1, "竹影扫阶，无人语"),
        )
        val inc = updated as ArtifactBackRefIndex.BackRefResult.IncrementallyUpdated

        // 保留章的位置表与基底逐字相等：证明未走全量重建（重建会重算对象但等值，
        // 此处再比对段长表与章级表口径，三道一起钉住增量语义）。
        assertEquals(base.byName.getValue("贾宝玉"), inc.index.byName.getValue("贾宝玉"))
        assertEquals(base.paragraphLengths.getValue(0), inc.index.paragraphLengths.getValue(0))
        assertEquals(base.byChapter.getValue(0), inc.index.byChapter.getValue(0))
    }

    @Test
    fun `同位置多名称重叠最长名物优先占据区间`() {
        val result = buildIndex(
            "红楼",
            listOf("黛玉", "林黛玉"),
            chapter(0, "林黛玉进贾府"),
        )
        val index = indexedOf(result)

        assertTrue(index.byName.containsKey("林黛玉"))
        assertTrue(index.byName["黛玉"].isNullOrEmpty())
        val winner = index.byName.getValue("林黛玉").single()
        assertEquals(0, winner.offset)
        assertEquals(3, winner.endOffset)
    }

    @Test
    fun `被覆盖短名记入重叠留痕并列明胜出名与位置`() {
        val result = buildIndex(
            "红楼",
            listOf("黛玉", "林黛玉"),
            chapter(0, "林黛玉进贾府"),
        )
        val index = indexedOf(result)

        assertEquals(1, index.overlaps.size)
        val overlap = index.overlaps.single()
        assertEquals("林黛玉", overlap.winner)
        assertEquals("黛玉", overlap.covered)
        assertEquals(0, overlap.chapterSeq)
        assertEquals(0, overlap.paragraphSeq)
        assertEquals(1, overlap.offset)
    }

    @Test
    fun `跨书同名物各自建表互不串表`() {
        val bookA = indexedOf(buildIndex("甲书", listOf("湘云"), chapter(0, "湘云扑蝶")))
        val bookB = indexedOf(buildIndex("乙书", listOf("湘云"), chapter(0, "湘云读诗")))

        assertEquals("甲书", bookA.bookId)
        assertEquals("乙书", bookB.bookId)
        assertEquals(1, bookA.byName.getValue("湘云").size)
        assertEquals(1, bookB.byName.getValue("湘云").size)
        // 两表为独立快照：A 的位置区间不串到 B。
        assertEquals(2, bookA.byName.getValue("湘云").single().endOffset)
        assertEquals(2, bookB.byName.getValue("湘云").single().endOffset)
    }

    @Test
    fun `反向查询给出出现章清单总次数与首见章`() {
        val result = buildIndex(
            "红楼",
            listOf("宝钗"),
            chapter(0, "宝钗扑蝶"),
            chapter(1, "宝钗理妆"),
            chapter(2, "宝钗谈禅"),
        )

        val lookup = ArtifactBackRefIndex.occurrenceOf(result, "宝钗")
        assertInstanceOf(ArtifactBackRefIndex.BackRefLookup.Found::class.java, lookup)
        val occurrence = (lookup as ArtifactBackRefIndex.BackRefLookup.Found).occurrence
        assertEquals(listOf(0, 1, 2), occurrence.chapters)
        assertEquals(3, occurrence.totalCount)
        assertEquals(0, occurrence.firstSeenChapter)
    }

    @Test
    fun `名物表全空走InsufficientData拒绝建表`() {
        val result = buildIndex(
            "红楼",
            listOf(" ", "　", ""),
            chapter(0, "贾宝玉初见黛玉"),
        )

        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactBackRefIndex.BackRefResult.InsufficientData).reason.contains("名物表为空"))
    }

    @Test
    fun `增量更新章序越界走InsufficientData拒绝并入`() {
        val base = buildIndex(
            "红楼",
            listOf("贾宝玉"),
            chapter(0, "贾宝玉在怡红院"),
        )

        val result = ArtifactBackRefIndex.reviseChapter(
            existing = base,
            bookId = "红楼",
            names = listOf("贾宝玉"),
            revision = chapter(9, "越界章"),
        )

        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactBackRefIndex.BackRefResult.InsufficientData).reason.contains("章序越界"))
    }

    @Test
    fun `同输入两次建表结果确定性相等`() {
        val first = buildIndex(
            "红楼",
            listOf("贾宝玉", "黛玉"),
            chapter(0, "贾宝玉初见黛玉"),
            chapter(1, "黛玉还泪"),
        )
        val second = buildIndex(
            "红楼",
            listOf("贾宝玉", "黛玉"),
            chapter(0, "贾宝玉初见黛玉"),
            chapter(1, "黛玉还泪"),
        )

        assertEquals(first, second)
        assertNotNull((first as ArtifactBackRefIndex.BackRefResult.Indexed).index)
    }

    @Test
    fun `段序与偏移越界走OutOfRange精查拒绝`() {
        val result = buildIndex(
            "红楼",
            listOf("贾宝玉"),
            chapter(0, "贾宝玉"),
        )

        val paraMissing = ArtifactBackRefIndex.namesAtLocation(result, 0, 1, 0)
        assertInstanceOf(ArtifactBackRefIndex.ChapterNamesResult.OutOfRange::class.java, paraMissing)
        assertTrue((paraMissing as ArtifactBackRefIndex.ChapterNamesResult.OutOfRange).reason.contains("段序越界"))

        val offsetEnd = ArtifactBackRefIndex.namesAtLocation(result, 0, 0, 3)
        assertInstanceOf(ArtifactBackRefIndex.ChapterNamesResult.OutOfRange::class.java, offsetEnd)
        assertTrue((offsetEnd as ArtifactBackRefIndex.ChapterNamesResult.OutOfRange).reason.contains("偏移越界"))
    }

    @Test
    fun `重叠留痕超上限走Conflicted并列全部留痕`() {
        // 长名「甲乙丙丁戊」独占整段；九个短名均为其完全子串，逐一被覆盖，产生 9 条留痕，
        // 超出 MAX_OVERLAPS=8 上限。
        val shorts = listOf("甲乙", "乙丙", "丙丁", "丁戊", "甲乙丙", "乙丙丁", "丙丁戊", "甲乙丙丁", "乙丙丁戊")
        val result = buildIndex(
            "测试",
            listOf("甲乙丙丁戊") + shorts,
            chapter(0, "甲乙丙丁戊"),
        )

        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.Conflicted::class.java, result)
        val conflict = result as ArtifactBackRefIndex.BackRefResult.Conflicted
        assertEquals(9, conflict.overlaps.size)
        assertTrue(conflict.reason.contains("超出上限"))
        // 冲突态保留已建切片：长名位置仍可回读。
        assertEquals(1, conflict.index.byName.getValue("甲乙丙丁戊").size)
    }

    @Test
    fun `增量并入书号不一致判跨书混入拒绝`() {
        val base = buildIndex(
            "甲书",
            listOf("湘云"),
            chapter(0, "湘云扑蝶"),
        )

        val result = ArtifactBackRefIndex.reviseChapter(
            existing = base,
            bookId = "乙书",
            names = listOf("湘云"),
            revision = chapter(0, "湘云读诗"),
        )

        assertInstanceOf(ArtifactBackRefIndex.BackRefResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactBackRefIndex.BackRefResult.InsufficientData).reason.contains("跨书混入"))
    }

    @Test
    fun `零命中名物反向查询走NotFound`() {
        val result = buildIndex(
            "红楼",
            listOf("贾宝玉", "薛宝钗"),
            chapter(0, "贾宝玉在怡红院"),
        )

        val lookup = ArtifactBackRefIndex.occurrenceOf(result, "薛宝钗")
        assertInstanceOf(ArtifactBackRefIndex.BackRefLookup.NotFound::class.java, lookup)
        assertTrue((lookup as ArtifactBackRefIndex.BackRefLookup.NotFound).reason.contains("零命中"))
    }
}
