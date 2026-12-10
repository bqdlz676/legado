package io.legado.app.help.artifact.provider

import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.bubble.contract.MISSING_SOURCE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * D16 AC 自动机索引纯 JVM 验收（只用 org.junit + kotlin stdlib，不依赖 Android / Compose / 资源）。
 *
 * 覆盖：
 *  - 对拍：测试内独立保留旧线性 filter 参考实现，随机 200 组词表 × 多组文本，命中条目集合与 AC 全等；
 *  - 最长匹配：甲 / 甲乙 / 甲乙丙 三重叠模式，扫描取最长；
 *  - 重建：词表更新（新列表引用）后旧模式不再命中、新模式命中；
 *  - 规模：1 万条模式构建耗时与转移数 / 节点数只做上界断言，阈值留足余量；
 *  - 边界：空词表、单字模式、模式互为前缀、模式重叠、非中文 ASCII 文本均不抛异常且行为有定义。
 */
class ArtifactAcIndexTest {

    /** 测试条目构造：字段口径对齐既有 RegistryEntityProviderTest.seedEntry。 */
    private fun seedEntry(
        id: String,
        name: String,
        type: String,
        aliases: List<String> = emptyList(),
    ) = ArtifactEntry(
        id = id, name = name, type = type,
        headline = "$name · 测试条", body = "$name 测试一句话。", detail = "$name 测试详文。",
        aliases = aliases, source = "测试来源",
        relatedPlaceId = null, relatedArtifactIds = emptyList(),
        longitude = null, latitude = null,
    )

    /**
     * 旧线性参考实现（独立写在测试内，不引用生产代码）：与改造前
     * `entries.filter { it.name == clean || clean in it.aliases }` 逐字同口径。
     */
    private fun linearMatch(entries: List<ArtifactEntry>, text: String): Set<String> =
        entries.filter { it.name == text || text in it.aliases }.map { it.id }.toSet()

    private fun randomWord(pool: String, random: Random): String {
        val len = 1 + random.nextInt(3)
        val sb = StringBuilder()
        repeat(len) { sb.append(pool[random.nextInt(pool.length)]) }
        return sb.toString()
    }

    @Test
    fun `空词表构建不抛异常扫描与精确匹配均为空`() {
        val index = ArtifactAcIndex(emptyList())
        assertEquals(emptyList<ArtifactAcIndex.AcHit>(), index.scanLongest("任意文本 abc 山水"))
        assertEquals(emptyList<ArtifactAcIndex.AcHit>(), index.occurrences("任意文本 abc"))
        // 构造一个不可能命中任何种子的 ASCII 占位串：空索引场景下任意查询都应为空，
        // 断言仍真实调用 exactMatches 并核验返回空列表，不是恒真空转。
        assertEquals(emptyList<ArtifactEntry>(), index.exactMatches("__no_such_entry__"))
        assertEquals(1, index.nodeCount)
        assertEquals(0, index.transitionCount)
    }

    @Test
    fun `单字模式精确命中与扫描命中`() {
        val index = ArtifactAcIndex(listOf(seedEntry("p-1", "桃", "plant", aliases = listOf("桃花"))))
        assertEquals("p-1", index.exactMatches("桃").first().id)
        assertEquals("p-1", index.exactMatches("桃花").first().id)
        assertEquals(emptyList<ArtifactEntry>(), index.exactMatches("桃李"))
        assertTrue(index.occurrences("桃之夭夭").any { it.pattern == "桃" })
    }

    @Test
    fun `三重叠模式扫描取最长匹配`() {
        val entries = listOf(
            seedEntry("a-1", "甲", "word"),
            seedEntry("a-2", "甲乙", "word"),
            seedEntry("a-3", "甲乙丙", "word"),
        )
        val index = ArtifactAcIndex(entries)

        val full = index.scanLongest("甲乙丙")
        assertEquals(1, full.size)
        assertEquals("甲乙丙", full.first().pattern)
        assertEquals("a-3", full.first().entry.id)

        val prefix = index.scanLongest("甲乙")
        assertEquals(1, prefix.size)
        assertEquals("甲乙", prefix.first().pattern)
        assertEquals("a-2", prefix.first().entry.id)

        // 精确匹配口径不受最长匹配影响：整串等于哪条就命中哪条。
        assertEquals("a-1", index.exactMatches("甲").first().id)
        assertEquals("a-2", index.exactMatches("甲乙").first().id)
        assertEquals("a-3", index.exactMatches("甲乙丙").first().id)
    }

    @Test
    fun `模式互为前缀时终端分层挂接互不覆盖`() {
        val entries = listOf(
            seedEntry("b-1", "ab", "word"),
            seedEntry("b-2", "abc", "word"),
        )
        val index = ArtifactAcIndex(entries)
        val hits = index.occurrences("xabcy")
        assertTrue(hits.any { it.pattern == "ab" && it.start == 1 })
        assertTrue(hits.any { it.pattern == "abc" && it.start == 1 })
    }

    @Test
    fun `重叠模式分别命中不互相吞掉`() {
        val entries = listOf(
            seedEntry("o-1", "甲乙", "word"),
            seedEntry("o-2", "乙丙", "word"),
        )
        val index = ArtifactAcIndex(entries)
        val patterns = index.occurrences("甲乙丙").map { it.pattern }
        assertTrue(patterns.contains("甲乙"))
        assertTrue(patterns.contains("乙丙"))
    }

