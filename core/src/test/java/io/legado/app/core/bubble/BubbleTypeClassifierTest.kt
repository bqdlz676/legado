package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleTypeClassifier] 类型判定与长度闸单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源切片-02:21：六类槽位回挂 + D16 名物一档；典故 2~4 字、多字词 / 名物 2~5 字；
 * 干支 / 朔望回挂对应 Kind。每条用例标注「改坏哪条规则会让它红」。
 */
class BubbleTypeClassifierTest {

    private fun typed(token: String, evidence: TypeEvidence): ClassifyOutcome.Typed {
        val out = BubbleTypeClassifier.classify(token, evidence)
        assertTrue(out is ClassifyOutcome.Typed)
        return out as ClassifyOutcome.Typed
    }

    @Test
    fun `人名槽判定 PERSON 家族并回挂人名类型`() {
        val out = typed("郑庄公", TypeEvidence(slot = Slot.PERSON))
        assertEquals(BubbleFamily.PERSON, out.family)
        assertEquals(Kind.PERSON, out.kind)
    }

    @Test
    fun `地名槽判定 PLACE 家族并回挂地名类型`() {
        val out = typed("曲沃", TypeEvidence(slot = Slot.PLACE))
        assertEquals(BubbleFamily.PLACE, out.family)
        assertEquals(Kind.PLACE, out.kind)
    }

    @Test
    fun `纪年槽判定 ERA 家族；干支与朔望分别回挂对应类型`() {
        val era = typed("鲁隐公元年", TypeEvidence(slot = Slot.DATE))
        assertEquals(BubbleFamily.ERA, era.family)
        assertEquals(Kind.ERA, era.kind)

        val ganzhi = typed("甲子", TypeEvidence(slot = Slot.DATE, ganzhi = true))
        assertEquals(Kind.GANZHI, ganzhi.kind)

        val phase = typed("朔", TypeEvidence(slot = Slot.DATE, phase = true))
        assertEquals(Kind.PHASE, phase.kind)
    }

    @Test
    fun `典故槽判定 ALLUSION 家族`() {
        val out = typed("画蛇添足", TypeEvidence(slot = Slot.ALLUSION, underlined = true))
        assertEquals(BubbleFamily.ALLUSION, out.family)
        assertEquals(Kind.ALLUSION, out.kind)
    }

    @Test
    fun `名物类目证据优先于槽位判定 ARTIFACT 家族`() {
        val out = typed("赤兔马", TypeEvidence(slot = Slot.WORD, artifactCategory = "鸟兽"))
        assertEquals(BubbleFamily.ARTIFACT, out.family)
        assertEquals(Kind.WORD, out.kind)
    }

    @Test
    fun `多字词与单字分别回挂 WORD 与 CHAR`() {
        assertEquals(Kind.WORD, typed("衣裳", TypeEvidence(slot = Slot.WORD)).kind)
        assertEquals(Kind.CHAR, typed("抽", TypeEvidence(slot = Slot.CHAR)).kind)
    }

    @Test
    fun `典故超四字落超长词条出口并带家族与上限`() {
        val out = BubbleTypeClassifier.classify("画蛇添足矣", TypeEvidence(slot = Slot.ALLUSION))
        assertTrue(out is ClassifyOutcome.Overlong)
        val overlong = out as ClassifyOutcome.Overlong
        assertEquals(5, overlong.length)
        assertEquals(BubbleTypeClassifier.ALLUSION_MAX_LEN, overlong.maxLength)
        assertEquals(BubbleFamily.ALLUSION, overlong.family)
    }

    @Test
    fun `名物超五字与多字词超五字均落超长出口`() {
        val artifact = BubbleTypeClassifier.classify("青龙偃月长兵器", TypeEvidence(slot = Slot.WORD, artifactCategory = "器物"))
        assertTrue(artifact is ClassifyOutcome.Overlong)

        val word = BubbleTypeClassifier.classify("一二三四五六", TypeEvidence(slot = Slot.WORD))
        assertTrue(word is ClassifyOutcome.Overlong)
    }

    @Test
    fun `空白词面与典故不足二字落 Invalid 出口`() {
        assertTrue(BubbleTypeClassifier.classify("  ", TypeEvidence(slot = Slot.ALLUSION)) is ClassifyOutcome.Invalid)
        assertTrue(BubbleTypeClassifier.classify("足", TypeEvidence(slot = Slot.ALLUSION)) is ClassifyOutcome.Invalid)
    }
}
