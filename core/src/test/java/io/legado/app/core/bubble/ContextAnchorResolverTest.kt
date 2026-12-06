package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ContextAnchorResolver] 上下文锚点消歧单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源切片-02 :21 §5 验收四条：点「晋」《左传》出诸侯国 / 唐史出晋州；点「鲁隐公元年」
 * 出纪年条目；点「抽」只出字义不误弹典故；下划线典故不拆单字。每条用例标注「改坏哪条规则
 * 会让它红」。
 */
class ContextAnchorResolverTest {

    /** 默认书锚：春秋语境，锚年 -722（鲁隐公元年），编年体裁。 */
    private val springAutumnBook = BookAnchor(
        bookTitle = "左传",
        dynasty = "春秋",
        anchorYear = -722,
        genre = "编年",
        eraLabels = listOf("春秋"),
    )

    /** 构造一条注入候选；年代 / 层级 / 共现名缺省留空。 */
    private fun entity(
        id: String,
        label: String,
        kind: AnchorKind,
        eraStart: Int? = null,
        eraEnd: Int? = null,
        eraLabel: String? = null,
        geoLevel: GeoLevel = GeoLevel.UNSPECIFIED,
        genreTags: List<String> = emptyList(),
        coNames: List<String> = emptyList(),
        aliases: List<String> = emptyList(),
        source: String = "test-fixture",
    ) = AnchorEntity(
        id = id,
        label = label,
        kind = kind,
        eraStart = eraStart,
        eraEnd = eraEnd,
        eraLabel = eraLabel,
        geoLevel = geoLevel,
        genreTags = genreTags,
        coNames = coNames,
        aliases = aliases,
        source = source,
    )

    /** 取 Unique 分支；非 Unique 直接红，避免空断言冒充通过。 */
    private fun unique(verdict: AnchorVerdict): AnchorVerdict.Unique {
        assertTrue(verdict is AnchorVerdict.Unique)
        return verdict as AnchorVerdict.Unique
    }

    /** 取 Ranked 分支；非 Ranked 直接红。 */
    private fun ranked(verdict: AnchorVerdict): AnchorVerdict.Ranked {
        assertTrue(verdict is AnchorVerdict.Ranked)
        return verdict as AnchorVerdict.Ranked
    }

    /** 取 NeedConfirmation 分支；非该态直接红。 */
    private fun needConfirm(verdict: AnchorVerdict): AnchorVerdict.NeedConfirmation {
        assertTrue(verdict is AnchorVerdict.NeedConfirmation)
        return verdict as AnchorVerdict.NeedConfirmation
    }

    /** 取 NoCandidate 分支；非该态直接红。 */
    private fun noCandidate(verdict: AnchorVerdict): AnchorVerdict.NoCandidate {
        assertTrue(verdict is AnchorVerdict.NoCandidate)
        return verdict as AnchorVerdict.NoCandidate
    }

    /** 在剔除清单里按主键找出局原因；找不到返回 null。 */
    private fun dropReason(dropped: List<DroppedEntity>, id: String): DropReason? =
        dropped.firstOrNull { it.entity.id == id }?.reason

    // ---- 验收用例一：点「晋」·《左传》→ 诸侯国 ----

    @Test
    fun `晋在左传语境命中春秋诸侯国 唐以后晋州被年代排斥`() {
        val candidates = listOf(
            entity(
                id = "jin-state",
                label = "晋（诸侯国）",
                kind = AnchorKind.STATE,
                eraStart = -1033,
                eraEnd = -376,
                eraLabel = "春秋",
                geoLevel = GeoLevel.FEUDAL_STATE,
                coNames = listOf("郑庄公"),
            ),
            entity(
                id = "jin-prefecture",
                label = "晋州",
                kind = AnchorKind.PLACE,
                eraStart = 618,
                eraEnd = 907,
                eraLabel = "唐",
                geoLevel = GeoLevel.PREFECTURE,
            ),
            entity(
                id = "jin-modern",
                label = "晋（今山西晋城）",
                kind = AnchorKind.PLACE,
                geoLevel = GeoLevel.MODERN_CITY,
            ),
        )
        val window = ContextWindow(preceding = "公及", following = "侯盟于曲沃，郑庄公")
        val out = unique(
            ContextAnchorResolver.resolve(
                token = "晋",
                underlined = false,
                book = springAutumnBook,
                window = window,
                roster = listOf("郑庄公"),
                candidates = candidates,
            ),
        )
        assertEquals("jin-state", out.winner.entity.id)
        assertEquals(AnchorKind.STATE, out.winner.entity.kind)
        // 唐以后晋州：锚年 -722 落在 618~907 区间外，硬排斥留痕。
        assertEquals(DropReason.ERA_MISMATCH, dropReason(out.dropped, "jin-prefecture"))
        // 年代区间相合这笔分必须在胜出留痕里，可回源。
        assertTrue(
            out.winner.contributions.any { it.feature == AnchorFeature.ERA_INTERVAL && it.points > 0 },
        )
    }

    // ---- 验收用例二：点「晋」·唐史 → 晋州 ----