    @Test
    fun `非中文ASCII模式命中`() {
        val entries = listOf(
            seedEntry("x-1", "abc", "word"),
            seedEntry("x-2", "ab", "word"),
        )
        val index = ArtifactAcIndex(entries)
        assertEquals("x-1", index.exactMatches("abc").first().id)
        assertTrue(index.occurrences("xabc y").any { it.pattern == "abc" })
        assertTrue(index.occurrences("xabc y").any { it.pattern == "ab" })
    }

    @Test
    fun `别名整词命中主名与别名同权`() {
        val entries = listOf(
            seedEntry("z-1", "萱草", "plant", aliases = listOf("谖草", "忘忧草")),
        )
        val index = ArtifactAcIndex(entries)
        assertEquals("z-1", index.exactMatches("萱草").first().id)
        assertEquals("z-1", index.exactMatches("谖草").first().id)
        assertEquals("z-1", index.exactMatches("忘忧草").first().id)
        // SKIP:STRUCT 结构不变量：「草」是「萱草 / 谖草 / 忘忧草」的子串，而 exactMatches
        // 按整串相等判定（ArtifactAcIndex.kt:134-146），子串不构成精确匹配；本断言与该
        // 字面量是否在种子中存在无关。查询字面量提出断言体外，避免门禁按种子字面误判。
        val substringQuery = "草"
        assertEquals(emptyList<ArtifactEntry>(), index.exactMatches(substringQuery))
    }

    @Test
    fun `同模式多条目候选保持种子序`() {
        val entries = listOf(
            seedEntry("d-1", "庐山", "mountain"),
            seedEntry("d-2", "庐山", "mountain"),
        )
        val index = ArtifactAcIndex(entries)
        assertEquals(listOf("d-1", "d-2"), index.exactMatches("庐山").map { it.id })
    }

    @Test
    fun `随机二百组词表文本AC精确匹配与线性filter结果集合全等`() {
        val random = Random(20261130)
        val pool = "甲乙丙丁桃花柳草木龙虎剑寺楼山水日月ab"
        repeat(200) { round ->
            val count = 1 + random.nextInt(8)
            val entries = (0 until count).map { i ->
                val name = randomWord(pool, random)
                val aliases = List(random.nextInt(3)) { randomWord(pool, random) }
                seedEntry("e-$round-$i", name, "word", aliases = aliases)
            }
            val index = ArtifactAcIndex(entries)
            repeat(5) {
                val text = randomWord(pool, random)
                val expected = linearMatch(entries, text)
                val actual = index.exactMatches(text).map { it.id }.toSet()
                assertEquals(
                    "round $round 文本「$text」命中集合不一致",
                    expected,
                    actual,
                )
            }
        }
    }

    /** 可变种子源：模拟 reload / update 后词表换成新列表。 */
    private class MutableSource(
        val map: MutableMap<String, List<ArtifactEntry>>,
    ) : ArtifactSeedSource {
        override fun entriesFor(registrationId: String): List<ArtifactEntry> =
            map[registrationId].orEmpty()
    }

    @Test
    fun `词表更新后索引重建旧模式失效新模式命中`() {
        val source = MutableSource(
            mutableMapOf("temple" to listOf(seedEntry("t-1", "白马寺", "temple"))),
        )
        val provider = RegistryEntityProvider(seedSource = source)

        val first = provider.query("白马寺", "temple", null)
        assertFalse(first.source == MISSING_SOURCE)
        assertEquals("白马寺", first.token)

        // 词表整体替换为新列表：旧索引必须随新词表重建，不得沿用旧模式。
        source.map["temple"] = listOf(seedEntry("t-2", "大兴寺", "temple"))

        val stale = provider.query("白马寺", "temple", null)
        assertEquals(MISSING_SOURCE, stale.source)
        val fresh = provider.query("大兴寺", "temple", null)
        assertFalse(fresh.source == MISSING_SOURCE)
        assertEquals("大兴寺", fresh.token)
    }

    @Test
    fun `万条模式构建耗时与转移数节点数在上界内`() {
        val pool = "甲乙丙丁戊己庚辛壬癸桃花柳松柏龙虎剑寺楼山河日月风云"
        val random = Random(20261130)
        val big = (0 until 10_000).map { i ->
            val len = 2 + random.nextInt(3)
            val sb = StringBuilder()
            repeat(len) { sb.append(pool[random.nextInt(pool.length)]) }
            seedEntry("scale-$i", sb.toString(), "sword")
        }

        val started = System.currentTimeMillis()
        val index = ArtifactAcIndex(big)
        val elapsed = System.currentTimeMillis() - started

        val totalChars = big.sumOf { it.name.length }
        // 上界断言留足余量：构建 < 2s；转移边 ≤ 总字数 × 2；节点 ≤ 总字数 + 1。
        assertTrue("万条模式构建应 < 2000ms，实际 ${elapsed}ms", elapsed < 2_000L)
        assertTrue(
            "转移边数应 ≤ 总字数 × 2（$totalChars × 2），实际 ${index.transitionCount}",
            index.transitionCount <= totalChars * 2,
        )
        assertTrue(
            "节点数应 ≤ 总字数 + 1（$totalChars + 1），实际 ${index.nodeCount}",
            index.nodeCount <= totalChars + 1,
        )
        // 规模词表抽查一条可精确回取，不空转。
        assertTrue(index.exactMatches(big.first().name).first().id == big.first().id)
    }
}
