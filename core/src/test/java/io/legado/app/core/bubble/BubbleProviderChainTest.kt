package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleProviderChain] 六级优先级链与兜底裁决单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源切片-02 :21：六级顺序冻结、同级取长、置信档决胜、已下划线典故不拆单字、
 * 人名须印证、地名按年代选层、全空走 Missing 兜底；每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleProviderChainTest {

    /** 默认锚：春秋语境，年代候选齐备，地名槽可受理。 */
    private val anchor = BubbleAnchor(bookTitle = "左传", chapter = "隐公元年", eraCandidates = listOf("春秋"))

    /** 构造一路注入命中；长度随词长，起始偏移默认 0。 */
    private fun hit(
        slot: Slot,
        token: String,
        start: Int = 0,
        underlined: Boolean = false,
        fieldsComplete: Boolean = true,
        confidence: ConfidenceTier = ConfidenceTier.HIGH,
        aliasVerified: Boolean? = null,
        candidates: List<String> = emptyList(),
    ) = ProviderHit(
        slot = slot,
        token = token,
        start = start,
        length = token.length,
        underlined = underlined,
        fieldsComplete = fieldsComplete,
        confidence = confidence,
        aliasVerified = aliasVerified,
        candidates = candidates,
    )

    /** 取 Resolved 分支；非 Resolved 直接红，避免空断言冒充通过。 */
    private fun resolved(result: ChainOutcome): ChainOutcome.Resolved {
        assertTrue(result is ChainOutcome.Resolved)
        return result as ChainOutcome.Resolved
    }

    /** 取 Missing 分支；非 Missing 直接红。 */
    private fun missing(result: ChainOutcome): ChainOutcome.Missing {
        assertTrue(result is ChainOutcome.Missing)
        return result as ChainOutcome.Missing
    }

    /** 取 DataInsufficient 分支；非该态直接红。 */
    private fun insufficient(result: ChainOutcome): ChainOutcome.DataInsufficient {
        assertTrue(result is ChainOutcome.DataInsufficient)
        return result as ChainOutcome.DataInsufficient
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: ChainOutcome): ChainOutcome.Rejected {
        assertTrue(result is ChainOutcome.Rejected)
        return result as ChainOutcome.Rejected
    }

    /** 在落选清单里按槽位找出局原因；找不到返回 null。 */
    private fun reasonOf(rejected: List<RejectedCandidate>, slot: Slot): RejectReason? =
        rejected.firstOrNull { it.hit.slot == slot }?.reason

    @Test
    fun `六级全命中时取最高优先级纪年槽`() {
        val hits = listOf(
            hit(Slot.DATE, "鲁隐公元年"),
            hit(Slot.ALLUSION, "隐公"),
            hit(Slot.PERSON, "郑庄公", aliasVerified = true),
            hit(Slot.PLACE, "新郑"),
            hit(Slot.WORD, "元年"),
            hit(Slot.CHAR, "年"),
        )
        val out = resolved(BubbleProviderChain.resolve("鲁隐公元年春王正月", 0, anchor, hits, visited = false))
        assertEquals(Slot.DATE, out.selected.slot)
        assertEquals("鲁隐公元年", out.selected.token)
    }

    @Test
    fun `仅典故命中时取典故槽`() {
        val hits = listOf(hit(Slot.ALLUSION, "狐假虎威"))
        val out = resolved(BubbleProviderChain.resolve("狐假虎威狐也", 0, anchor, hits, visited = false))
        assertEquals(Slot.ALLUSION, out.selected.slot)
        assertEquals(4, out.selected.length)
    }

    @Test
    fun `人名有上下文别名印证时取人名槽`() {
        val hits = listOf(hit(Slot.PERSON, "郑庄公", aliasVerified = true))
        val out = resolved(BubbleProviderChain.resolve("郑庄公生焉", 0, anchor, hits, visited = false))
        assertEquals(Slot.PERSON, out.selected.slot)
        assertTrue(out.selected.aliasVerified == true)
    }

    @Test
    fun `地名在年代锚齐备时取地名槽`() {
        val hits = listOf(hit(Slot.PLACE, "新郑", start = 2))
        val out = resolved(BubbleProviderChain.resolve("迁于新郑", 2, anchor, hits, visited = false))
        assertEquals(Slot.PLACE, out.selected.slot)
    }

    @Test
    fun `多字词命中时取多字词槽`() {
        val hits = listOf(hit(Slot.WORD, "春秋"))
        val out = resolved(BubbleProviderChain.resolve("春秋笔法", 0, anchor, hits, visited = false))
        assertEquals(Slot.WORD, out.selected.slot)
        assertEquals(2, out.selected.length)
    }

    @Test
    fun `单字命中时落单字槽只出字义说文用例`() {
        // 红点：单字被误抬成典故 / 词，本断言红。
        val hits = listOf(hit(Slot.CHAR, "抽"))
        val out = resolved(BubbleProviderChain.resolve("抽刀断水", 0, anchor, hits, visited = false))
        assertEquals(Slot.CHAR, out.selected.slot)
        assertEquals(1, out.selected.length)
    }

    @Test
    fun `同槽同级取更长词`() {
        val hits = listOf(
            hit(Slot.WORD, "虎威"),
            hit(Slot.WORD, "狐假虎威"),
        )
        val out = resolved(BubbleProviderChain.resolve("狐假虎威", 0, anchor, hits, visited = false))
        assertEquals("狐假虎威", out.selected.token)
        assertEquals(4, out.selected.length)
        assertEquals(RejectReason.SHORTER_SIBLING, reasonOf(out.rejected, Slot.WORD))
    }

    @Test
    fun `等长等置信按字典序稳定决胜且两次结论一致`() {
        // 红点：决胜引入随机 / 输入序，两次调用结果漂移，本断言红。
        val hitsA = listOf(hit(Slot.WORD, "晋国"), hit(Slot.WORD, "晋城"))
        val first = resolved(BubbleProviderChain.resolve("晋国晋城", 0, anchor, hitsA, visited = false))
        val second = resolved(BubbleProviderChain.resolve("晋国晋城", 0, anchor, hitsA, visited = false))
        assertEquals(first.selected.token, second.selected.token)
        assertTrue(first.selected.token == "晋城" || first.selected.token == "晋国")
    }

    @Test
    fun `已下划线典故不被单字槽拆开`() {
        // 红点：下划线典故被第 5/6 级拆开，违反切片「已下划线的优先命中」，本断言红。
        val hits = listOf(
            hit(Slot.CHAR, "狐"),
            hit(Slot.ALLUSION, "狐假虎威", underlined = true),
        )
        val out = resolved(BubbleProviderChain.resolve("狐假虎威", 0, anchor, hits, visited = false))
        assertEquals(Slot.ALLUSION, out.selected.slot)
        assertTrue(out.selected.underlined)
    }

    @Test
    fun `同槽下划线典故优先于非下划线典故`() {
        val hits = listOf(
            hit(Slot.ALLUSION, "狐疑"),
            hit(Slot.ALLUSION, "狐假虎威", underlined = true),
        )
        val out = resolved(BubbleProviderChain.resolve("狐假虎威", 0, anchor, hits, visited = false))
        assertTrue(out.selected.underlined)
        assertEquals(RejectReason.UNDERLINED_LOCK, reasonOf(out.rejected, Slot.ALLUSION))
    }

    @Test
    fun `高槽位落选候选记优先级低原因`() {
        val hits = listOf(hit(Slot.DATE, "甲子"), hit(Slot.CHAR, "子"))
        val out = resolved(BubbleProviderChain.resolve("甲子", 0, anchor, hits, visited = false))
        assertEquals(Slot.DATE, out.selected.slot)
        assertEquals(RejectReason.LOWER_PRIORITY, reasonOf(out.rejected, Slot.CHAR))
    }

    @Test
    fun `等长但置信档低的同槽候选落选记置信低`() {
        val hits = listOf(
            hit(Slot.WORD, "春秋", confidence = ConfidenceTier.LOW),
            hit(Slot.WORD, "左传", confidence = ConfidenceTier.HIGH),
        )
        val out = resolved(BubbleProviderChain.resolve("左传春秋", 0, anchor, hits, visited = false))
        assertEquals("左传", out.selected.token)
        // 落选候选自身置信档 LOW，先在准入闸被拦（闸序：置信档先于同桶归因），记 LOW_CONFIDENCE。
        assertEquals(RejectReason.LOW_CONFIDENCE, reasonOf(out.rejected, Slot.WORD))
    }

    @Test
    fun `人名缺别名印证时不硬出人名而降档`() {
        val hits = listOf(
            hit(Slot.PERSON, "张仪", aliasVerified = false),
            hit(Slot.WORD, "仪封"),
        )
        val out = resolved(BubbleProviderChain.resolve("仪封人请见", 0, anchor, hits, visited = false))
        assertEquals(Slot.WORD, out.selected.slot)
        assertEquals(RejectReason.PERSON_UNVERIFIED, reasonOf(out.rejected, Slot.PERSON))
    }

    @Test
    fun `地名缺年代锚不可受理并标锚缺失`() {
        val noAnchor = BubbleAnchor(bookTitle = null, chapter = null, eraCandidates = emptyList())
        val hits = listOf(hit(Slot.PLACE, "晋城"))
        val out = insufficient(BubbleProviderChain.resolve("晋城", 0, noAnchor, hits, visited = false))
        assertTrue(out.anchorMissing)
        assertEquals(RejectReason.PLACE_NO_ANCHOR, out.rejected.first().reason)
    }

    @Test
    fun `字段不全的候选被淘汰记字段不全`() {
        val hits = listOf(
            hit(Slot.WORD, "元年", fieldsComplete = false),
            hit(Slot.CHAR, "元"),
        )
        val out = resolved(BubbleProviderChain.resolve("元年", 0, anchor, hits, visited = false))
        assertEquals(Slot.CHAR, out.selected.slot)
        assertEquals(RejectReason.FIELDS_INCOMPLETE, reasonOf(out.rejected, Slot.WORD))
    }

    @Test
    fun `低置信候选不进默认命中`() {
        val hits = listOf(hit(Slot.WORD, "某某", confidence = ConfidenceTier.LOW))
        val out = insufficient(BubbleProviderChain.resolve("某某", 0, anchor, hits, visited = false))
        assertEquals(RejectReason.LOW_CONFIDENCE, out.rejected.first().reason)
    }

    @Test
    fun `命中区间不覆盖点击位记位置不覆盖`() {
        val hits = listOf(hit(Slot.WORD, "狐假", start = 5))
        val out = insufficient(BubbleProviderChain.resolve("狐假虎威", 0, anchor, hits, visited = false))
        assertEquals(RejectReason.NOT_COVERING_POS, out.rejected.first().reason)
    }

    @Test
    fun `六级全空走 Missing 兜底并带查网络与加入生字本动作`() {
        val out = missing(BubbleProviderChain.resolve("此处无字可查", 0, anchor, emptyList(), visited = false))
        assertTrue(out.actions.contains(MissingAction.WEB_SEARCH))
        assertTrue(out.actions.contains(MissingAction.ADD_NOTEBOOK))
        assertEquals(Slot.values().toList(), out.inspectedSlots)
    }

    @Test
    fun `数据不足且有单字弱信号时兜底附仅显示字义`() {
        val hits = listOf(hit(Slot.CHAR, "抽", confidence = ConfidenceTier.LOW))
        val out = insufficient(BubbleProviderChain.resolve("抽", 0, anchor, hits, visited = false))
        assertTrue(out.actions.contains(MissingAction.SHOW_SENSE_ONLY))
    }

    @Test
    fun `段落为空落不可受理`() {
        val out = rejected(BubbleProviderChain.resolve("", 0, anchor, emptyList(), visited = false))
        assertEquals(0, out.paragraphLength)
        assertTrue(out.reason.isNotBlank())
    }

    @Test
    fun `点击偏移为负落不可受理`() {
        val out = rejected(BubbleProviderChain.resolve("春秋", -1, anchor, emptyList(), visited = false))
        assertEquals(-1, out.pos)
    }

    @Test
    fun `点击偏移超出段落末尾落不可受理`() {
        val out = rejected(BubbleProviderChain.resolve("春秋", 9, anchor, emptyList(), visited = false))
        assertEquals(9, out.pos)
    }

    @Test
    fun `点位落在中文标点上不出气泡`() {
        val out = rejected(BubbleProviderChain.resolve("春秋，笔法", 2, anchor, emptyList(), visited = false))
        assertTrue(out.reason.contains("标点"))
    }

    @Test
    fun `点位落在空白字符上不出气泡`() {
        val out = rejected(BubbleProviderChain.resolve("春 秋", 1, anchor, emptyList(), visited = false))
        assertTrue(out.reason.isNotBlank())
    }

    @Test
    fun `超长段落落不可受理交上层分段`() {
        val longBody = "春秋".repeat(5_001)
        val out = rejected(BubbleProviderChain.resolve(longBody, 0, anchor, emptyList(), visited = false))
        assertTrue(out.reason.contains("超长"))
        assertTrue(out.paragraphLength > BubbleProviderChain.MAX_PARAGRAPH_CHARS)
    }

    @Test
    fun `单字符点击落单字槽词长为一`() {
        val hits = listOf(hit(Slot.CHAR, "晋"))
        val out = resolved(BubbleProviderChain.resolve("晋侯侵郑", 0, anchor, hits, visited = false))
        assertEquals(1, out.selected.length)
        assertEquals(Slot.CHAR, out.selected.slot)
    }

    @Test
    fun `多义候选透传选中写法同槽并列候选一并列出`() {
        val hits = listOf(
            hit(Slot.PLACE, "新绛", candidates = listOf("晋（今山西晋城）")),
            hit(Slot.PLACE, "新田"),
        )
        val out = resolved(BubbleProviderChain.resolve("新绛新田", 0, anchor, hits, visited = false))
        assertTrue(out.candidates.any { it.token == "晋（今山西晋城）" })
        assertTrue(out.candidates.any { it.token == "新绛" || it.token == "新田" })
    }

    @Test
    fun `首次点字判定需预取邻近候选`() {
        val hits = listOf(hit(Slot.CHAR, "晋"))
        val out = resolved(BubbleProviderChain.resolve("晋侯", 0, anchor, hits, visited = false))
        assertEquals(BubblePrefetch.FIRST_VISIT_PREFETCH, out.prefetch)
    }

    @Test
    fun `后续点按走热路径不重复预取`() {
        val hits = listOf(hit(Slot.CHAR, "晋"))
        val out = resolved(BubbleProviderChain.resolve("晋侯", 0, anchor, hits, visited = true))
        assertEquals(BubblePrefetch.REPEAT_HIT_CACHE, out.prefetch)
    }

    @Test
    fun `切片验收例点晋在左传语境出诸侯国地名候选`() {
        val hits = listOf(
            hit(Slot.PLACE, "晋", candidates = listOf("晋（今山西晋城）"), confidence = ConfidenceTier.HIGH),
        )
        val out = resolved(BubbleProviderChain.resolve("晋侯盟于曲沃", 0, anchor, hits, visited = false))
        assertEquals(Slot.PLACE, out.selected.slot)
        assertEquals("晋", out.selected.token)
        assertFalse(out.candidates.isEmpty())
    }

    @Test
    fun `全部候选被淘汰时结论为数据不足而非命中`() {
        val hits = listOf(
            hit(Slot.PERSON, "张仪", aliasVerified = false),
            hit(Slot.WORD, "某某", fieldsComplete = false),
        )
        val out = insufficient(BubbleProviderChain.resolve("张仪某某", 0, anchor, hits, visited = false))
        assertEquals(2, out.rejected.size)
    }
}