    @Test
    fun `晋在唐史语境命中晋州 先秦诸侯国被年代排斥`() {
        val tangBook = BookAnchor(
            bookTitle = "旧唐书",
            dynasty = "唐",
            anchorYear = 700,
            genre = "纪传",
            eraLabels = listOf("唐"),
        )
        val candidates = listOf(
            entity(
                id = "jin-state",
                label = "晋（诸侯国）",
                kind = AnchorKind.STATE,
                eraStart = -1033,
                eraEnd = -376,
                eraLabel = "春秋",
                geoLevel = GeoLevel.FEUDAL_STATE,
            ),
            entity(
                id = "jin-prefecture",
                label = "晋州",
                kind = AnchorKind.PLACE,
                eraStart = 618,
                eraEnd = 907,
                eraLabel = "唐",
                geoLevel = GeoLevel.PREFECTURE,
            ),
        )
        val out = unique(
            ContextAnchorResolver.resolve(
                token = "晋",
                underlined = false,
                book = tangBook,
                window = ContextWindow("高祖改郡为", "，治所白马"),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals("jin-prefecture", out.winner.entity.id)
        assertEquals(AnchorKind.PLACE, out.winner.entity.kind)
        assertEquals(DropReason.ERA_MISMATCH, dropReason(out.dropped, "jin-state"))
        assertTrue(
            out.winner.contributions.any { it.feature == AnchorFeature.GEO_LEVEL && it.points > 0 },
        )
    }

    // ---- 验收用例三：点「鲁隐公元年」→ 纪年条目 ----

    @Test
    fun `鲁隐公元年在春秋锚年命中纪年条目 现代同形条目落选`() {
        val candidates = listOf(
            entity(
                id = "era-yin-gong-1",
                label = "鲁隐公元年（前722年）",
                kind = AnchorKind.ERA,
                eraStart = -722,
                eraEnd = -722,
                eraLabel = "春秋",
                genreTags = listOf("编年"),
            ),
            entity(
                id = "modern-almanac",
                label = "隐公元年（今历书条目）",
                kind = AnchorKind.OTHER,
                geoLevel = GeoLevel.MODERN_CITY,
            ),
        )
        val out = unique(
            ContextAnchorResolver.resolve(
                token = "鲁隐公元年",
                underlined = false,
                book = springAutumnBook,
                window = ContextWindow("春王正月", "，郑伯克段于鄢"),
                roster = listOf("郑庄公"),
                candidates = candidates,
            ),
        )
        assertEquals("era-yin-gong-1", out.winner.entity.id)
        assertEquals(AnchorKind.ERA, out.winner.entity.kind)
        val interval = out.winner.contributions.first { it.feature == AnchorFeature.ERA_INTERVAL }
        // ERA_INTERVAL_FULL 在生产件为 private const（=3），测试侧按真实分值字面量回源核对。
        assertEquals(3, interval.points)
    }

    // ---- 验收用例四：点「抽」·普通字 → 无实体候选，放行拆字 ----

    @Test
    fun `抽无实体候选落缺失态 准入放行单字槽`() {
        val out = noCandidate(
            ContextAnchorResolver.resolve(
                token = "抽",
                underlined = false,
                book = springAutumnBook,
                window = ContextWindow("纸上", "丝"),
                roster = emptyList(),
                candidates = emptyList(),
            ),
        )
        assertTrue(out.admission is WordAdmission.Splittable)
        assertEquals(0, out.dropped.size)
    }

    // ---- 验收用例五：已下划线典故整词锁定，不拆单字 ----

    @Test
    fun `下划线典故整词锁定 胜出典故条目不拆单字`() {
        val candidates = listOf(
            entity(
                id = "allusion-snake",
                label = "画蛇添足",
                kind = AnchorKind.ALLUSION,
                eraLabel = "战国",
                genreTags = listOf("寓言"),
                coNames = listOf("蛇"),
            ),
            entity(
                id = "char-tian",
                label = "添",
                kind = AnchorKind.OTHER,
            ),
        )
        val out = unique(
            ContextAnchorResolver.resolve(
                token = "画蛇添足",
                underlined = true,
                book = BookAnchor(bookTitle = "战国策", dynasty = "战国", eraLabels = listOf("战国")),
                window = ContextWindow("一人蛇先成", "，饮酒"),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals("allusion-snake", out.winner.entity.id)
        assertTrue(out.admission is WordAdmission.WholeWordLocked)
        val locked = out.admission as WordAdmission.WholeWordLocked
        assertTrue(locked.reason.contains("下划线"))
    }

    // ---- 语境缺项一：书锚与窗文本全缺 ----

    @Test
    fun `朝代锚年窗文本全缺 落二次确认不猜定案`() {
        val candidates = listOf(
            entity("a", "张仪（秦相）", AnchorKind.PERSON, eraLabel = "战国"),
            entity("b", "张仪（魏将）", AnchorKind.PERSON, eraLabel = "战国"),
        )
        val out = needConfirm(
            ContextAnchorResolver.resolve(
                token = "张仪",
                underlined = false,
                book = BookAnchor(),
                window = ContextWindow("", ""),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals(2, out.candidates.size)
        assertTrue(out.reason.contains("缺项"))
    }

    // ---- 语境缺项二：仅有书名，无朝代 / 锚年 ----

    @Test
    fun `仅有书名无朝代锚年 同名并列待确认`() {
        val candidates = listOf(
            entity("a", "李广（西汉将）", AnchorKind.PERSON, eraStart = -200, eraEnd = -119),
            entity("b", "李广（唐将）", AnchorKind.PERSON, eraStart = 618, eraEnd = 907),
        )
        val out = needConfirm(
            ContextAnchorResolver.resolve(
                token = "李广",
                underlined = false,
                book = BookAnchor(bookTitle = "史记"),
                window = ContextWindow("将军", "出雁门"),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        // 两端年代齐备但无锚年，不做硬排斥；两候选均只有词面基线分，不足弱门槛。
        assertTrue(out.candidates.all { it.total < ContextAnchorResolver.WEAK_SCORE })
    }

    // ---- 候选全不匹配：年代区间全部排斥 → 缺失态 ----

    @Test
    fun `候选年代区间全部不合锚年 落缺失态并留排斥痕`() {
        val candidates = listOf(
            entity("a", "晋（诸侯国）", AnchorKind.STATE, eraStart = -1033, eraEnd = -376),
            entity("b", "晋郡", AnchorKind.PLACE, eraStart = -202, eraEnd = 220, geoLevel = GeoLevel.COMMANDERY),
        )
        val out = noCandidate(
            ContextAnchorResolver.resolve(
                token = "晋",
                underlined = false,
                book = BookAnchor(dynasty = "唐", anchorYear = 700, eraLabels = listOf("唐")),
                window = ContextWindow("", ""),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals(2, out.dropped.size)
        assertTrue(out.dropped.all { it.reason == DropReason.ERA_MISMATCH })
    }

    // ---- 同分裁决：等分时按年代起年 → 标签字典序稳定收口 ----

    @Test
    fun `同分候选按年代起年与标签字典序稳定收口 两次调用一致`() {
        val candidates = listOf(
            entity("b", "张仪（魏将）", AnchorKind.PERSON, eraStart = -340, eraLabel = "战国"),
            entity("a", "张仪（秦相）", AnchorKind.PERSON, eraStart = -320, eraLabel = "战国"),
        )
        val book = BookAnchor(dynasty = "战国", eraLabels = listOf("战国"))
        val first = ranked(
            ContextAnchorResolver.resolve(
                token = "张仪",
                underlined = false,
                book = book,
                window = ContextWindow("", ""),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        val second = ranked(
            ContextAnchorResolver.resolve(
                token = "张仪",
                underlined = false,
                book = book,
                window = ContextWindow("", ""),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals(listOf("b", "a"), first.ordered.map { it.entity.id })
        assertEquals(first.ordered.map { it.entity.id }, second.ordered.map { it.entity.id })
        assertEquals(first.ordered.map { it.total }, second.ordered.map { it.total })
    }

    // ---- 弱信号并列：领先不足落排序态，供一键切换 ----

    @Test
    fun `领先不足门槛落多候选排序态`() {
        val candidates = listOf(
            entity(
                id = "strong",
                label = "郑庄公",
                kind = AnchorKind.PERSON,
                eraStart = -757,
                eraLabel = "春秋",
                genreTags = listOf("编年"),
            ),
            entity(
                id = "weak",
                label = "郑（小国）",
                kind = AnchorKind.STATE,
                eraLabel = "春秋",
                geoLevel = GeoLevel.FEUDAL_STATE,
            ),
        )
        val out = ranked(
            ContextAnchorResolver.resolve(
                token = "郑",
                underlined = false,
                book = springAutumnBook,
                window = ContextWindow("庄公", "寤生"),
                roster = emptyList(),
                candidates = candidates,
            ),
        )
        assertEquals("strong", out.ordered.first().entity.id)
        assertTrue(out.ordered.size >= 2)
    }

    // ---- 非法输入：空白词面落不可受理态 ----

    @Test
    fun `空白词面落不可受理态不补默认对象`() {
        val verdict = ContextAnchorResolver.resolve(
            token = "   ",
            underlined = false,
            book = springAutumnBook,
            window = ContextWindow("", ""),
            roster = emptyList(),
            candidates = emptyList(),
        )
        assertTrue(verdict is AnchorVerdict.Invalid)
        assertTrue((verdict as AnchorVerdict.Invalid).admission is WordAdmission.Splittable)
    }

    // ---- 字段不全候选剔除留痕 ----

    @Test
    fun `主键标签空白候选被剔除并留痕`() {
        val bad = AnchorEntity(id = "", label = "", kind = AnchorKind.PERSON, source = "x")
        val out = noCandidate(
            ContextAnchorResolver.resolve(
                token = "郑",
                underlined = false,
                book = BookAnchor(),
                window = ContextWindow("", ""),
                roster = emptyList(),
                candidates = listOf(bad),
            ),
        )
        assertEquals(DropReason.FIELDS_INCOMPLETE, dropReason(out.dropped, ""))
    }
}
