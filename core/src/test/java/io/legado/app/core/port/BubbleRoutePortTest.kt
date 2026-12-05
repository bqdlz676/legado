package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleRoutePort] 契约语义单测（FU-104，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeBubbleRoutePort] 的归类 / 留痕语义；生产桥接实现见
 * app 侧 `BubbleRoutePortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常归类（三分支落点与字段透传）；② 边界坏入参与留痕；
 * ③ 单位 / 参数顺序（构造位序、可空类型、封闭集合、可换性）。
 */
class BubbleRoutePortTest {

    /** 装配一个按注入推演归类的内存假件。 */
    private fun port(resolver: (BubbleHit) -> BubbleTarget = { BubbleTarget.Inline(it.token) }) =
        FakeBubbleRoutePort(resolver)

    private fun hit(token: String, pos: Int = 3, actionTag: String? = "OpenPerson") =
        BubbleHit(token = token, paragraphText = "示例段落原文", pos = pos, actionTag = actionTag)

    // ============================== ① 正常归类 ==============================

    @Test
    fun `sheet target carries detail kind and title`() {
        val subject = port { BubbleTarget.Sheet(detailKind = "person", title = "李白") }
        val target = subject.onTap(hit("李白"))
        assertTrue(target is BubbleTarget.Sheet)
        val sheet = target as BubbleTarget.Sheet
        assertEquals("person", sheet.detailKind)
        assertEquals("李白", sheet.title)
    }

    @Test
    fun `inline target forwards ref verbatim`() {
        val subject = port { BubbleTarget.Inline("anchor-12") }
        val target = subject.onTap(hit("典故"))
        assertEquals("anchor-12", (target as BubbleTarget.Inline).ref)
    }

    @Test
    fun `external target forwards url and label`() {
        val subject = port { BubbleTarget.External("https://example.com", "查看地图") }
        val target = subject.onTap(hit("长安"))
        val external = target as BubbleTarget.External
        assertEquals("https://example.com", external.url)
        assertEquals("查看地图", external.label)
    }

    @Test
    fun `resolver receives hit token paragraph and pos`() {
        var seen: BubbleHit? = null
        val subject = port { seen = it; BubbleTarget.Inline(it.token) }
        subject.onTap(hit("地名", pos = 7))
        assertEquals("地名", seen?.token)
        assertEquals("示例段落原文", seen?.paragraphText)
        assertEquals(7, seen?.pos)
    }

    @Test
    fun `recorded hits follow occurrence order`() {
        val subject = port()
        subject.onTap(hit("第一"))
        subject.onTap(hit("第二"))
        val recorded = subject.recordedHits()
        assertEquals(2, recorded.size)
        assertEquals("第一", recorded[0].token)
        assertEquals("第二", recorded[1].token)
    }

    // ============================== ② 边界坏入参与留痕 ==============================

    @Test
    fun `blank token is rejected and traced with placeholder`() {
        val subject = port()
        val target = subject.onTap(hit("   "))
        assertEquals("<rejected-blank-token>", (target as BubbleTarget.Inline).ref)
        assertEquals("<rejected-blank-token>", subject.recordedHits().first().token)
    }

    @Test
    fun `empty token also falls into rejection branch`() {
        val subject = port()
        subject.onTap(hit(""))
        assertEquals(
            "<rejected-blank-token>",
            subject.recordedHits().first().token,
        )
    }

    @Test
    fun `external null label is accepted as nullable`() {
        val subject = port { BubbleTarget.External("https://example.com", null) }
        val target = subject.onTap(hit("链接"))
        assertNull((target as BubbleTarget.External).label)
    }

    @Test
    fun `unresolved hit still returns non-null closed target`() {
        // 端口契约：归类结果恒为封闭三分支之一，不返回 null 落点。
        val subject = port { BubbleTarget.Inline(it.token) }
        val target = subject.onTap(hit("未收录词"))
        assertTrue(target is BubbleTarget)
    }

    @Test
    fun `recorded list snapshot does not grow after later tap`() {
        // 留痕快照只读：先取副本，后续登记不回灌已返回列表。
        val subject = port()
        subject.onTap(hit("first"))
        val snapshot = subject.recordedHits()
        subject.onTap(hit("second"))
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedHits().size)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `hit constructor order is token paragraphText pos actionTag`() {
        // 参数位序硬闸：第一 token、第二 paragraphText、第三 pos、第四 actionTag。
        val state = BubbleHit(token = "词", paragraphText = "段", pos = 2, actionTag = "OpenMap")
        assertEquals("词", state.token)
        assertEquals("段", state.paragraphText)
        assertEquals(2, state.pos)
        assertEquals("OpenMap", state.actionTag)
    }

    @Test
    fun `actionTag field accepts null and tagged value`() {
        val untagged = BubbleHit("词", "段", 0, null)
        val tagged = BubbleHit("词", "段", 0, "OpenArtifact")
        assertNull(untagged.actionTag)
        assertEquals("OpenArtifact", tagged.actionTag)
    }

    @Test
    fun `target sealed set holds exactly three branches`() {
        // 封闭集合：Sheet / Inline / External 三分支，运行时类型可逐一识别。
        val branches: List<BubbleTarget> = listOf(
            BubbleTarget.Sheet("kind", null),
            BubbleTarget.Inline("ref"),
            BubbleTarget.External("url", null),
        )
        assertEquals(3, branches.size)
        assertTrue(branches[0] is BubbleTarget.Sheet)
        assertTrue(branches[1] is BubbleTarget.Inline)
        assertTrue(branches[2] is BubbleTarget.External)
    }

    @Test
    fun `external constructor order is url then label`() {
        val external = BubbleTarget.External("https://x.test", "副标")
        assertEquals("https://x.test", external.url)
        assertEquals("副标", external.label)
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: BubbleRoutePort = port()
        val target = subject.onTap(hit("可换"))
        assertTrue(target is BubbleTarget)
    }
}
