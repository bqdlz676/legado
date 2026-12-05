package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationSearchState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.Hit
import io.legado.app.core.annotate.AnnotationSearchState.MAX_ANNOTATION_TEXT_LENGTH
import io.legado.app.core.annotate.AnnotationSearchState.MAX_RESULTS
import io.legado.app.core.annotate.AnnotationSearchState.MIN_KEYWORD_LENGTH
import io.legado.app.core.annotate.AnnotationSearchState.MatchField
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.NoHit
import io.legado.app.core.annotate.AnnotationSearchState.SearchState.Rejected
import io.legado.app.core.annotate.AnnotationSearchState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationSearcher] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnnotationSearcher] / [AnnotationSearchState] 既有公开入口
 * 未被既有 [AnnotationSearcherTest] 钉死的决策分支逐条钉住；类名前缀 AnnotatePin2 与 WB203 的
 * AnnotatePin 系列区分。每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量
 * 无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔既有覆盖（普通单测，本件不重复）〕单 / 多条命中、大小写不敏感、中文子串、无命中回传词、三类拒绝、
 * 上限截断总数与丢弃条数、三级排序键、幂等、片段半开区间下标、重叠位置各自成条、截断后仍有序。
 *
 * 〔本件补钉〕关键词去空白后匹配、最短长度等值放行、文本上限等值放行、超限空白标识回 null、
 * 引文与笔记双字段分别扫描、无命中回传原始未裁剪关键词、首条超限条目指认、冻结常量。
 */
class AnnotatePin2SearcherContractTest {

    /** 夹具快捷构造条目；默认引文空、笔记空、时间戳 0。 */
    private fun entry(
        id: String,
        quote: String = "",
        note: String = "",
        createdAt: Long = 0L,
    ): AnnotationEntry = AnnotationEntry(
        id = id,
        quoteText = quote,
        noteText = note,
        createdAt = createdAt,
    )

    // ---- 边界值：关键词去空白 ----

