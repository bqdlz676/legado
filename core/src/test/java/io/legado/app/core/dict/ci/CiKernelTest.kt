package io.legado.app.core.dict.ci

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

/**
 * 词条查询内核单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：LDIC 头校验通过、格式不支持不崩、缺件空库留痕、精确查命中 / 未命中、
 * 前缀表路由与退化扫描、拼音主音优先、统计与输入一致；每条用例标注「改坏哪条规则会红」。
 */
class CiKernelTest {

    private val zhPath = CiStore.ZH_CI_PATH
    private val pyPath = CiStore.PINYIN_PATH
    private val prefixPath = CiStore.PREFIX_PATH

    /** 内存假源：按 relPath 给字节数组；未登记路径返 null，模拟缺件。 */
    private fun loader(blobs: Map<String, ByteArray?>): (String) -> ByteArray? =
        { path -> blobs[path] }

    /** 按 LDIC 布局打包记录（大端头 + 偏移表 + UTF-8 记录区），与 build_dict.py::write_ldic 同构。 */
    private fun ldic(records: List<Pair<String, String>>): ByteArray {
        val sorted = records.sortedBy { it.first }
        val lines = sorted.map { (key, rest) -> "$key\t$rest\n" }
        var dataSize = 0
        val offsets = ArrayList<Int>()
        for (line in lines) {
            offsets.add(dataSize)
            dataSize += line.toByteArray(StandardCharsets.UTF_8).size
        }
        val count = sorted.size
        val dataOff = CiFormat.HEADER_BYTES + count * CiFormat.INT32_BYTES
        val buf = ByteBuffer.allocate(CiFormat.HEADER_BYTES + count * CiFormat.INT32_BYTES + dataSize)
        buf.put(CiFormat.MAGIC.toByteArray(StandardCharsets.US_ASCII))
        buf.putInt(count)
        buf.putInt(CiFormat.HEADER_BYTES)
        buf.putInt(dataOff)
        offsets.forEach { buf.putInt(it) }
        lines.forEach { buf.put(it.toByteArray(StandardCharsets.UTF_8)) }
        return buf.array()
    }

    private fun prefixText(): ByteArray =
        "天\t天下,天子\n地\t地方\n".toByteArray(StandardCharsets.UTF_8)

    private fun zhRecords(): List<Pair<String, String>> = listOf(
        "天下" to "指中国；世间\tzh_ci-legacy\tmedium",
        "天子" to "帝王嫡长子，嗣位者\tzh_ci-legacy\tmedium",
        "地方" to "乡土；当地\tzh_ci-legacy\tmedium",
        "银行" to "经营货币信贷的机构\tzh_ci-legacy\tmedium",
        "行" to "行列；行为\tzh_ci-legacy\tmedium",
    )

    private fun pyRecords(): List<Pair<String, String>> = listOf(
        "行" to "xíng,háng\tzh_ci-legacy\tmedium",
        "银行" to "háng\tzh_ci-legacy\tmedium",
    )

    private fun buildStore(
        withZh: Boolean = true,
        withPy: Boolean = true,
        withPrefix: Boolean = true,
    ): CiStore {
        val blobs = HashMap<String, ByteArray?>()
        if (withZh) blobs[zhPath] = ldic(zhRecords())
        if (withPy) blobs[pyPath] = ldic(pyRecords())
        if (withPrefix) blobs[prefixPath] = prefixText()
        return CiStore.build(loader(blobs))
    }

    // ---- ① magic / 版本校验通过 ----

    /** 合法 LDIC 头：check 落 Ok 且计数与记录数一致；改坏 magic 或不变量会红。 */
    @Test
    fun validHeaderAccepted() {
        val blob = ldic(zhRecords())
        val check = CiFormat.check(blob)
        assertTrue(check is CiFormat.HeaderCheck.Ok)
        assertEquals(zhRecords().size, (check as CiFormat.HeaderCheck.Ok).header.count)
    }

    // ---- ② 版本不符返 UnsupportedFormat 不崩 ----

