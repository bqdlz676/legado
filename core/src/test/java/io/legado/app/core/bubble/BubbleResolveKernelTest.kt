package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleResolveKernel] 闭环编排单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 闭环回源切片-02:21：类型判定 → ContextAnchor 唯一消歧入口 → 组装 → 派发；三类出口
 * （无命中 / 歧义多命中 / 超长词条）逐态断言。消歧只调 [ContextAnchorResolver]，内核不自判同名。
 */
class BubbleResolveKernelTest {

    private val anchor = BubbleAnchor(bookTitle = "左传", chapter = "隐公元年", eraCandidates = listOf("春秋"))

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

    private fun entity(
        id: String,
        label: String,
        kind: AnchorKind,
        eraStart: Int? = null,
        eraEnd: Int? = null,
        aliases: List<String> = emptyList(),
    ) = AnchorEntity(
        id = id,
        label = label,
        kind = kind,
        eraStart = eraStart,
        eraEnd = eraEnd,
        eraLabel = "春秋",
        aliases = aliases,
        source = "test-fixture",
    )

    private fun resolve(
        paragraph: String = "晋侯盟于曲沃",
        pos: Int = 0,
        hits: List<ProviderHit> = emptyList(),
        disambiguation: List<AnchorEntity> = emptyList(),
        packet: BubbleFactPacket? = null,
        artifactCategory: String? = null,
        anchorYear: Int? = -722,
    ) = BubbleResolveKernel.resolve(
        BubbleResolveRequest(
            paragraph = paragraph,
            pos = pos,
            anchor = anchor,
            hits = hits,
            disambiguation = disambiguation,
            packet = packet,
            artifactCategory = artifactCategory,
            anchorYear = anchorYear,
            dynasty = "春秋",
        ),
    )

    @Test
    fun `唯一命中人名走消歧入口后装配并派发 OpenPerson`() {
        val hits = listOf(hit(Slot.PERSON, "郑庄公", aliasVerified = true))
        val candidates = listOf(
            entity("cbdb-123", "郑庄公", AnchorKind.PERSON, -757, -701, aliases = listOf("郑庄公")),
        )
        val packet = BubbleFactPacket(
            token = "郑庄公",
            personName = "郑庄公",
            personId = "cbdb-123",
            headline = "郑庄公 · 春秋初霸",
            body = "郑国第三代国君，春秋初霸。",
        )

        val out = resolve(hits = hits, disambiguation = candidates, packet = packet)
        assertTrue(out is KernelOutcome.Resolved)
        val resolved = out as KernelOutcome.Resolved
        assertEquals(Kind.PERSON, resolved.content.kind)
        assertTrue(resolved.actions.any { it is BubbleAction.OpenPerson })
        assertNull(resolved.artifact)
        assertEquals("Unique", resolved.trace.verdictBranch)
    }

    @Test
    fun `地名唯一命中派发 OpenMap 并携带展示名`() {
        val hits = listOf(hit(Slot.PLACE, "晋", candidates = listOf("晋（今山西晋城）")))
        val candidates = listOf(
            entity("place-jin", "晋（诸侯国）", AnchorKind.STATE, -770, -476, aliases = listOf("晋")),
        )
        val packet = BubbleFactPacket(
            token = "晋",
            placeId = "place-jin",
            placeName = "晋（诸侯国）",
            headline = "晋（诸侯国）",
            body = "春秋姬姓诸侯国。",
        )

        val out = resolve(hits = hits, disambiguation = candidates, packet = packet)
        val resolved = out as KernelOutcome.Resolved
        val mapAction = resolved.actions.filterIsInstance<BubbleAction.OpenMap>().first()
        assertEquals("place-jin", mapAction.placeId)
        assertEquals("晋（诸侯国）", mapAction.placeName)
        assertTrue(resolved.content.candidates.contains("晋（今山西晋城）"))
    }

    @Test
    fun `两名并列领先不足落歧义多命中出口并保留排序候选`() {
        val hits = listOf(hit(Slot.PLACE, "晋"))
        val candidates = listOf(
            entity("place-jin-state", "晋（诸侯国）", AnchorKind.STATE, -770, -476, aliases = listOf("晋")),
            entity("place-jin-pref", "晋州", AnchorKind.PLACE, -770, -476, aliases = listOf("晋")),
        )

        val out = resolve(hits = hits, disambiguation = candidates)
        assertTrue(out is KernelOutcome.Ambiguous)
        val ambiguous = out as KernelOutcome.Ambiguous
        assertEquals(2, ambiguous.ordered.size)
        assertTrue(ambiguous.reason.isNotBlank())
    }

    @Test
    fun `六级皆空落无命中出口并带兜底动作集`() {
        val out = resolve(hits = emptyList())
        assertTrue(out is KernelOutcome.Missing)
        val missing = out as KernelOutcome.Missing
        assertTrue(missing.actions.contains(MissingAction.WEB_SEARCH))
        assertTrue(missing.actions.contains(MissingAction.ADD_NOTEBOOK))
    }

    @Test
    fun `消歧无候选回落无命中出口`() {
        val hits = listOf(hit(Slot.PLACE, "晋"))
        val out = resolve(hits = hits, disambiguation = emptyList())
        assertTrue(out is KernelOutcome.Missing)
    }

    @Test
    fun `典故词条超四字落超长词条出口`() {
        val hits = listOf(hit(Slot.ALLUSION, "画蛇添足矣", underlined = true))
        val out = resolve(paragraph = "其人画蛇添足矣", pos = 2, hits = hits)
        assertTrue(out is KernelOutcome.Overlong)
        val overlong = out as KernelOutcome.Overlong
        assertEquals(5, overlong.length)
        assertEquals(BubbleFamily.ALLUSION, overlong.family)
    }

    @Test
    fun `名物家族直命中携带 OpenArtifact 映射载体`() {
        val hits = listOf(hit(Slot.WORD, "赤兔马"))
        val packet = BubbleFactPacket(
            token = "赤兔马",
            artifactId = "artifact-chitu",
            artifactType = "鸟兽",
            headline = "赤兔马",
            body = "三国名马。",
        )
        val out = resolve(hits = hits, packet = packet, artifactCategory = "鸟兽")
        val resolved = out as KernelOutcome.Resolved
        assertEquals(BubbleFamily.ARTIFACT, resolved.trace.family)
        assertEquals("artifact-chitu", resolved.artifact?.artifactId)
        assertEquals("鸟兽", resolved.artifact?.type)
        assertTrue(resolved.actions.isEmpty())
    }

    @Test
    fun `段落空白落不可受理出口`() {
        val out = resolve(paragraph = "   ", pos = 0, hits = listOf(hit(Slot.CHAR, "抽")))
        assertTrue(out is KernelOutcome.Rejected)
    }

    @Test
    fun `人名缺印证全部被闸淘汰落数据不足出口`() {
        val hits = listOf(hit(Slot.PERSON, "张仪", aliasVerified = false))
        val out = resolve(hits = hits)
        assertTrue(out is KernelOutcome.DataInsufficient)
    }
}
