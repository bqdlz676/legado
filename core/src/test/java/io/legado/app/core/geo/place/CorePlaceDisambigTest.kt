package io.legado.app.core.geo.place

import io.legado.app.core.bubble.AnchorEntity
import io.legado.app.core.bubble.AnchorKind
import io.legado.app.core.bubble.AnchorVerdict
import io.legado.app.core.bubble.BookAnchor
import io.legado.app.core.bubble.ContextAnchorResolver
import io.legado.app.core.bubble.ContextWindow
import io.legado.app.core.bubble.GeoLevel
import io.legado.app.core.geo.place.ancient.AncientNameLookup
import io.legado.app.core.geo.place.ancient.AncientResult
import io.legado.app.core.geo.place.gazetteer.GazEntry
import io.legado.app.core.geo.place.gazetteer.GazLookupResult
import io.legado.app.core.geo.place.gazetteer.PlaceGazetteer
import io.legado.app.core.geoevolve.era.EraChronology
import io.legado.app.core.geoevolve.era.EraQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地名同名消歧补测（纯 JVM，只用 org.junit，不引 Android / Compose / Room）。
 *
 * 三组实现回源：
 *  - 地名词条同名异地：[PlaceGazetteer] / [GazResolver][io.legado.app.core.geo.place.gazetteer.GazResolver]
 *    按规范名分桶，region 注记消歧，同名不并成一条；
 *  - 朝代图层（同元跨朝）：[EraChronology] 同名年号分属不同朝代，按朝代图层区分；
 *  - 时空图层：[ContextAnchorResolver] 按本章锚年与地理层级（先秦诸侯国 / 后世州县）选层。
 *
 * 每条用例标注「改坏哪条生产规则会让它红」；缺朝代 / 缺年份一律落封闭兜底态，不崩、不猜。
 */
class CorePlaceDisambigTest {

    // —— 三城同名：按 region 注记分桶，不混为一条 ——

    @Test
    fun `three same-name cities stay split by region without collapsing`() {
        // 红点：同名三条被并成一条、或 region 注记被抹掉，候选条数 / 地区断言会红。
        val entries = listOf(
            GazEntry("suzhou-jiangsu", "苏州", "苏州", "江苏苏州", emptyList(), null, null, "样本"),
            GazEntry("suzhou-gusu", "苏州", "苏州", "旧称姑苏", emptyList(), null, null, "样本"),
            GazEntry("suzhou-wan", "苏州", "苏州", "皖境旧州", emptyList(), null, null, "样本"),
        )
        val result = PlaceGazetteer.query(entries, emptyList(), "苏州", nowMs = 0L)

        assertTrue(result is GazLookupResult.Ambiguous)
        val ambiguous = result as GazLookupResult.Ambiguous
        assertEquals(3, ambiguous.candidates.size)
        // 三条地区注记各自保留，互不串位。
        // 顺序按 GazResolver「region → id 稳定排序」真实输出：汉字码位 旧(U+65E7) < 江(U+6C5F) < 皖(U+769B)，
        // 断言必须与实现一致，否则考的是自己的想象而不是解析器。
        assertEquals(
            listOf("旧称姑苏", "江苏苏州", "皖境旧州"),
            ambiguous.candidates.map { it.region },
        )
        assertEquals(
            setOf("suzhou-jiangsu", "suzhou-gusu", "suzhou-wan"),
            ambiguous.candidates.map { it.id }.toSet(),
        )
    }

    @Test
    fun `same era name across dynasties kept as separate dynasty-layer candidates`() {
        // 红点：同元跨朝被择一归并、或朝代标签串位，歧义条数 / 朝代序断言会红。
        val query = EraChronology.query("太和", nowMs = 0L)
        assertTrue(query is EraQuery.Ambiguous)
        val ranked = (query as EraQuery.Ambiguous).ranked
        assertEquals(2, ranked.size)
        // 两条分属北魏与唐，图层标签不混。
        assertEquals("北魏", ranked[0].reign.dynasty)
        assertEquals("唐", ranked[1].reign.dynasty)

        // 按年份落朝代图层：485 年在北魏太和（477–499），830 年在唐太和（827–835）。
        val northernWei = EraChronology.locate(485, nowMs = 0L)
        assertTrue(northernWei is EraQuery.Found)
        assertEquals("北魏", (northernWei as EraQuery.Found).reign.dynasty)
        assertEquals("太和", northernWei.reign.eraName)

        val tang = EraChronology.locate(830, nowMs = 0L)
        assertTrue(tang is EraQuery.Found)
        assertEquals("唐", (tang as EraQuery.Found).reign.dynasty)
        assertEquals("太和", tang.reign.eraName)
    }

    // —— 时空图层：春秋锚年选诸侯国，唐锚年选州县 ——

