package io.legado.app.core.dedupe

import io.legado.app.core.dedupe.ContentFingerprint.DedupeDecision
import io.legado.app.core.dedupe.ContentFingerprint.LibraryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * [ContentFingerprint] 章节正文内容指纹去重纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：2-gram + FNV-1a 64 位位加权 simhash；距离 0 完全重复、
 * ≤3 近重复（附距离与差异 gram 数）、>3 新增；同距选库中原序号小者；空正文 / 去噪后空
 * 落无正文态；过短仍返指纹；库超量拒绝；库内 id 重复整版拒绝；同输入确定性、不同输入
 * 不同指纹；中文 / 英文各一条；hex 固定 16 位；全角半角字母数字差异敏感。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class ContentFingerprintTest {

    /** 基线长文（重复三遍稳定位权）：去噪后 99 字，作为库内保留项。 */
    private val chapterA: String =
        "话说那大汉手提青龙偃月刀跨上赤兔马出了辕门往汜水关而去一路烟尘滚滚".repeat(3)

    /** 近重复变体：基线第 4 字「大」改「天」，其余逐字相同；参考实现预判距离 1、差异 gram 数 12。 */
    private val chapterNear: String =
        ("话说那" + "天" + "汉手提青龙偃月刀跨上赤兔马出了辕门往汜水关而去一路烟尘滚滚").repeat(3)

    /** 大改无关文：与基线措辞全换；参考实现预判距离 20，超阈值判新增。 */
    private val chapterUnrelated: String =
        "春日里桃花开满南山脚下渔夫撒网渡过烟波晚霞染红了半壁江水渔歌互答".repeat(3)

    /** 仅空白 / 标点不同的基线变体：去噪后应与基线逐位同指纹。 */
    private val chapterPunct: String =
        "   话说，那大汉手提青龙偃月刀，跨上赤兔马，出了辕门！往汜水关而去——一路烟尘滚滚。".repeat(3)

    /** 英文长句：验证拉丁字母分词与指纹双形态在英文语料上同样成立。 */
    private val chapterEnglish: String =
        "The quick brown fox jumps over the lazy dog near the quiet river bank at dusk"

    /** 全角数字串；与半角版应被视为不同字符，指纹敏感区分。 */
    private val fullWidthDigits: String = "１２３４５六七八九"

    /** 半角数字串；与全角版对照。 */
    private val halfWidthDigits: String = "12345六七八九"

    /** 全角字母串；与半角版应被视为不同字符，指纹敏感区分。 */
    private val fullWidthLetters: String = "ＡＢＣdefghi"

    /** 半角字母串；与全角版对照。 */
    private val halfWidthLetters: String = "ABCdefghi"

    /** 过短样本：去噪后 9 字，短于下限 16，落过短态但仍出指纹。 */
    private val shortBody: String = "短短一章不足十六字"

    /** 纯标点 / 空白样本：去噪后为空，落无正文态。 */
    private val punctuationOnly: String = "，！？ 、"

    /** 构造库条目；id 由调用方给出，正文不含标题。 */
    private fun entry(id: String, body: String): LibraryEntry = LibraryEntry(id, body)

    @Test
    fun `相同正文判完全重复距离为零并回传保留项留痕`() {
        // 红点：距离判定把 0 误归近重复，或命中留痕丢 id / 序号，本用例状态与距离断言会红。
        val library = listOf(entry("ch-0", chapterA))
        val decision = ContentFingerprint.dedupe(chapterA, library)
        assertEquals(true, decision is DedupeDecision.ExactDuplicate)
        val exact = decision as DedupeDecision.ExactDuplicate
        assertEquals("ch-0", exact.match.retainedId)
        assertEquals(0, exact.match.libraryIndex)
        assertEquals(0, exact.match.hammingDistance)
        assertEquals(0, exact.match.gramDiffCount)
        assertEquals(ContentFingerprint.fingerprint(chapterA).value, exact.fingerprint.value)
        assertEquals(16, exact.fingerprint.valueHex.length)
    }

    @Test
    fun `改一字判近重复并附汉明距离与差异gram数`() {
        // 红点：近重复阈值放宽到把大改也收进来，或距离 / gram 差留痕丢失，本用例距离断言会红。
        val library = listOf(entry("ch-0", chapterA))
        val decision = ContentFingerprint.dedupe(chapterNear, library)
        assertEquals(true, decision is DedupeDecision.NearDuplicate)
        val near = decision as DedupeDecision.NearDuplicate
        assertEquals("ch-0", near.match.retainedId)
        assertEquals(0, near.match.libraryIndex)
        assertEquals(1, near.match.hammingDistance)
        assertEquals(12, near.match.gramDiffCount)
        assertEquals(true, near.match.hammingDistance in 1..ContentFingerprint.NEAR_DUP_MAX_DISTANCE)
    }

    @Test
    fun `大改正文判新增不并入库内条目`() {
        // 红点：相似度口径过松把无关文判成近重复，本用例 NewChapter 断言会红。
        val library = listOf(entry("ch-0", chapterA))
        val decision = ContentFingerprint.dedupe(chapterUnrelated, library)
        assertEquals(true, decision is DedupeDecision.NewChapter)
        val added = decision as DedupeDecision.NewChapter
        assertEquals(ContentFingerprint.fingerprint(chapterUnrelated).value, added.fingerprint.value)
    }

    @Test
    fun `空白与标点不影响指纹`() {
        // 红点：去噪时误把标点参与哈希，或空白改变 gram 切分，本用例双形态相等断言会红。
        val baseline = ContentFingerprint.fingerprint(chapterA)
        val punctuated = ContentFingerprint.fingerprint(chapterPunct)
        assertEquals(baseline.value, punctuated.value)
        assertEquals(baseline.valueHex, punctuated.valueHex)
    }

    @Test
    fun `多项同距命中选库中原序号小者`() {
        // 红点：择优改成取后到者或按 id 字典序，本用例保留项序号 / id 断言会红。
        val library = listOf(entry("first", chapterA), entry("second", chapterA))
        val decision = ContentFingerprint.dedupe(chapterA, library)
        assertEquals(true, decision is DedupeDecision.ExactDuplicate)
        val exact = decision as DedupeDecision.ExactDuplicate
        assertEquals("first", exact.match.retainedId)
        assertEquals(0, exact.match.libraryIndex)
    }

    @Test
    fun `空正文落无正文态且不产指纹`() {
        // 红点：空串被兜底成零指纹新增态，本用例状态与指纹空断言会红。
        val decision = ContentFingerprint.dedupe("", emptyList())
        assertEquals(true, decision is DedupeDecision.NoBody)
        assertEquals(null, decision.fingerprint)
    }

    @Test
    fun `去噪后全为标点空白落无正文态`() {
        // 红点：标点被当成有效字符参与指纹，本用例 NoBody 断言会红。
        val decision = ContentFingerprint.dedupe(punctuationOnly, emptyList())
        assertEquals(true, decision is DedupeDecision.NoBody)
        assertEquals(null, decision.fingerprint)
    }

    @Test
    fun `过短正文落过短态仍返回双形态指纹`() {
        // 红点：过短被静默并入新增态，或指纹一并丢弃，本用例状态 / 长度 / hex 断言会红。
        val decision = ContentFingerprint.dedupe(shortBody, emptyList())
        assertEquals(true, decision is DedupeDecision.TooShort)
        val short = decision as DedupeDecision.TooShort
        assertEquals(9, short.cleanedLength)
        assertEquals(16, short.fingerprint.valueHex.length)
        assertNotEquals("0000000000000000", short.fingerprint.valueHex)
    }

    @Test
    fun `库规模超上限落超量拒绝态`() {
        // 红点：超量仍逐条比对，或上限被悄悄抬高，本用例状态与规模断言会红。
        val oversized = List(ContentFingerprint.MAX_LIBRARY_SIZE + 1) { index ->
            entry("ch-$index", chapterA)
        }
        val decision = ContentFingerprint.dedupe(chapterA, oversized)
        assertEquals(true, decision is DedupeDecision.LibraryOverflow)
        val overflow = decision as DedupeDecision.LibraryOverflow
        assertEquals(ContentFingerprint.MAX_LIBRARY_SIZE + 1, overflow.size)
        assertEquals(null, decision.fingerprint)
    }

    @Test
    fun `库内重复id整版拒绝并列重复标识`() {
        // 红点：重复 id 被静默去重后继续比对，本用例 DuplicateLibraryId 断言会红。
        val library = listOf(entry("dup", chapterA), entry("dup", chapterUnrelated))
        val decision = ContentFingerprint.dedupe(chapterA, library)
        assertEquals(true, decision is DedupeDecision.DuplicateLibraryId)
        val bad = decision as DedupeDecision.DuplicateLibraryId
        assertEquals(listOf("dup"), bad.duplicatedIds)
        assertEquals(null, decision.fingerprint)
    }

    @Test
    fun `同一正文两次指纹逐位一致`() {
        // 红点：哈希混入随机态 / 平台 hashCode，两次结果漂移，本用例相等断言会红。
        val first = ContentFingerprint.fingerprint(chapterA)
        val second = ContentFingerprint.fingerprint(chapterA)
        assertEquals(first.value, second.value)
        assertEquals(first.valueHex, second.valueHex)
    }

    @Test
    fun `不同正文指纹不同`() {
        // 红点：哈希退化到常量或粒度过粗，不同文本撞同一指纹，本用例不等断言会红。
        val left = ContentFingerprint.fingerprint(chapterA)
        val right = ContentFingerprint.fingerprint(chapterUnrelated)
        assertNotEquals(left.value, right.value)
        assertNotEquals(left.valueHex, right.valueHex)
    }

    @Test
    fun `中文正文指纹十六进制固定十六位`() {
        // 红点：hex 补零 / 位宽口径漂移，长度断言会红。
        val fp = ContentFingerprint.fingerprint(chapterA)
        assertEquals(16, fp.valueHex.length)
        assertEquals(fp.value.toULong().toString(16).padStart(16, '0'), fp.valueHex)
    }

    @Test
    fun `英文正文出指纹且十六进制固定十六位`() {
        // 红点：拉丁字母分词 / 哈希在英文语料上崩成零指纹，长度与非零断言会红。
        val fp = ContentFingerprint.fingerprint(chapterEnglish)
        assertEquals(16, fp.valueHex.length)
        assertNotEquals("0000000000000000", fp.valueHex)
        assertEquals(fp.value, ContentFingerprint.fingerprint(chapterEnglish).value)
    }

    @Test
    fun `全角数字与半角数字指纹敏感区分`() {
        // 红点：归一化把全角数字折叠成半角，二者指纹撞同，本用例不等断言会红。
        val full = ContentFingerprint.fingerprint(fullWidthDigits)
        val half = ContentFingerprint.fingerprint(halfWidthDigits)
        assertNotEquals(full.value, half.value)
        assertNotEquals(full.valueHex, half.valueHex)
    }

    @Test
    fun `全角字母与半角字母指纹敏感区分`() {
        // 红点：归一化把全角字母折叠成半角，二者指纹撞同，本用例不等断言会红。
        val full = ContentFingerprint.fingerprint(fullWidthLetters)
        val half = ContentFingerprint.fingerprint(halfWidthLetters)
        assertNotEquals(full.value, half.value)
        assertNotEquals(full.valueHex, half.valueHex)
    }

    @Test
    fun `空库新章落新增态并返回指纹`() {
        // 红点：空库被兜底成无正文 / 过短态，本用例 NewChapter 断言会红。
        val decision = ContentFingerprint.dedupe(chapterA, emptyList())
        assertEquals(true, decision is DedupeDecision.NewChapter)
        val added = decision as DedupeDecision.NewChapter
        assertEquals(ContentFingerprint.fingerprint(chapterA).value, added.fingerprint.value)
    }
}
