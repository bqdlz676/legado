package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleProviderChain] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [BubbleProviderChain] / [ChainOutcome] 既有公开
 * 入口的分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；段落超长阈值沿用既有实现，
 * 源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（Missing 兜底 / Resolved 决胜）、边界值（超长阈值等值放行、偏移末位、等值决胜）、
 * 拒绝分支（纯空白段 / 超长段 / 偏移越界 / 字段不全 / 人名无印证）、兜底动作集分档、幂等与确定序。
 * 与既有 [BubbleProviderChainTest] 的分工：既有件覆盖六级主路径与各闸正向用例，本件只补边界等值、
 * 空词淘汰、alias=null 印证、无单字信号动作收口、STABLE_TIEBREAK 归因等未钉死分支。
 */
class BubblePin2ProviderChainContractTest {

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

    /** 取 Resolved 分支；非 Resolved 直接判红，避免空断言冒充通过。 */
    private fun resolved(result: ChainOutcome): ChainOutcome.Resolved {
        assertTrue("应落 Resolved，实得 $result", result is ChainOutcome.Resolved)
        return result as ChainOutcome.Resolved
    }

    /** 取 Missing 分支；非 Missing 直接判红。 */
    private fun missing(result: ChainOutcome): ChainOutcome.Missing {
        assertTrue("应落 Missing，实得 $result", result is ChainOutcome.Missing)
        return result as ChainOutcome.Missing
    }

    /** 取 DataInsufficient 分支；非该态直接判红。 */
    private fun insufficient(result: ChainOutcome): ChainOutcome.DataInsufficient {
        assertTrue("应落 DataInsufficient，实得 $result", result is ChainOutcome.DataInsufficient)
        return result as ChainOutcome.DataInsufficient
    }

    /** 取 Rejected 分支；非该态直接判红。 */
    private fun rejected(result: ChainOutcome): ChainOutcome.Rejected {
        assertTrue("应落 Rejected，实得 $result", result is ChainOutcome.Rejected)
        return result as ChainOutcome.Rejected
    }

    // ---- 拒绝分支：输入非法 ----

    /** 纯空白段落：[BubbleProviderChain.kt:55-61] paragraph.isBlank() → Rejected，不补默认结论。 */
    @Test
    fun pin_blankOnlyParagraph_rejected() {
        // BubbleProviderChain.kt:55 paragraph.isBlank() 为真即拒绝（空串与纯空白同闸）
        val out = rejected(BubbleProviderChain.resolve("   ", 0, anchor, emptyList(), visited = false))
        assertEquals(3, out.paragraphLength)
        assertTrue(out.reason.isNotBlank())
    }

    /** 段落长度恰为超长阈值等值：[BubbleProviderChain.kt:64] 判定为 length > MAX（等值不触发），放行到兜底闸。 */
    @Test
    fun pin_paragraphAtMaxChars_boundaryNotRejected() {
        // BubbleProviderChain.kt:34 MAX_PARAGRAPH_CHARS = 10_000（兜底：约一章单段上界；沿用既有实现，不新增口径）
        // BubbleProviderChain.kt:64 超长闸为 length > MAX_PARAGRAPH_CHARS，等值放行
        val body = "字".repeat(BubbleProviderChain.MAX_PARAGRAPH_CHARS)
        val out = missing(BubbleProviderChain.resolve(body, 0, anchor, emptyList(), visited = false))
        assertEquals(BubbleProviderChain.MAX_PARAGRAPH_CHARS, body.length)
        assertEquals(Slot.values().toList(), out.inspectedSlots)
    }

    /** 段落超阈值一字：[BubbleProviderChain.kt:64-70] 显式拒绝并回传实际长度，交上层分段。 */
    @Test
    fun pin_paragraphOneOverMax_rejectedEchoesLength() {
        // BubbleProviderChain.kt:64 length > MAX_PARAGRAPH_CHARS → Rejected
        // BubbleProviderChain.kt:68 paragraphLength 带回实际超长长度
        val body = "春秋".repeat(BubbleProviderChain.MAX_PARAGRAPH_CHARS / 2 + 1)
        val out = rejected(BubbleProviderChain.resolve(body, 0, anchor, emptyList(), visited = false))
        assertEquals(body.length, out.paragraphLength)
        assertTrue(out.reason.contains("超长"))
    }

    /** 偏移恰为段落末位（length-1）：[BubbleProviderChain.kt:73] 判定为 pos >= length，末位放行。 */
    @Test
    fun pin_posAtLastChar_allowedThroughGates() {
        // BubbleProviderChain.kt:73 越界闸为 pos < 0 || pos >= paragraph.length；pos = length - 1 不触发
        val out = missing(BubbleProviderChain.resolve("春秋", 1, anchor, emptyList(), visited = false))
        assertTrue(out is ChainOutcome.Missing)
    }

    /** 偏移等于段落长度：[BubbleProviderChain.kt:73-79] 越界拒绝，不回退邻近字硬出气泡。 */
    @Test
    fun pin_posEqualsLength_rejected() {
        // BubbleProviderChain.kt:73 pos >= paragraph.length 落 Rejected
        val out = rejected(BubbleProviderChain.resolve("春秋", 2, anchor, emptyList(), visited = false))
        assertEquals(2, out.pos)
        assertEquals(2, out.paragraphLength)
    }

    // ---- 准入闸：既有件未钉死的淘汰分支 ----