    /** 关键词两侧空白先裁剪再匹配；裁剪被跳过会把带空格查询判成空白 / 过短拒绝而红。 */
    @Test
    fun pin_keywordSurroundingWhitespace_trimmedThenMatched() {
        // AnnotationSearcher.kt:52 keyword.trim() 后再做长度与小写化比对
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风明月")),
            keyword = " 松风 ",
        )
        val hit = state as Hit
        assertEquals(1, hit.totalCount)
        assertEquals("a1", hit.matches.single().entry.id)
    }

    // ---- 边界值：最短长度等值放行 ----

    /** 关键词长度恰为最短长度 2 放行；闸判成 < 2 会把等值查询误拒而红。 */
    @Test
    fun pin_keywordExactlyMinLengthAccepted() {
        // AnnotationSearcher.kt:54 trimmedKeyword.length < MIN_KEYWORD_LENGTH 才拒绝，等值放行
        // AnnotationSearchState.kt:34 MIN_KEYWORD_LENGTH = 2（兜底取值：规格未载明关键词最短长度）
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风明月")),
            keyword = "松风",
        )
        assertTrue(state is Hit)
        assertEquals(1, (state as Hit).totalCount)
    }

    // ---- 边界值：文本上限等值放行 ----

    /** 引文 + 笔记合计恰为文本上限 2000 字放行；按 > 上限截断会把等值条目误拒而红。 */
    @Test
    fun pin_textLengthExactlyMaxAccepted() {
        // AnnotationSearcher.kt:63 entryTextLength > MAX_ANNOTATION_TEXT_LENGTH 才拒绝，等值不触发
        // AnnotationSearchState.kt:42 MAX_ANNOTATION_TEXT_LENGTH = 2000（兜底取值：规格未载明单条文本上限）
        val filler = "字".repeat(MAX_ANNOTATION_TEXT_LENGTH / 2)
        val state = AnnotationSearcher.search(
            entries = listOf(entry("ok1", quote = filler, note = filler)),
            keyword = "字字",
        )
        assertTrue(state is Hit)
        assertEquals(1, (state as Hit).matches.size)
    }

    // ---- 拒绝分支：超限条目空白标识回 null ----

    /** 超限条目标识空白时 offendingId 回 null；强制回显空串会让标识断言红。 */
    @Test
    fun pin_textTooLongBlankId_offendingIdNull() {
        // AnnotationSearcher.kt:68 offendingId = overLimit.id.ifBlank { null }
        val state = AnnotationSearcher.search(
            entries = listOf(entry(id = "", note = "字".repeat(MAX_ANNOTATION_TEXT_LENGTH + 1))),
            keyword = "字字",
        )
        val rejected = state as Rejected
        assertEquals(RejectReason.TextTooLong, rejected.reason)
        assertNull(rejected.offendingId)
    }

    // ---- 双字段扫描：引文与笔记分别成片段 ----

    /** 同一关键词在引文与笔记各命中一次，片段按字段分别记录；跨字段串片段会让字段标识断言红。 */
    @Test
    fun pin_quoteAndNoteBothScanned_splitByField() {
        // AnnotationSearcher.kt:74 引文字段 collectSnippets(quoteText, MatchField.Quote, ...)
        // AnnotationSearcher.kt:75 笔记字段 collectSnippets(noteText, MatchField.Note, ...)
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风", note = "松风")),
            keyword = "松风",
        )
        val matched = (state as Hit).matches.single()
        assertEquals(2, matched.hitCount)
        assertEquals(MatchField.Quote, matched.snippets[0].field)
        assertEquals(MatchField.Note, matched.snippets[1].field)
    }

    // ---- 无命中：回传原始未裁剪关键词 ----

    /** 无命中态回传原始关键词（含两侧空白）；裁剪后回传会让回传词断言红。 */
    @Test
    fun pin_noHitEchoesRawKeywordUntrimmed() {
        // AnnotationSearcher.kt:85 NoHit(keyword = keyword)，回传入参原始词，不在此裁剪
        val state = AnnotationSearcher.search(
            entries = listOf(entry("a1", quote = "松风")),
            keyword = " 清泉 ",
        )
        assertEquals(" 清泉 ", (state as NoHit).keyword)
    }

    // ---- 拒绝分支：首条超限条目被指认 ----

    /** 多条超限时指认首条超限条目；指认成末条或有效条目会让标识断言红。 */
    @Test
    fun pin_firstOverLimitEntryReported() {
        // AnnotationSearcher.kt:63 entries.firstOrNull { 文本超限 } 取首条超限条目
        val state = AnnotationSearcher.search(
            entries = listOf(
                entry("ok1", quote = "松风"),
                entry("bad2", note = "字".repeat(MAX_ANNOTATION_TEXT_LENGTH + 1)),
                entry("bad3", note = "字".repeat(MAX_ANNOTATION_TEXT_LENGTH + 1)),
            ),
            keyword = "松风",
        )
        val rejected = state as Rejected
        assertEquals(RejectReason.TextTooLong, rejected.reason)
        assertEquals("bad2", rejected.offendingId)
    }

    // ---- 冻结常量 ----

    /** 检索阈值沿用既有实现，钉当前取值防漂移；规格无条目，取值理由见状态件 KDoc。 */
    @Test
    fun pin_frozenConstants() {
        // AnnotationSearchState.kt:34 MIN_KEYWORD_LENGTH = 2（兜底取值：规格未载明关键词最短长度）
        assertEquals(2, MIN_KEYWORD_LENGTH)
        // AnnotationSearchState.kt:42 MAX_ANNOTATION_TEXT_LENGTH = 2000（兜底取值：规格未载明单条文本上限）
        assertEquals(2000, MAX_ANNOTATION_TEXT_LENGTH)
        // AnnotationSearchState.kt:50 MAX_RESULTS = 50（兜底取值：规格未载明结果条数上限）
        assertEquals(50, MAX_RESULTS)
    }

    // ---- 幂等与确定序 ----

    /** 同输入两次检索结果一致；三级排序键完全确定，不依赖 hash 序或内部可变状态。 */
    @Test
    fun pin_idempotentDeterministicOrder() {
        // AnnotationSearcher.kt:21-22 三级键全部确定，同一输入两次调用结果一致
        // AnnotationSearcher.kt:137-139 ORDER：命中次数降序 → 时间倒序 → id 字典序升序
        val entries = listOf(
            entry("b2", quote = "山山山", createdAt = 100L),
            entry("a1", quote = "山山", createdAt = 100L),
            entry("c3", note = "山山山", createdAt = 200L),
        )
        val first = AnnotationSearcher.search(entries = entries, keyword = "山山")
        val second = AnnotationSearcher.search(entries = entries, keyword = "山山")
        assertEquals(first.toString(), second.toString())
        assertEquals(listOf("c3", "b2", "a1"), (second as Hit).matches.map { it.entry.id })
    }
}