    /** 魔数不符 / 计数非法：check 落 UnsupportedFormat；装载不抛，主表按空库兜底。 */
    @Test
    fun unsupportedFormatDoesNotCrash() {
        val badMagic = ByteArray(CiFormat.HEADER_BYTES).also {
            "XXXX".toByteArray(StandardCharsets.US_ASCII).copyInto(it, 0)
        }
        assertTrue(CiFormat.check(badMagic) is CiFormat.HeaderCheck.UnsupportedFormat)

        val zeroCount = ByteArray(CiFormat.HEADER_BYTES).also {
            CiFormat.MAGIC.toByteArray(StandardCharsets.US_ASCII).copyInto(it, 0)
            // count / idxOff / dataOff 全 0 → 头字段非法
        }
        assertTrue(CiFormat.check(zeroCount) is CiFormat.HeaderCheck.UnsupportedFormat)

        val store = CiStore.build(loader(mapOf(zhPath to badMagic)))
        assertEquals(0, store.size())
        assertNull(store.entryOf("天下"))
        assertTrue(store.degraded.contains(zhPath))
    }

    // ---- ③ 缺件空库 ----

    /** 三件全缺：空库、查询落空、统计全 0，且每条缺件都写降级日志。 */
    @Test
    fun missingAssetsYieldEmptyLibrary() {
        val log = DegradationLog()
        val store = CiStore.build(loader(emptyMap()), log)
        assertEquals(0, store.size())
        assertTrue(store.degraded.contains(zhPath))
        assertTrue(store.degraded.contains(pyPath))
        assertTrue(store.degraded.contains(prefixPath))

        val lookup = CiLookup.from(store)
        assertNull(lookup.exact("天下"))
        assertTrue(lookup.prefix("天").words.isEmpty())
        assertEquals(CiStats(0, 0, 0, 0), CiStatsFactory.from(store))
        assertEquals(3, log.size())
    }

    // ---- ④ exact 命中与未命中 ----

    /** 命中条目带回释义；未收录返 null，不编造。 */
    @Test
    fun exactHitAndMiss() {
        val lookup = CiLookup.from(buildStore())
        val hit = lookup.exact("天下")
        assertNotNull(hit)
        assertEquals("指中国；世间", hit!!.gloss)
        assertEquals("天", hit.headChar)
        assertNull(lookup.exact("不存在的词"))
    }

    // ---- ⑤ prefix 走前缀表 ----

    /** 前缀表在场：候选取自首字桶，结果 degraded=false；改走扫描会红。 */
    @Test
    fun prefixUsesBucketTable() {
        val lookup = CiLookup.from(buildStore())
        val hits = lookup.prefix("天", 10)
        assertEquals(listOf("天下", "天子"), hits.words)
        assertFalse(hits.degraded)
    }

    // ---- ⑥ 前缀表缺失时退化扫描且 degraded ----

    /** 无前缀表：前缀查仍能从有序词条扫出命中，但必须标 degraded=true。 */
    @Test
    fun prefixDegradesToOrderedScanWhenTableMissing() {
        val lookup = CiLookup.from(buildStore(withPrefix = false))
        val hits = lookup.prefix("天", 10)
        assertEquals(listOf("天下", "天子"), hits.words)
        assertTrue(hits.degraded)
    }

    // ---- ⑦ byPinyin 主音优先 ----

    /** 多音字同词多拼：主音命中排前，次音命中在后；同组保持存储键序。 */
    @Test
    fun pinyinPrimaryReadingFirst() {
        val store = buildStore()
        val index = CiPinyinIndex.from(store)
        val hits = index.byPinyin("háng")
        assertEquals(listOf("银行", "行"), hits.map { it.word })
    }

    // ---- ⑧ 统计与输入一致 ----

    /** 入账 5 条、有拼音 2 条、有释义 5 条、前缀桶 2 个；与夹具输入逐条对得上。 */
    @Test
    fun statsMatchInput() {
        val store = buildStore()
        val stats = CiStatsFactory.from(store)
        assertEquals(5, stats.totalEntries)
        assertEquals(2, stats.pinyinEntries)
        assertEquals(5, stats.glossEntries)
        assertEquals(2, stats.prefixEntries)
    }
}