    /** 命中词为纯空白：[BubbleProviderChain.kt:168] token.isBlank() → FIELDS_INCOMPLETE，落数据不足。 */
    @Test
    fun pin_blankToken_hitRejectedFieldsIncomplete() {
        // BubbleProviderChain.kt:168 !fieldsComplete || token.isBlank() || length <= 0 → FIELDS_INCOMPLETE
        val hits = listOf(hit(Slot.WORD, "  "))
        val out = insufficient(BubbleProviderChain.resolve("春秋", 0, anchor, hits, visited = false))
        assertEquals(RejectReason.FIELDS_INCOMPLETE, out.rejected.first().reason)
    }

    /** 人名 aliasVerified=null：[BubbleProviderChain.kt:174] aliasVerified != true 即未印证，不落人名槽。 */
    @Test
    fun pin_personAliasNull_unverified() {
        // BubbleProviderChain.kt:174 人名槽 aliasVerified != true（含 null）→ PERSON_UNVERIFIED
        val hits = listOf(hit(Slot.PERSON, "张仪", aliasVerified = null))
        val out = insufficient(BubbleProviderChain.resolve("张仪某某", 0, anchor, hits, visited = false))
        assertEquals(RejectReason.PERSON_UNVERIFIED, out.rejected.first().reason)
    }

    // ---- 兜底动作集分档 ----

    /** 六级全空且无单字弱信号：Missing 动作集只含查网络 + 加入生字本，不附「仅显示字义」。 */
    @Test
    fun pin_missingNoCharSignal_actionsExcludeSenseOnly() {
        // BubbleProviderChain.kt:106-113 hits.isEmpty() → Missing(actions = defaultMissingActions(false))
        // BubbleProviderChain.kt:222-226 hasCharSignal=false 时不加 SHOW_SENSE_ONLY
        val out = missing(BubbleProviderChain.resolve("此处无字可查", 0, anchor, emptyList(), visited = false))
        assertEquals(listOf(MissingAction.WEB_SEARCH, MissingAction.ADD_NOTEBOOK), out.actions)
        assertFalse(out.actions.contains(MissingAction.SHOW_SENSE_ONLY))
    }

    /** 全部淘汰且无单字弱信号：DataInsufficient 动作集同样不附「仅显示字义」。 */
    @Test
    fun pin_dataInsufficientNoCharSignal_noSenseOnlyAction() {
        // BubbleProviderChain.kt:116-125 admitted.isEmpty() → DataInsufficient
        // BubbleProviderChain.kt:118 hasCharSignal 仅当淘汰命中含 CHAR 槽为真
        val hits = listOf(hit(Slot.WORD, "某某", confidence = ConfidenceTier.LOW))
        val out = insufficient(BubbleProviderChain.resolve("某某", 0, anchor, hits, visited = false))
        assertFalse(out.actions.contains(MissingAction.SHOW_SENSE_ONLY))
        assertTrue(out.actions.contains(MissingAction.WEB_SEARCH))
    }

    // ---- 桶内决胜：稳定决胜归因 ----

    /** 同槽等长等置信同下划线：比较器收口到字典序，落选归因 STABLE_TIEBREAK。 */
    @Test
    fun pin_stableTiebreak_siblingReasonStableTiebreak() {
        // BubbleProviderChain.kt:193-198 比较器：下划线 → 长度 → 置信档 → 级号 → 字典序
        // BubbleProviderChain.kt:201-207 长度 / 置信 / 下划线均未分出胜负 → STABLE_TIEBREAK
        val hits = listOf(hit(Slot.WORD, "晋国"), hit(Slot.WORD, "晋城"))
        val out = resolved(BubbleProviderChain.resolve("晋国晋城", 0, anchor, hits, visited = false))
        val sibling = out.rejected.firstOrNull { it.hit.slot == Slot.WORD }
        assertEquals(RejectReason.STABLE_TIEBREAK, sibling?.reason)
    }

    // ---- 幂等 / 确定序 ----

    /** 同输入两次裁决：选中命中与多义候选清单逐字段一致，不依赖集合 hash 序与调用次序。 */
    @Test
    fun pin_idempotent_sameSelectedAndCandidateOrder() {
        // BubbleProviderChain.kt:24 同输入两次调用结论逐字段一致，禁随机
        // BubbleProviderChain.kt:131 桶内比较器稳定；BubbleProviderChain.kt:210-219 候选按选中 → 同槽并列收口
        val hits = listOf(
            hit(Slot.PLACE, "新绛", candidates = listOf("晋（今山西晋城）")),
            hit(Slot.PLACE, "新田"),
        )
        val first = resolved(BubbleProviderChain.resolve("新绛新田", 0, anchor, hits, visited = false))
        val second = resolved(BubbleProviderChain.resolve("新绛新田", 0, anchor, hits, visited = false))
        assertEquals(first.selected.token, second.selected.token)
        assertEquals(first.candidates, second.candidates)
        assertEquals(first.candidates.map { it.token }, second.candidates.map { it.token })
    }

    // ---- 冻结常量 ----

    /** 段落超长阈值沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_frozenConstant_maxParagraphChars() {
        // BubbleProviderChain.kt:34 MAX_PARAGRAPH_CHARS = 10_000（兜底：约一章单段上界；沿用既有实现，不新增口径）
        assertEquals(10_000, BubbleProviderChain.MAX_PARAGRAPH_CHARS)
    }
}
