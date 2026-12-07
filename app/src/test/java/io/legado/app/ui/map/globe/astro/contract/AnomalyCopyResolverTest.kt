package io.legado.app.ui.map.globe.astro.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象文案解析层 [AnomalyCopyResolver] 单测（纯 JVM；键表内存 fixture，不读资源文件）。
 *
 * 覆盖：zh / en 候选命中、主语言回落、选择器缺省语言回落、未登记键原样回退、空键返空串、
 * 全键表在 zh / en 两语言下均可解析且不回退键本身。文案口径以本件键表为准，不造未核验译文。
 */
class AnomalyCopyResolverTest {

    private val prefixes = listOf(
        "anomaly.yinghuo_shouxin",
        "anomaly.huibei_rudou",
        "anomaly.rishi",
        "anomaly.yueshi",
        "anomaly.wuxing_lianzhu",
        "anomaly.kexing",
        "anomaly.taibai_zhoujian",
        "anomaly.tiangou",
        "anomaly.xingyun",
        "anomaly.jingxing",
    )

    private val segments = listOf("opening", "arrive", "climax", "begin_close", "closing")

    @Test
    fun `zh 命中题名与节奏短语拼接`() {
        assertEquals("日食 · 正当时", AnomalyCopyResolver.resolve("anomaly.rishi.climax", "zh"))
        assertEquals("月食 · 异象渐收", AnomalyCopyResolver.resolve("anomaly.yueshi.begin_close", "zh"))
    }

    @Test
    fun `en 命中缺省语言候选`() {
        assertEquals("Solar eclipse · at its height", AnomalyCopyResolver.resolve("anomaly.rishi.climax", "en"))
        assertEquals("Lunar eclipse · waning", AnomalyCopyResolver.resolve("anomaly.yueshi.begin_close", "en"))
    }

    @Test
    fun `主语言标签回落 zh 候选`() {
        assertEquals("日食 · 主体入位", AnomalyCopyResolver.resolve("anomaly.rishi.arrive", "zh-Hans"))
    }

    @Test
    fun `未登记语言回落选择器缺省 en 候选`() {
        assertEquals("Solar eclipse · portent rising", AnomalyCopyResolver.resolve("anomaly.rishi.opening", "ja"))
    }

    @Test
    fun `未登记键原样回退不返空白`() {
        assertEquals("anomaly.no_such.climax", AnomalyCopyResolver.resolve("anomaly.no_such.climax", "zh"))
    }

    @Test
    fun `空键返空串`() {
        assertEquals("", AnomalyCopyResolver.resolve(null))
        assertEquals("", AnomalyCopyResolver.resolve(""))
        assertEquals("", AnomalyCopyResolver.resolve("   "))
    }

    @Test
    fun `全键表 zh en 两语言均可解析且不回退键本身`() {
        prefixes.forEach { prefix ->
            segments.forEach { segment ->
                val key = "$prefix.$segment"
                val zh = AnomalyCopyResolver.resolve(key, "zh")
                val en = AnomalyCopyResolver.resolve(key, "en")
                assertTrue("$key zh 空白", zh.isNotBlank())
                assertTrue("$key en 空白", en.isNotBlank())
                assertNotEquals("$key zh 回退键", key, zh)
                assertNotEquals("$key en 回退键", key, en)
            }
        }
    }
}
