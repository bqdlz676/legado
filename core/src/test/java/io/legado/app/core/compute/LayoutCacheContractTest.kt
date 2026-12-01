package io.legado.app.core.compute

import io.legado.app.core.compute.LayoutCacheDecision.Evicted
import io.legado.app.core.compute.LayoutCacheDecision.Hit
import io.legado.app.core.compute.LayoutCacheDecision.InsufficientData
import io.legado.app.core.compute.LayoutCacheDecision.Miss
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LayoutCacheContract] 排版缓存键与失效决策单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：键全等且两侧未标脏方可命中；任一维度漂移落 [Miss] 并写明
 * 原因；版本回退 / 字段缺失 / 几何非正 / 容量 0 / 批量超限落 [InsufficientData]；
 * 超容量按 LRU 序从头淘汰。每条用例标注「改坏哪条生产规则会让它红」。
 */
class LayoutCacheContractTest {

    /** 夹具快捷构造：默认竖排、字号 18px、版心 720×1080、版本 1、未标脏。 */
    private fun spec(
        chapterId: String = "ch-001",
        contentVersion: Long = 1L,
        fontSize: Float = 18f,
        lineSpacing: Float = 1.2f,
        contentWidth: Float = 720f,
        contentHeight: Float = 1080f,
        fontFamily: String = "SongTi",
        textDirection: TextDirection = TextDirection.Vertical,
        dirty: Boolean = false,
    ): LayoutCacheSpec = LayoutCacheSpec(
        chapterId = chapterId,
        contentVersion = contentVersion,
        fontSize = fontSize,
        lineSpacing = lineSpacing,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        fontFamily = fontFamily,
        textDirection = textDirection,
        dirty = dirty,
    )

    /** 夹具快捷构造现存条目：键由 [spec] 派生，默认与请求规格对齐便于同键命中。 */
    private fun entry(
        spec: LayoutCacheSpec = spec(),
        dirty: Boolean = false,
    ): LayoutCacheEntry = LayoutCacheEntry(
        key = LayoutCacheContract.buildKey(spec),
        dirty = dirty,
    )

    /** 夹具快捷构造缓存快照：默认容量 4，无现存条目。 */
    private fun snapshot(
        capacity: Int = 4,
        entries: List<LayoutCacheEntry> = emptyList(),
    ): CacheSnapshot = CacheSnapshot(capacity = capacity, entries = entries)

    @Test
    fun `同键命中返回现存条目`() {
        // 红点：键全等却判未命中，或命中条目与现存条目脱节，类型 / 条目相等断言会红。
        val stored = entry()
        val result = LayoutCacheContract.resolve(spec(), stored, snapshot(entries = listOf(stored)))
        assertTrue(result is Hit)
        assertEquals(stored, (result as Hit).entry)
    }

    @Test
    fun `字号变化未命中并指明字号维度`() {
        // 红点：字号漂移被复用为命中，或原因未点出字号，类型 / 原因断言会红。
        val result = LayoutCacheContract.resolve(spec(fontSize = 20f), entry(), snapshot())
        assertTrue(result is Miss)
        val miss = result as Miss
        assertTrue(miss.reason.contains("字号"))
        assertEquals(20f, miss.key.fontSize, 0f)
    }

    @Test
    fun `版心宽度变化未命中`() {
        // 红点：版心宽漂移仍判命中，或原因落到字号 / 行距等错误维度，类型 / 原因断言会红。
        val result = LayoutCacheContract.resolve(spec(contentWidth = 800f), entry(), snapshot())
        assertTrue(result is Miss)
        assertTrue((result as Miss).reason.contains("版心"))
    }

    @Test
    fun `版本递增未命中并标注旧结果作废`() {
        // 红点：正文版本递增后旧条目仍被复用，或原因未区分版本递增与规格漂移，断言会红。
        val result = LayoutCacheContract.resolve(
            spec(contentVersion = 2L),
            entry(spec = spec(contentVersion = 1L)),
            snapshot(),
        )
        assertTrue(result is Miss)
        assertTrue((result as Miss).reason.contains("版本递增"))
    }

