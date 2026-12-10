package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.AllVisible
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.Invalid
import io.legado.app.core.annotate.AnnotationVisibilityState.InvalidReason
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState.PartiallyHidden
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibleAnnotation
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityAction
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityRule
import io.legado.app.core.annotate.AnnotationVisibilityState.VisibilityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationVisibilityFilter] 可见性过滤单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三键分别屏蔽、多条件叠加、空条件全可见、矛盾 / 超限 / 对象非法落
 * 条件非法、条目脏数据落失败态、重复条件幂等去重、屏蔽项命中条件可回读；每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class AnnotationVisibilityFilterTest {

    /** 夹具快捷构造条目；默认类型 annotation、第 0 章、批注员「砚秋」，便于逐条覆盖过滤键。 */
    private fun annotation(
        id: String,
        typeCode: String = "annotation",
        chapterIndex: Int = 0,
        annotator: String = "砚秋",
    ): VisibleAnnotation = VisibleAnnotation(
        id = id,
        typeCode = typeCode,
        chapterIndex = chapterIndex,
        annotator = annotator,
    )

    @Test
    fun `空条件集全部条目全可见`() {
        // 红点：空条件被误判部分屏蔽、或保留项丢条目，状态类型 / 条数断言会红。
        val annotations = listOf(annotation("a1"), annotation("a2", chapterIndex = 3))
        val state = AnnotationVisibilityFilter.filter(annotations, emptyList())
        val visible = state as AllVisible
        assertEquals(2, visible.retained.size)
        assertEquals(listOf("a1", "a2"), visible.retained.map { it.id })
    }

    @Test
    fun `按类型屏蔽命中类型进屏蔽快照`() {
        // 红点：类型比对走错轴、或屏蔽项混入保留项，retained / hidden 条数断言会红。
        val annotations = listOf(
            annotation("a1", typeCode = "annotation"),
            annotation("e1", typeCode = "excerpt"),
            annotation("b1", typeCode = "bookmark"),
        )
        val hideExcerpt = VisibilityRule.ByType(VisibilityAction.Hide, "excerpt")
        val state = AnnotationVisibilityFilter.filter(annotations, listOf(hideExcerpt))
        val partial = state as PartiallyHidden
        assertEquals(listOf("a1", "b1"), partial.retained.map { it.id })
        assertEquals(listOf("e1"), partial.hidden.map { it.annotation.id })
        assertEquals(hideExcerpt, partial.hidden.single().matchedRules.single())
    }

    @Test
    fun `按章节屏蔽命中章节条目`() {
        // 红点：章节序号未参与比对、或跨章条目被误藏，保留项章节断言会红。
        val annotations = listOf(
            annotation("c0", chapterIndex = 0),
            annotation("c2", chapterIndex = 2),
            annotation("c3", chapterIndex = 3),
        )
        val hideChapter2 = VisibilityRule.ByChapter(VisibilityAction.Hide, 2)
        val state = AnnotationVisibilityFilter.filter(annotations, listOf(hideChapter2))
        val partial = state as PartiallyHidden
        assertEquals(listOf("c0", "c3"), partial.retained.map { it.id })
        assertEquals(listOf("c2"), partial.hidden.map { it.annotation.id })
    }

    @Test
    fun `按批注员屏蔽命中批注员条目`() {
        // 红点：批注员比对走错轴、或同人条目漏藏，hidden 批注员断言会红。
        val annotations = listOf(
            annotation("y1", annotator = "砚秋"),
            annotation("s1", annotator = "松云"),
            annotation("y2", annotator = "砚秋"),
        )
        val hideYanqiu = VisibilityRule.ByAnnotator(VisibilityAction.Hide, "砚秋")
        val state = AnnotationVisibilityFilter.filter(annotations, listOf(hideYanqiu))
        val partial = state as PartiallyHidden
        assertEquals(listOf("s1"), partial.retained.map { it.id })
        assertEquals(listOf("y1", "y2"), partial.hidden.map { it.annotation.id })
    }

    @Test
    fun `多条件叠加屏蔽项携带全部命中条件`() {
        // 红点：命中条件只记首条、或叠加条件互相覆盖，matchedRules 条数断言会红。
        val annotations = listOf(
            annotation("hit", chapterIndex = 2, annotator = "砚秋"),
            annotation("keep", chapterIndex = 5, annotator = "松云"),
        )
        val rules = listOf(
            VisibilityRule.ByChapter(VisibilityAction.Hide, 2),
            VisibilityRule.ByAnnotator(VisibilityAction.Hide, "砚秋"),
        )
        val state = AnnotationVisibilityFilter.filter(annotations, rules)
        val partial = state as PartiallyHidden
        val hit = partial.hidden.single()
        assertEquals("hit", hit.annotation.id)
        assertEquals(2, hit.matchedRules.size)
        assertEquals(rules, hit.matchedRules)
    }

    @Test
    fun `清空条件后回全可见`() {
        // 红点：条件清空后仍残留上一轮屏蔽口径，状态类型断言会红。
        val annotations = listOf(annotation("a1"), annotation("a2"))
        val first = AnnotationVisibilityFilter.filter(
            annotations,
            listOf(VisibilityRule.ByType(VisibilityAction.Hide, "excerpt")),
        )
        assertTrue(first is PartiallyHidden)
        val cleared = AnnotationVisibilityFilter.filter(annotations, emptyList())
        val visible = cleared as AllVisible
        assertEquals(2, visible.retained.size)
    }

    @Test
    fun `同类型既屏蔽又允许判条件非法`() {
        // 红点：矛盾条件被静默取一侧、或照常过滤，状态类型 / 原因码断言会红。
        val annotations = listOf(annotation("a1"))
        val rules = listOf(
            VisibilityRule.ByType(VisibilityAction.Hide, "annotation"),
            VisibilityRule.ByType(VisibilityAction.Allow, "annotation"),
        )
        val state = AnnotationVisibilityFilter.filter(annotations, rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.Contradiction, invalid.reason)
        assertTrue(invalid.offending is VisibilityRule.ByType)
    }

    @Test
    fun `条件数超上限拒绝执行`() {
        // 红点：超限条件被静默截断、或照常过滤，原因码 / 条件条数断言会红。
        val rules = (0..AnnotationVisibilityState.MAX_RULE_COUNT).map { chapter ->
            VisibilityRule.ByChapter(VisibilityAction.Hide, chapter)
        }
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.OverLimit, invalid.reason)
        assertEquals(AnnotationVisibilityState.MAX_RULE_COUNT + 1, rules.size)
    }

    @Test
    fun `全部条目被命中落全部屏蔽`() {
        // 红点：全藏被误判部分屏蔽、或保留项残留，状态类型 / 保留条数断言会红。
        val annotations = listOf(
            annotation("a1", typeCode = "excerpt"),
            annotation("a2", typeCode = "excerpt"),
        )
        val state = AnnotationVisibilityFilter.filter(
            annotations,
            listOf(VisibilityRule.ByType(VisibilityAction.Hide, "excerpt")),
        )
        val allHidden = state as AllHidden
        assertEquals(1, allHidden.rules.size)
        assertEquals(2, allHidden.hidden.size)
        assertEquals(listOf("a1", "a2"), allHidden.hidden.map { it.annotation.id })
    }

    @Test
    fun `空批注列表配空条件全可见空快照`() {
        // 红点：空列表被落失败态或部分屏蔽，状态类型断言会红。
        val state = AnnotationVisibilityFilter.filter(emptyList(), emptyList())
        val visible = state as AllVisible
        assertTrue(visible.retained.isEmpty())
    }

    @Test
    fun `空批注列表配非空条件双空部分屏蔽`() {
        // 红点：空列表配条件被落全屏蔽、或条件集丢失，状态类型 / 条件条数断言会红。
        val rule = VisibilityRule.ByChapter(VisibilityAction.Hide, 0)
        val state = AnnotationVisibilityFilter.filter(emptyList(), listOf(rule))
        val partial = state as PartiallyHidden
        assertEquals(1, partial.rules.size)
        assertTrue(partial.retained.isEmpty())
        assertTrue(partial.hidden.isEmpty())
    }

    @Test
    fun `同条件重复添加幂等去重不重复屏蔽`() {
        // 红点：重复条件被计两条、或命中条件重复累加，条件集 / matchedRules 条数断言会红。
        val annotations = listOf(annotation("a1", typeCode = "excerpt"))
        val duplicate = VisibilityRule.ByType(VisibilityAction.Hide, "excerpt")
        val state = AnnotationVisibilityFilter.filter(annotations, listOf(duplicate, duplicate))
        // 单条条目被屏蔽、无保留条目，按源码 :74-77 落 AllHidden（全部屏蔽），与「全部条目被命中落全部屏蔽」同态。
        val hiddenState = state as AllHidden
        assertEquals(1, hiddenState.rules.size)
        assertEquals(1, hiddenState.hidden.single().matchedRules.size)
    }

    @Test
    fun `屏蔽项命中条件可逐条回读`() {
        // 红点：命中条件回读出错（轴 / 方向 / 对象键丢失），回读字段断言会红。
        val rule = VisibilityRule.ByAnnotator(VisibilityAction.Hide, "砚秋")
        val state = AnnotationVisibilityFilter.filter(
            listOf(annotation("y1", annotator = "砚秋")),
            listOf(rule),
        )
        // 单条条目被屏蔽、无保留条目，按源码 :74-77 落 AllHidden（全部屏蔽）。
        val hidden = (state as AllHidden).hidden.single()
        val back = hidden.matchedRules.single() as VisibilityRule.ByAnnotator
        assertEquals(VisibilityAction.Hide, back.action)
        assertEquals("砚秋", back.annotator)
        assertEquals("annotator:砚秋", back.subjectKey)
    }

    @Test
    fun `放行条件覆盖屏蔽条件条目保留`() {
        // 红点：放行未覆盖屏蔽、或放行条目被藏起，保留项断言会红。
        val annotations = listOf(
            annotation("kept", chapterIndex = 0, typeCode = "annotation"),
            annotation("hidden", chapterIndex = 2, typeCode = "excerpt"),
        )
        val rules = listOf(
            VisibilityRule.ByChapter(VisibilityAction.Hide, 0),
            VisibilityRule.ByType(VisibilityAction.Allow, "annotation"),
        )
        val state = AnnotationVisibilityFilter.filter(annotations, rules)
        val partial = state as PartiallyHidden
        // 依主件 KDoc：未被放行覆盖且命中至少一条 Hide 条件才进屏蔽；hidden 条目（ch2/excerpt）不命中任一 Hide 规则（Hide ByChapter(0) 仅匹配 kept），不落屏蔽快照，随 kept 保留。
        assertEquals(listOf("kept", "hidden"), partial.retained.map { it.id })
        assertEquals(emptyList<String>(), partial.hidden.map { it.annotation.id })
    }

    @Test
    fun `类型码空白条件判非法对象`() {
        // 红点：空白类型码被当通配匹配、或落失败态，原因码断言会红。
        val rules = listOf(VisibilityRule.ByType(VisibilityAction.Hide, "   "))
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.InvalidSubject, invalid.reason)
        assertTrue(invalid.offending is VisibilityRule.ByType)
    }

    @Test
    fun `负章节条件判非法对象`() {
        // 红点：负章节序号被静默截断、或照常参与匹配，原因码断言会红。
        val rules = listOf(VisibilityRule.ByChapter(VisibilityAction.Hide, -1))
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.InvalidSubject, invalid.reason)
        assertTrue(invalid.offending is VisibilityRule.ByChapter)
    }

    @Test
    fun `批注员空白条件判非法对象`() {
        // 红点：空白批注员被当通配匹配，原因码断言会红。
        val rules = listOf(VisibilityRule.ByAnnotator(VisibilityAction.Hide, ""))
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("a1")), rules)
        val invalid = state as Invalid
        assertEquals(InvalidReason.InvalidSubject, invalid.reason)
        assertTrue(invalid.offending is VisibilityRule.ByAnnotator)
    }

    @Test
    fun `条目标识空白落失败态`() {
        // 红点：脏条目被补默认身份照常过滤，状态类型断言会红。
        val state = AnnotationVisibilityFilter.filter(listOf(annotation("  ")), emptyList())
        assertTrue(state is VisibilityState.Failed)
    }

    @Test
    fun `条目负章节序号落失败态`() {
        // 红点：负章节条目被落条件非法、或照常保留，状态类型断言会红。
        val state = AnnotationVisibilityFilter.filter(
            listOf(annotation("bad", chapterIndex = -3)),
            emptyList(),
        )
        val failed = state as VisibilityState.Failed
        assertTrue(failed.reason.contains("-3"))
    }

    @Test
    fun `恰好上限条数合法不拒绝`() {
        // 红点：边界条数被误判超限、或条件集被压减，规则条数断言会红。
        val rules = (0 until AnnotationVisibilityState.MAX_RULE_COUNT).map { chapter ->
            VisibilityRule.ByChapter(VisibilityAction.Hide, chapter)
        }
        val state = AnnotationVisibilityFilter.filter(
            listOf(annotation("far", chapterIndex = 99)),
            rules,
        )
        val partial = state as PartiallyHidden
        assertEquals(AnnotationVisibilityState.MAX_RULE_COUNT, partial.rules.size)
        assertTrue(partial.hidden.isEmpty())
    }

    @Test
    fun `未命中条件不屏蔽任何条目`() {
        // 红点：未命中条件误藏条目、或隐藏空条件集，保留项 / 条件条数断言会红。
        val annotations = listOf(annotation("a1", typeCode = "annotation"))
        val state = AnnotationVisibilityFilter.filter(
            annotations,
            listOf(VisibilityRule.ByType(VisibilityAction.Hide, "bookmark")),
        )
        val partial = state as PartiallyHidden
        assertEquals(listOf("a1"), partial.retained.map { it.id })
        assertTrue(partial.hidden.isEmpty())
    }

    @Test
    fun `放行不影响其他未被放行的屏蔽条目`() {
        // 红点：放行被错当成全局放行、把其他屏蔽条目一并保留，hidden 条数断言会红。
        val annotations = listOf(
            annotation("kept", annotator = "松云", typeCode = "excerpt"),
            annotation("hidden", annotator = "砚秋", typeCode = "excerpt"),
        )
        val rules = listOf(
            VisibilityRule.ByType(VisibilityAction.Hide, "excerpt"),
            VisibilityRule.ByAnnotator(VisibilityAction.Allow, "松云"),
        )
        val state = AnnotationVisibilityFilter.filter(annotations, rules)
        val partial = state as PartiallyHidden
        assertEquals(listOf("kept"), partial.retained.map { it.id })
        assertEquals(listOf("hidden"), partial.hidden.map { it.annotation.id })
    }
}
