package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import io.legado.app.ui.book.read.ink.InkActionDispatcher
import io.legado.app.help.chrono.ContextAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Q-584 冻结动作契约收束 · 防分叉回归单测（纯 JVM，不依赖 Android / Compose）。
 *
 * 锁定两条收束判据（路线 §三）：
 *  1. 同一动作经「带可选附加字段」与「不带可选附加字段」两种构造口径产出后，
 *     类型完全一致，都是唯一契约 [Action] 及其对应子类——旧链 / 契约链不再是两套类型；
 *  2. [Action.OpenArtifact] 能被契约侧 `when` 显式命中，防止再次出现
 *     「按 is 分支静默不匹配、运行期丢动作」的双轨分叉。
 *
 * 本类不反射取 sealedSubclasses、不整份读源文件 contains；断言锁定构造类型、
 * 字段默认值与分支命中这些代码层稳定不变量。
 */
class ActionContractConsolidationTest {

    @Before
    fun setUp() {
        ContextAnchor.reset()
    }

    /** 分支归类：五子类显式穷尽，不用 `else` 兜底吞掉未知子类。 */
    private fun classify(action: Action): String = when (action) {
        is Action.OpenMap -> "map"
        is Action.OpenPerson -> "person"
        is Action.OpenTimeline -> "timeline"
        is Action.OpenRelation -> "relation"
        is Action.OpenArtifact -> "artifact"
    }

    @Test
    fun `OpenMap 带与不带 placeName 两种构造口径类型一致`() {
        val withName: Action = Action.OpenMap(placeId = "P-1", placeName = "NAME")
        val withoutName: Action = Action.OpenMap(placeId = "P-1")

        assertTrue(withName is Action.OpenMap)
        assertTrue(withoutName is Action.OpenMap)
        assertEquals(Action.OpenMap::class.java, withName::class.java)
        assertEquals(Action.OpenMap::class.java, withoutName::class.java)
        // 缺省可选字段按 null 读取兜底，不抛缺字段异常。
        assertNull((withoutName as Action.OpenMap).placeName)
        assertEquals("NAME", (withName as Action.OpenMap).placeName)
    }

    @Test
    fun `OpenPerson 带与不带 personId 两种构造口径类型一致`() {
        val withId: Action = Action.OpenPerson(name = "N-1", personId = "CBDB-1")
        val withoutId: Action = Action.OpenPerson(name = "N-1")

        assertTrue(withId is Action.OpenPerson)
        assertTrue(withoutId is Action.OpenPerson)
        assertEquals(Action.OpenPerson::class.java, withId::class.java)
        assertEquals(Action.OpenPerson::class.java, withoutId::class.java)
        assertNull((withoutId as Action.OpenPerson).personId)
        assertEquals("CBDB-1", (withId as Action.OpenPerson).personId)
    }

    @Test
    fun `OpenTimeline 带与不带 label 两种构造口径类型一致`() {
        val withLabel: Action = Action.OpenTimeline(year = 618, label = "LABEL")
        val withoutLabel: Action = Action.OpenTimeline(year = 618)

        assertTrue(withLabel is Action.OpenTimeline)
        assertTrue(withoutLabel is Action.OpenTimeline)
        assertEquals(Action.OpenTimeline::class.java, withLabel::class.java)
        assertEquals(Action.OpenTimeline::class.java, withoutLabel::class.java)
        assertNull((withoutLabel as Action.OpenTimeline).label)
        assertEquals("LABEL", (withLabel as Action.OpenTimeline).label)
    }

    @Test
    fun `OpenArtifact 被契约侧 when 显式命中，不再静默分叉`() {
        val artifact: Action = Action.OpenArtifact(artifactId = "ART-1", type = "sword")

        // 防再次分叉：若 OpenArtifact 被复制到另一套类型，本 is 分支不会命中，断言即红。
        assertEquals("artifact", classify(artifact))
        assertTrue(artifact is Action.OpenArtifact)
        assertEquals("ART-1", (artifact as Action.OpenArtifact).artifactId)
        assertEquals("sword", (artifact as Action.OpenArtifact).type)

        // 名物详情 Sheet 消费方尚未接线：分发层路由返 null、chip 置灰，但动作本身不被丢弃。
        assertNull(InkActionDispatcher.route(artifact, ContextAnchor))
        assertFalse(InkActionDispatcher.canDispatch(artifact, ContextAnchor))
    }

    @Test
    fun `五子类均可赋值给唯一契约 Action 父类型`() {
        val actions: List<Action> = listOf(
            Action.OpenMap("P-1"),
            Action.OpenPerson("N-1"),
            Action.OpenTimeline(-722),
            Action.OpenRelation("N-1"),
            Action.OpenArtifact("ART-1", "sword"),
        )
        assertEquals(5, actions.size)
        assertEquals(
            setOf("OpenMap", "OpenPerson", "OpenTimeline", "OpenRelation", "OpenArtifact"),
            actions.map { it::class.simpleName }.toSet(),
        )
    }
}