    @Test
    fun `版本回退拒绝落数据不足`() {
        // 红点：回退被当成正常未命中复用旧条目，或未走封闭数据不足分支，类型断言会红。
        val result = LayoutCacheContract.resolve(
            spec(contentVersion = 1L),
            entry(spec = spec(contentVersion = 2L)),
            snapshot(),
        )
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("回退"))
    }

    @Test
    fun `LRU 淘汰最久未用条目`() {
        // 红点：淘汰次序判反（淘汰最近使用），或淘汰数与溢出量不符，键表断言会红。
        val oldest = entry(spec = spec(chapterId = "ch-old"))
        val recent = entry(spec = spec(chapterId = "ch-recent"))
        val incoming = LayoutCacheContract.buildKey(spec(chapterId = "ch-new"))
        val result = LayoutCacheContract.planEviction(
            capacity = 2,
            entries = listOf(oldest, recent),
            incomingKeys = listOf(incoming),
        )
        assertTrue(result is Evicted)
        val evicted = result as Evicted
        assertEquals(listOf(oldest.key), evicted.keys)
        assertTrue(evicted.reason.contains("LRU"))
    }

    @Test
    fun `容量为零拒绝命中决策与淘汰决策`() {
        // 红点：容量 0 被当成合法缓存继续命中 / 淘汰，两分支类型断言会红。
        val hitResult = LayoutCacheContract.resolve(spec(), entry(), snapshot(capacity = 0))
        assertTrue(hitResult is InsufficientData)
        assertTrue((hitResult as InsufficientData).reason.contains("容量"))

        val evictResult = LayoutCacheContract.planEviction(0, emptyList(), emptyList())
        assertTrue(evictResult is InsufficientData)
        assertTrue((evictResult as InsufficientData).reason.contains("容量"))
    }

    @Test
    fun `章节 id 与字体族空白落数据不足`() {
        // 红点：空白键字段被构造出可用键并走命中 / 空位分支，类型断言会红。
        val noChapter = LayoutCacheContract.resolve(spec(chapterId = "  "), null, snapshot())
        assertTrue(noChapter is InsufficientData)
        assertTrue((noChapter as InsufficientData).reason.contains("章节 id"))

        val noFamily = LayoutCacheContract.resolve(spec(fontFamily = ""), null, snapshot())
        assertTrue(noFamily is InsufficientData)
        assertTrue((noFamily as InsufficientData).reason.contains("字体族"))
    }

    @Test
    fun `脏标记失效：请求侧与缓存侧均未命中`() {
        // 红点：脏标记条目被复用为命中，或两侧脏标记未区分进入原因，类型断言会红。
        val requestDirty = LayoutCacheContract.resolve(spec(dirty = true), entry(), snapshot())
        assertTrue(requestDirty is Miss)
        assertTrue((requestDirty as Miss).reason.contains("脏标记"))

        val entryDirty = LayoutCacheContract.resolve(spec(), entry(dirty = true), snapshot())
        assertTrue(entryDirty is Miss)
        assertTrue((entryDirty as Miss).reason.contains("脏标记"))
    }

    @Test
    fun `批量超限报出本批数量与上限`() {
        // 红点：批量超上限被放行走淘汰，或原因不含本批数量 / 上限，类型 / 原因断言会红。
        val incoming = List(LayoutCacheContract.MAX_BATCH_KEYS + 1) { index ->
            LayoutCacheContract.buildKey(spec(chapterId = "ch-batch-$index"))
        }
        val result = LayoutCacheContract.planEviction(8, emptyList(), incoming)
        assertTrue(result is InsufficientData)
        val reason = (result as InsufficientData).reason
        assertTrue(reason.contains("${incoming.size}"))
        assertTrue(reason.contains("${LayoutCacheContract.MAX_BATCH_KEYS}"))
    }

    @Test
    fun `同规格键稳定相等且指纹一致`() {
        // 红点：同规格两次构造键不相等、哈希不一致，或指纹串随构造次序漂移，断言会红。
        val first = LayoutCacheContract.buildKey(spec())
        val second = LayoutCacheContract.buildKey(spec())
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(first.fingerprint, second.fingerprint)
    }

    @Test
    fun `未命中与数据不足理由均非空`() {
        // 红点：任一失效分支返回空原因 / 空白原因，下游无法回源核对，非空断言会红。
        val cases = listOf(
            LayoutCacheContract.resolve(spec(fontSize = 20f), entry(), snapshot()),
            LayoutCacheContract.resolve(spec(contentVersion = 2L), entry(), snapshot()),
            LayoutCacheContract.resolve(spec(), null, snapshot()),
            LayoutCacheContract.resolve(spec(chapterId = ""), null, snapshot()),
            LayoutCacheContract.resolve(spec(fontSize = 0f), null, snapshot()),
            LayoutCacheContract.planEviction(0, emptyList(), emptyList()),
        )
        for (decision in cases) {
            val reason = when (decision) {
                is Miss -> decision.reason
                is InsufficientData -> decision.reason
                is Hit -> error("本用例不应出现命中态")
                is Evicted -> decision.reason
            }
            assertTrue(reason.isNotBlank())
        }
    }

    @Test
    fun `同输入两次决策确定性一致`() {
        // 红点：同输入重复调用产生不同分支 / 不同原因 / 不同淘汰键表，确定性断言会红。
        val stored = entry()
        val first = LayoutCacheContract.resolve(
            spec(contentVersion = 2L), stored, snapshot(entries = listOf(stored)),
        )
        val second = LayoutCacheContract.resolve(
            spec(contentVersion = 2L), stored, snapshot(entries = listOf(stored)),
        )
        assertEquals(first::class, second::class)
        assertEquals((first as Miss).reason, (second as Miss).reason)

        val old = entry(spec = spec(chapterId = "ch-old"))
        val planFirst = LayoutCacheContract.planEviction(2, listOf(old), listOf(
            LayoutCacheContract.buildKey(spec(chapterId = "ch-a")),
            LayoutCacheContract.buildKey(spec(chapterId = "ch-b")),
        ))
        val planSecond = LayoutCacheContract.planEviction(2, listOf(old), listOf(
            LayoutCacheContract.buildKey(spec(chapterId = "ch-a")),
            LayoutCacheContract.buildKey(spec(chapterId = "ch-b")),
        ))
        assertEquals(planFirst::class, planSecond::class)
        assertEquals((planFirst as Evicted).keys, (planSecond as Evicted).keys)
    }

    @Test
    fun `行距变化未命中`() {
        // 红点：行距漂移被复用，或原因未点出行距维度，类型 / 原因断言会红。
        val result = LayoutCacheContract.resolve(spec(lineSpacing = 1.5f), entry(), snapshot())
        assertTrue(result is Miss)
        assertTrue((result as Miss).reason.contains("行距"))
    }

    @Test
    fun `字体族变化未命中`() {
        // 红点：字体族漂移被复用，或原因未点出字体族维度，类型 / 原因断言会红。
        val result = LayoutCacheContract.resolve(spec(fontFamily = "KaiTi"), entry(), snapshot())
        assertTrue(result is Miss)
        assertTrue((result as Miss).reason.contains("字体族"))
    }

    @Test
    fun `语言方向变化未命中`() {
        // 红点：行序列序漂移被复用，或原因未点出语言方向维度，类型 / 原因断言会红。
        val result = LayoutCacheContract.resolve(
            spec(textDirection = TextDirection.Rtl), entry(), snapshot(),
        )
        assertTrue(result is Miss)
        assertTrue((result as Miss).reason.contains("语言方向"))
    }

    @Test
    fun `容量未满不淘汰条目`() {
        // 红点：余量充足却淘汰现存条目，或返回非空键表，键表 / 原因断言会红。
        val stored = entry()
        val result = LayoutCacheContract.planEviction(
            capacity = 4,
            entries = listOf(stored),
            incomingKeys = listOf(LayoutCacheContract.buildKey(spec(chapterId = "ch-new"))),
        )
        assertTrue(result is Evicted)
        assertTrue((result as Evicted).keys.isEmpty())
        assertTrue((result as Evicted).reason.contains("容量未满"))
    }

    @Test
    fun `版心高度为零拒绝决策`() {
        // 红点：版心高 0 被当成合法几何继续走命中 / 空位分支，类型断言会红。
        val result = LayoutCacheContract.resolve(spec(contentHeight = 0f), null, snapshot())
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("版心高"))
    }
}
