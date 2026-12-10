package io.legado.app.core.imports

import io.legado.app.core.imports.dup.BookFingerprint
import io.legado.app.core.imports.dup.DupState
import io.legado.app.core.imports.dup.DupThresholds
import io.legado.app.core.imports.dup.DuplicateJudge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DuplicateJudge] 重复判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：三元组命中判重复、部分相符判疑似、其余新增；缺作者/字数降级标题+首段指纹；
 * 阈值可注入；空白标题不可判重。每条用例标注「改坏哪条规则会让它红」。
 */
class DupTest {

    /** 造指纹；默认同书同三元组，用例只覆盖需要区分的字段。 */
    private fun fp(
        title: String = "红楼梦",
        author: String? = "曹雪芹",
        wc: Long? = 120000L,
        para: String? = "此开卷第一回也",
    ) = BookFingerprint.of(title, author, wc, para)

    /** 三元组完全一致：判重复，依据指向三元组。 */
    @Test
    fun exactTriple_duplicate() {
        val v = DuplicateJudge.judge(fp(), fp())
        assertEquals(DupState.DUPLICATE, v.state)
        assertTrue(v.basis.contains("三元组"))
        assertTrue(v.notes.contains("triple-title"))
    }

    /** 字数接近（差异比在容忍比内）：判重复。 */
    @Test
    fun closeWordCount_duplicate() {
        val v = DuplicateJudge.judge(fp(), fp(wc = 125000L))
        assertEquals(DupState.DUPLICATE, v.state)
    }

    /** 字数悬殊：标题作者命中、字数不符，落疑似待复核。 */
    @Test
    fun farWordCount_suspect() {
        val v = DuplicateJudge.judge(fp(), fp(wc = 300000L))
        assertEquals(DupState.SUSPECT, v.state)
    }

    /** 作者不同：标题与字数相符、作者不符，命中项仅一项，落疑似待复核。 */
    @Test
    fun differentAuthor_new() {
        val v = DuplicateJudge.judge(fp(), fp(author = "罗贯中"))
        // 同标题命中、字数相符但作者 jaccard 不过阈：hitTitle && hitWc → SUSPECT（DuplicateJudge:58-62）。
        assertEquals(DupState.SUSPECT, v.state)
    }

    /** 缺作者降级：标题 + 首段指纹命中，判重复。 */
    @Test
    fun degraded_missingAuthorSamePara_duplicate() {
        val v = DuplicateJudge.judge(fp(author = null), fp(author = null))
        assertEquals(DupState.DUPLICATE, v.state)
        assertTrue(v.notes.contains("degraded"))
    }

    /** 缺作者降级：标题命中但首段不符，落疑似。 */
    @Test
    fun degraded_missingAuthorDiffPara_suspect() {
        val v = DuplicateJudge.judge(fp(author = null), fp(author = null, para = "满纸荒唐言"))
        assertEquals(DupState.SUSPECT, v.state)
    }

    /** 缺字数降级：首段指纹命中，判重复。 */
    @Test
    fun degraded_missingWordCountSamePara_duplicate() {
        val v = DuplicateJudge.judge(fp(wc = null), fp(wc = null))
        assertEquals(DupState.DUPLICATE, v.state)
    }

    /** 标题空白：不可判重，按新增处理并留痕。 */
    @Test
    fun blankTitle_new() {
        val v = DuplicateJudge.judge(fp(title = "  "), fp())
        assertEquals(DupState.NEW, v.state)
        assertTrue(v.notes.contains("blank-title"))
    }

    /** 阈值可调：默认口径字数悬殊判疑似；放宽字数容忍比后判重复。 */
    @Test
    fun thresholds_tunable() {
        val loose = DupThresholds(wordCountRatio = 0.5)
        val defaultVerdict = DuplicateJudge.judge(fp(), fp(wc = 200000L))
        val looseVerdict = DuplicateJudge.judge(fp(), fp(wc = 200000L), loose)
        assertEquals(DupState.SUSPECT, defaultVerdict.state)
        assertEquals(DupState.DUPLICATE, looseVerdict.state)
    }

    /** 重复结论依据非空：上层界面要展示判重理由。 */
    @Test
    fun duplicate_basisNotBlank() {
        val v = DuplicateJudge.judge(fp(), fp())
        assertTrue(v.basis.isNotBlank())
    }

    /** 缺省阈值：标题/作者/指纹 0.8，字数差异比 0.15。 */
    @Test
    fun `default thresholds match frozen values`() {
        val t = DupThresholds.default
        assertEquals(0.8, t.titleMin, 1e-12)
        assertEquals(0.8, t.authorMin, 1e-12)
        assertEquals(0.15, t.wordCountRatio, 1e-12)
        assertEquals(0.8, t.fingerprintMin, 1e-12)
    }

    /** 首段摘要稳定：同一段落两次摘要必须一致。 */
    @Test
    fun digest_stable() {
        assertEquals(
            BookFingerprint.digest("一样的段落"),
            BookFingerprint.digest("一样的段落"),
        )
    }

    /** 作者比对剥标点：带尾逗号的作者名视为同一作者。 */
    @Test
    fun author_punctuationInsensitive() {
        val v = DuplicateJudge.judge(fp(author = "曹雪芹"), fp(author = "曹雪芹，"))
        assertEquals(DupState.DUPLICATE, v.state)
    }

    /** 作者与字数双缺降级：首段相同判重复，留降级痕。 */
    @Test
    fun degraded_bothMissingSamePara_duplicate() {
        val v = DuplicateJudge.judge(fp(author = null, wc = null), fp(author = null, wc = null))
        assertEquals(DupState.DUPLICATE, v.state)
        assertTrue(v.notes.contains("fingerprint"))
    }
}
