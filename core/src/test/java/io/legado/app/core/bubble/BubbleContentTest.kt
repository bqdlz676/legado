package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleContent] / [BubbleAction] / [BubbleRank] 纯 JVM 单测（只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 断言回源切片-02：:2 类型八值、:10 出处、:14-18 四类动作冻结、:21 六级优先级与
 * 「同级取更长词」、:21 字段表动作列、:23 干支对照；每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleContentTest {

    // ---- 辅助构造 ----

    /** 构造一个参与比较的候选；词长随 token。 */
    private fun rank(kind: Kind, token: String): Rankable = Rankable(kind = kind, token = token)

    /** 取 SlotWon 分支；非该分支直接红，避免空断言冒充通过。 */
    private fun slotWon(verdict: RankVerdict): RankVerdict.SlotWon {
        assertTrue(verdict is RankVerdict.SlotWon)
        return verdict as RankVerdict.SlotWon
    }

    /** 取 LongerWon 分支；非该分支直接红。 */
    private fun longerWon(verdict: RankVerdict): RankVerdict.LongerWon {
        assertTrue(verdict is RankVerdict.LongerWon)
        return verdict as RankVerdict.LongerWon
    }

    /** 一条最简出处；[recordId] / [edition] 可按需置 null。 */
    private fun source(label: String, recordId: String? = null, edition: String? = null) =
        SourceRef(label = label, recordId = recordId, edition = edition)

    /** 一条正常态气泡；缺省挂空动作、空候选、缺源 null。 */
    private fun content(
        kind: Kind,
        token: String,
        actions: List<BubbleAction> = emptyList(),
        state: ContentState = ContentState.Ready,
        source: SourceRef? = null,
    ) = BubbleContent(
        kind = kind,
        token = token,
        phonetic = null,
        headline = token,
        body = "",
        detail = "",
        actions = actions,
        candidates = emptyList(),
        source = source,
        display = BubbleDisplay(subtitle = null, eraLabel = null),
        state = state,
    )

    // ---- 四类动作冻结（切片-02:15-18，每类 ≥1） ----

    @Test
    fun `OpenMap 携带地名主键与可空展示名`() {
        val action = BubbleAction.OpenMap(placeId = "place-jin", placeName = "晋（今山西晋城）")

        assertTrue(action is BubbleAction.OpenMap)
        assertEquals(ActionKind.MAP, action.kind)
        assertEquals("place-jin", (action as BubbleAction.OpenMap).placeId)
        assertEquals("晋（今山西晋城）", action.placeName)
    }

    @Test
    fun `OpenMap 缺展示名时 placeName 为 null 而非空串`() {
        val action = BubbleAction.OpenMap(placeId = "place-jin")

        assertNull(action.placeName)
        assertEquals(ActionKind.MAP, action.kind)
    }

    @Test
    fun `OpenPerson 携带本名与可空人物主键`() {
        val action = BubbleAction.OpenPerson(name = "郑庄公", personId = "cbdb-123")

        assertEquals(ActionKind.PERSON, action.kind)
        assertEquals("郑庄公", action.name)
        assertEquals("cbdb-123", action.personId)
    }

    @Test
    fun `OpenPerson 仅按名检索时 personId 为 null`() {
        val action = BubbleAction.OpenPerson(name = "张仪")

        assertNull(action.personId)
        assertEquals(ActionKind.PERSON, action.kind)
    }

    @Test
    fun `OpenTimeline 携带公元年与可空轴标题`() {
        val action = BubbleAction.OpenTimeline(year = -722, label = "前722年 · 周平王49年")

        assertEquals(ActionKind.TIMELINE, action.kind)
        assertEquals(-722, action.year)
        assertEquals("前722年 · 周平王49年", action.label)
    }

    @Test
    fun `OpenTimeline 无标题时 label 为 null`() {
        val action = BubbleAction.OpenTimeline(year = 618)

        assertNull(action.label)
        assertEquals(ActionKind.TIMELINE, action.kind)
    }

    @Test
    fun `OpenRelation 携带主轴人物与可空关系另一端`() {
        val action = BubbleAction.OpenRelation(name = "郑庄公", counterpart = "共叔段")

        assertEquals(ActionKind.RELATION, action.kind)
        assertEquals("郑庄公", action.name)
        assertEquals("共叔段", action.counterpart)
    }

    @Test
    fun `OpenRelation 对端缺源时 counterpart 为 null`() {
        val action = BubbleAction.OpenRelation(name = "张仪")

        assertNull(action.counterpart)
        assertEquals(ActionKind.RELATION, action.kind)
    }

    // ---- 六级优先级（切片-02:21，每级 ≥1） ----

    @Test
    fun `第一级纪年干支朔望胜过第二级典故`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.ERA, "鲁隐公元年"),
            right = rank(Kind.ALLUSION, "退避三舍"),
        )

        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.DATE, won.slot)
        assertEquals(Slot.ALLUSION, won.otherSlot)
    }

    @Test
    fun `第二级典故胜过第三级人名`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.ALLUSION, "破釜沉舟"),
            right = rank(Kind.PERSON, "项羽"),
        )

        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.ALLUSION, won.slot)
        assertEquals(Slot.PERSON, won.otherSlot)
    }

    @Test
    fun `第三级人名胜过第四级地名`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.PERSON, "孔子"),
            right = rank(Kind.PLACE, "曲阜"),
        )

        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.PERSON, won.slot)
        assertEquals(Slot.PLACE, won.otherSlot)
    }

    @Test
    fun `第四级地名胜过第五级多字词`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.PLACE, "晋城"),
            right = rank(Kind.WORD, "君子"),
        )

        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.PLACE, won.slot)
        assertEquals(Slot.WORD, won.otherSlot)
    }

    @Test
    fun `第五级多字词胜过第六级单字`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.WORD, "抽绎"),
            right = rank(Kind.CHAR, "抽"),
        )

        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.WORD, won.slot)
        assertEquals(Slot.CHAR, won.otherSlot)
    }

    @Test
    fun `第六级单字为最低级且干支朔望同归第一级`() {
        assertEquals(6, Slot.CHAR.rank)
        assertEquals(1, Slot.DATE.rank)
        assertEquals(Slot.DATE, Kind.GANZHI.slot)
        assertEquals(Slot.DATE, Kind.PHASE.slot)
        assertEquals(Slot.DATE, Kind.ERA.slot)

        // 单字垫底：纪年级压过单字，跨首尾两级。
        val verdict = BubbleRank.compare(
            left = rank(Kind.GANZHI, "辛酉"),
            right = rank(Kind.CHAR, "抽"),
        )
        val won = slotWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(Slot.DATE, won.slot)
    }

    // ---- 同级取更长词（≥2） ----

    @Test
    fun `同槽位左侧词更长时左侧胜`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.PERSON, "郑庄公"),
            right = rank(Kind.PERSON, "庄公"),
        )

        val won = longerWon(verdict)
        assertEquals(RankSide.LEFT, won.side)
        assertEquals(3, won.winnerLength)
    }

    @Test
    fun `同槽位右侧词更长时右侧胜`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.PLACE, "晋"),
            right = rank(Kind.PLACE, "晋州"),
        )

        val won = longerWon(verdict)
        assertEquals(RankSide.RIGHT, won.side)
        assertEquals(2, won.winnerLength)
    }

    @Test
    fun `同槽位等长按词面字典序收口`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.WORD, "春秋"),
            right = rank(Kind.WORD, "秦晋"),
        )

        assertTrue(verdict is RankVerdict.LexicalWon)
        val lexical = verdict as RankVerdict.LexicalWon
        assertEquals(RankSide.LEFT, lexical.side)
        assertEquals("春秋", lexical.token)
    }

    @Test
    fun `同槽位等长且词面逐字相同落稳定并列`() {
        val verdict = BubbleRank.compare(
            left = rank(Kind.CHAR, "晋"),
            right = rank(Kind.CHAR, "晋"),
        )

        assertTrue(verdict is RankVerdict.StableTie)
        val tie = verdict as RankVerdict.StableTie
        assertEquals("晋", tie.leftToken)
        assertEquals("晋", tie.rightToken)
    }

    // ---- 类型八值与动作允许清单（切片-02:2 / :21 字段表末列） ----

    @Test
    fun `类型八值 wire 逐字对齐规格注释`() {
        assertEquals("字", Kind.CHAR.wire)
        assertEquals("词", Kind.WORD.wire)
        assertEquals("典故", Kind.ALLUSION.wire)
        assertEquals("人名", Kind.PERSON.wire)
        assertEquals("地名", Kind.PLACE.wire)
        assertEquals("年号", Kind.ERA.wire)
        assertEquals("干支", Kind.GANZHI.wire)
        assertEquals("朔望", Kind.PHASE.wire)
    }

    @Test
    fun `人名允许人物与关系两类动作`() {
        assertEquals(listOf(ActionKind.PERSON, ActionKind.RELATION), Kind.PERSON.permittedActions)
    }

    @Test
    fun `地名只允许地图动作年号干支只允许时间轴动作`() {
        assertEquals(listOf(ActionKind.MAP), Kind.PLACE.permittedActions)
        assertEquals(listOf(ActionKind.TIMELINE), Kind.ERA.permittedActions)
        assertEquals(listOf(ActionKind.TIMELINE), Kind.GANZHI.permittedActions)
    }

    @Test
    fun `字典类类型无可执行跳转动作`() {
        assertTrue(Kind.CHAR.permittedActions.isEmpty())
        assertTrue(Kind.WORD.permittedActions.isEmpty())
        assertTrue(Kind.ALLUSION.permittedActions.isEmpty())
        assertTrue(Kind.PHASE.permittedActions.isEmpty())
    }

    @Test
    fun `合规动作清单不记违例越界动作被裁决留痕`() {
        val person = content(
            kind = Kind.PERSON,
            token = "郑庄公",
            actions = listOf(
                BubbleAction.OpenPerson(name = "郑庄公"),
                BubbleAction.OpenRelation(name = "郑庄公"),
            ),
        )
        assertTrue(BubbleContentPolicy.violations(person).isEmpty())

        val wrong = content(
            kind = Kind.CHAR,
            token = "抽",
            actions = listOf(BubbleAction.OpenMap(placeId = "place-jin")),
        )
        assertEquals(listOf(ActionKind.MAP), BubbleContentPolicy.violations(wrong))
    }

    // ---- 三种降级态与缺源（≥2） ----

    @Test
    fun `缺源字段为 null 不填空中文占位`() {
        val card = content(kind = Kind.CHAR, token = "抽")

        assertNull(card.source)
        assertNull(card.phonetic)
        assertNull(card.display.subtitle)
        assertNull(card.display.eraLabel)
        assertNull(card.facts.person)
        assertNull(card.facts.place)
        assertNull(card.facts.era)
        assertNull(card.facts.char)
    }

    @Test
    fun `内容为空态带非空缺项理由`() {
        val card = content(
            kind = Kind.CHAR,
            token = "抽",
            state = ContentState.EmptyContent("正文栏缺义项，不拿空串上屏"),
        )

        assertTrue(card.state is ContentState.EmptyContent)
        assertEquals("正文栏缺义项，不拿空串上屏", (card.state as ContentState.EmptyContent).reason)
    }

    @Test
    fun `多源冲突态列两方出处留痕不猜采信`() {
        val left = source("Harvard CBDB", recordId = "cbdb-123")
        val right = source("《史记》校本", edition = "公版影印")
        val card = content(
            kind = Kind.PERSON,
            token = "张仪",
            state = ContentState.Conflicted(
                sources = listOf(left, right),
                reason = "生卒年两源不一致",
            ),
        )

        assertTrue(card.state is ContentState.Conflicted)
        val conflict = card.state as ContentState.Conflicted
        assertEquals(2, conflict.sources.size)
        assertEquals("cbdb-123", conflict.sources[0].recordId)
        assertEquals("公版影印", conflict.sources[1].edition)
        assertEquals("生卒年两源不一致", conflict.reason)
    }

    @Test
    fun `无条目态带未命中理由交兜底动作`() {
        val card = content(
            kind = Kind.WORD,
            token = "抽绎",
            state = ContentState.MissingEntry("词典与档案零命中"),
        )

        assertTrue(card.state is ContentState.MissingEntry)
        assertEquals("词典与档案零命中", (card.state as ContentState.MissingEntry).reason)
    }

    // ---- DTO 字段回写与时间预算锚点 ----

    @Test
    fun `正常态气泡字段逐字段回写`() {
        val card = BubbleContent(
            kind = Kind.ERA,
            token = "鲁隐公元年",
            phonetic = "lǔ yīn gōng yuán nián",
            headline = "前722年 · 周平王49年",
            body = "鲁隐公元年，春秋开篇",
            detail = "前722年 = 周平王49年 = 郑庄公22年，干支辛酉",
            actions = listOf(BubbleAction.OpenTimeline(year = -722, label = "前722年")),
            candidates = listOf("鲁隐公", "隐公元年"),
            source = source("Chronology", edition = "公版校本"),
            display = BubbleDisplay(subtitle = "春秋", eraLabel = "春秋"),
            facts = BubbleFacts(
                era = EraFacts(
                    gregorianYear = -722,
                    ganzhi = "辛酉",
                    peerReigns = listOf("周平王49年", "郑庄公22年"),
                ),
            ),
            state = ContentState.Ready,
        )

        assertEquals(Kind.ERA, card.kind)
        assertEquals("鲁隐公元年", card.token)
        assertEquals("lǔ yīn gōng yuán nián", card.phonetic)
        assertEquals("前722年 · 周平王49年", card.headline)
        assertEquals("鲁隐公元年，春秋开篇", card.body)
        assertEquals("辛酉", card.facts.era?.ganzhi)
        assertEquals(listOf("周平王49年", "郑庄公22年"), card.facts.era?.peerReigns)
        assertEquals(1, card.actions.size)
        assertEquals(2, card.candidates.size)
        assertEquals("Chronology", card.source?.label)
        assertTrue(card.state is ContentState.Ready)
    }

    @Test
    fun `时间预算锚点常量对齐规格 300ms 与 80ms`() {
        assertEquals(300, BubbleTimeBudget.COLD_START_MS)
        assertEquals(80, BubbleTimeBudget.WARM_PATH_MS)
    }

    @Test
    fun `人物事实承载本名字号封号生卒与事迹`() {
        val facts = PersonFacts(
            name = "郑庄公",
            courtesyName = "寤生",
            artName = null,
            honorificTitle = "郑伯",
            lifeSpan = "前757-前701",
            notableEvent = "克段于鄢",
        )

        assertEquals("郑庄公", facts.name)
        assertEquals("寤生", facts.courtesyName)
        assertNull(facts.artName)
        assertEquals("郑伯", facts.honorificTitle)
        assertEquals("前757-前701", facts.lifeSpan)
        assertEquals("克段于鄢", facts.notableEvent)
    }

    @Test
    fun `地名事实承载古名今址沿革与治所迁移`() {
        val facts = PlaceFacts(
            ancientName = "晋",
            modernAddress = "今山西晋城",
            historyNote = "春秋晋国都城",
            seatMigration = null,
        )

        assertEquals("晋", facts.ancientName)
        assertEquals("今山西晋城", facts.modernAddress)
        assertEquals("春秋晋国都城", facts.historyNote)
        assertNull(facts.seatMigration)
    }

    @Test
    fun `单字事实承载部首笔画说文与古籍用例`() {
        val facts = CharFacts(
            radical = "手部",
            strokes = 11,
            headSense = "取出",
            shuowen = "抽，引也",
            usageExamples = listOf("《诗经·小雅》"),
        )

        assertEquals("手部", facts.radical)
        assertEquals(11, facts.strokes)
        assertEquals("取出", facts.headSense)
        assertEquals("抽，引也", facts.shuowen)
        assertEquals(1, facts.usageExamples.size)
    }

    @Test
    fun `纪年事实缺公元年与对照条目时落缺失态`() {
        val facts = EraFacts(gregorianYear = null, ganzhi = null, peerReigns = emptyList())

        assertNull(facts.gregorianYear)
        assertNull(facts.ganzhi)
        assertTrue(facts.peerReigns.isEmpty())
    }

    @Test
    fun `出处缺收录号与版本时分别为 null`() {
        val ref = SourceRef(label = "《说文解字》", recordId = null, edition = null)

        assertNull(ref.recordId)
        assertNull(ref.edition)
        assertEquals("《说文解字》", ref.label)
    }

    @Test
    fun `候选列表与动作列表不可变空默认值`() {
        val card = content(kind = Kind.ALLUSION, token = "退避三舍")

        assertTrue(card.candidates.isEmpty())
        assertTrue(card.actions.isEmpty())
        assertTrue(card.state is ContentState.Ready)
    }
}