    @Test
    fun `jin resolved to feudal state in spring autumn layer and prefecture in tang layer`() {
        val candidates = listOf(
            AnchorEntity(
                id = "jin-state",
                label = "晋（诸侯国）",
                kind = AnchorKind.STATE,
                eraStart = -1033,
                eraEnd = -376,
                eraLabel = "春秋",
                geoLevel = GeoLevel.FEUDAL_STATE,
                coNames = listOf("郑庄公"),
                source = "test-fixture",
            ),
            AnchorEntity(
                id = "jin-prefecture",
                label = "晋州",
                kind = AnchorKind.PLACE,
                eraStart = 618,
                eraEnd = 907,
                eraLabel = "唐",
                geoLevel = GeoLevel.PREFECTURE,
                source = "test-fixture",
            ),
            AnchorEntity(
                id = "jin-modern",
                label = "晋（今山西晋城）",
                kind = AnchorKind.PLACE,
                geoLevel = GeoLevel.MODERN_CITY,
                source = "test-fixture",
            ),
        )

        val springAutumn = BookAnchor(
            bookTitle = "左传",
            dynasty = "春秋",
            anchorYear = -722,
            genre = "编年",
            eraLabels = listOf("春秋"),
        )
        val springOut = ContextAnchorResolver.resolve(
            token = "晋",
            underlined = false,
            book = springAutumn,
            window = ContextWindow("公及", "侯盟于曲沃，郑庄公"),
            roster = listOf("郑庄公"),
            candidates = candidates,
        )
        assertTrue(springOut is AnchorVerdict.Unique)
        val springWinner = (springOut as AnchorVerdict.Unique).winner
        assertEquals("jin-state", springWinner.entity.id)
        assertEquals(GeoLevel.FEUDAL_STATE, springWinner.entity.geoLevel)
        // 唐以后晋州与春秋锚年不合，被年代硬排斥留痕。
        assertTrue(
            springOut.dropped.any { it.entity.id == "jin-prefecture" },
        )

        val tang = BookAnchor(
            bookTitle = "旧唐书",
            dynasty = "唐",
            anchorYear = 700,
            genre = "纪传",
            eraLabels = listOf("唐"),
        )
        val tangOut = ContextAnchorResolver.resolve(
            token = "晋",
            underlined = false,
            book = tang,
            window = ContextWindow("高祖改郡为", "，治所白马"),
            roster = emptyList(),
            candidates = candidates,
        )
        assertTrue(tangOut is AnchorVerdict.Unique)
        val tangWinner = (tangOut as AnchorVerdict.Unique).winner
        assertEquals("jin-prefecture", tangWinner.entity.id)
        assertEquals(GeoLevel.PREFECTURE, tangWinner.entity.geoLevel)
        assertTrue(
            tangOut.dropped.any { it.entity.id == "jin-state" },
        )
    }

    // —— 缺朝代 / 缺年份：封闭兜底，不崩、不猜 ——

    @Test
    fun `missing dynasty or year falls back to sealed state without crash`() {
        val entries = listOf(
            GazEntry("e1", "洛阳", "洛阳", "豫西", emptyList(), null, null, "样本"),
        )

        // 空名 / null：落 EmptyName 兜底，不进查表。
        val blank = PlaceGazetteer.query(entries, emptyList(), null, nowMs = 0L)
        assertTrue(blank is GazLookupResult.EmptyName)
        val blankRaw = (blank as GazLookupResult.EmptyName).raw
        assertEquals("", blankRaw)

        // 查无：落 NotFound，原文留痕，不凭空补今地。
        val unknown = PlaceGazetteer.query(entries, emptyList(), "幽云", nowMs = 0L)
        assertTrue(unknown is GazLookupResult.NotFound)
        assertEquals("幽云", (unknown as GazLookupResult.NotFound).raw)

        // 年号层：空名 / null 兜底查无；未覆盖年份落 Missed。
        assertTrue(EraChronology.query(null, nowMs = 0L) is EraQuery.Missed)
        assertTrue(EraChronology.query("", nowMs = 0L) is EraQuery.Missed)
        val uncovered = EraChronology.locate(-200, nowMs = 0L)
        assertTrue(uncovered is EraQuery.Missed)

        // 古名层：查无保留原样，trace 留痕不崩。
        val ancient = AncientNameLookup.lookup("查无此名", nowMs = 0L)
        assertTrue(ancient is AncientResult.Missed)
        assertTrue((ancient as AncientResult.Missed).trace.isNotBlank())

        // 时空层：书锚朝代 / 锚年全缺，落二次确认，不硬出对象。
        val noAnchor = ContextAnchorResolver.resolve(
            token = "张仪",
            underlined = false,
            book = BookAnchor(),
            window = ContextWindow("", ""),
            roster = emptyList(),
            candidates = listOf(
                AnchorEntity("a", "张仪（秦相）", AnchorKind.PERSON, source = "x"),
                AnchorEntity("b", "张仪（魏将）", AnchorKind.PERSON, source = "x"),
            ),
        )
        assertTrue(noAnchor is AnchorVerdict.NeedConfirmation)
        assertEquals(2, (noAnchor as AnchorVerdict.NeedConfirmation).candidates.size)
    }
}
