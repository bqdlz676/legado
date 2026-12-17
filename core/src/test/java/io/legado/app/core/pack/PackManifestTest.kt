package io.legado.app.core.pack

import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackManifest] 清单载入单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：合法清单逐条解析字段口径；畸形 JSON 回落空清单并置 parseError；缺件回落；
 * 条目级畸形（档位认不出 / 缺摘要）跳过不连坐整份清单。
 */
class PackManifestTest {

    private fun sourceWith(manifestJson: String?): MapAssetSource = MapAssetSource { path ->
        if (path == PackManifest.MANIFEST_PATH) manifestJson?.toByteArray(Charsets.UTF_8) else null
    }

    @Test
    fun `合法清单 字段逐条落进 PackSpec`() {
        val json = """
            {
              "packs": [
                {"pack_id": "p1-zh-ci", "tier": "P1", "bytes": 307,
                 "sha256": "ABC123", "member_paths": ["dict/zh_ci.bin"],
                 "min_core_version": "1.0", "requires": ["p0-base"]}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        assertTrue("清单应可用", manifest.available)
        assertNull("解析错误应为空", manifest.parseError)
        assertEquals("条目数应为 1", 1, manifest.specs.size)

        val spec = manifest.specOf("p1-zh-ci")
        assertNotNull("按 id 应取到条目", spec)
        assertEquals(PackTier.P1, spec!!.tier)
        assertEquals(307L, spec.bytes)
        assertEquals("abc123", spec.sha256)
        assertEquals(listOf("dict/zh_ci.bin"), spec.memberPaths)
        assertEquals(listOf("p0-base"), spec.requires)
        assertEquals("1.0", spec.minCoreVersion)
    }

    @Test
    fun `畸形JSON 回落空清单并置parseError不抛`() {
        val manifest = PackManifest.load(sourceWith("{ this is not json ,,,"))

        assertFalse("畸形清单不可用", manifest.available)
        assertTrue("条目应为空", manifest.specs.isEmpty())
        assertNotNull("应留解析错误原因", manifest.parseError)
    }

    @Test
    fun `清单文件缺失 回落空清单并置parseError`() {
        val manifest = PackManifest.load(sourceWith(null))

        assertFalse("缺件清单不可用", manifest.available)
        assertTrue(manifest.specs.isEmpty())
        assertNotNull(manifest.parseError)
    }

    @Test
    fun `条目级畸形 跳过该条不连坐整份清单`() {
        val json = """
            {
              "packs": [
                {"pack_id": "bad-tier", "tier": "P9", "bytes": 10, "sha256": "x"},
                {"pack_id": "bad-sha", "tier": "P1", "bytes": 10},
                {"pack_id": "good", "tier": "p2", "bytes": 20, "sha256": "de",
                 "member_paths": ["map/z7.png"], "requires": []}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        assertTrue(manifest.available)
        assertEquals("两条畸形条目跳过，只留合法条", 1, manifest.specs.size)
        val good = manifest.specOf("good")
        assertNotNull(good)
        assertEquals(PackTier.P2, good!!.tier)
    }

    /** `\uXXXX` 基本解码：BMP 汉字按码位还原，大小写 hex 均可，四位 hex 全部被消费。 */
    @Test
    fun `Unicode转义 基本码位解码为汉字`() {
        // 红点：hex 未消费导致字面十六进制泄漏，或码位换算错位，断言红。
        val upper = PackJson.parse("{\"s\":\"\\u4E2D\"}")
        val lower = PackJson.parse("{\"s\":\"\\u4e2d\"}")
        assertEquals("大写 hex 解码为 中", "中", PackJson.str(PackJson.obj(upper)["s"]))
        assertEquals("小写 hex 解码为 中", "中", PackJson.str(PackJson.obj(lower)["s"]))
    }

    /** 代理对：高位 + 低位 `\u` 拼成增补平面 emoji，UTF-16 两 Char 依次落串。 */
    @Test
    fun `Unicode转义 高低位代理对拼成增补字符`() {
        // 红点：第二个 \u 的反斜杠 / u 未消费，或代理对劈成两个孤立代理，断言红。
        val root = PackJson.parse("{\"s\":\"\\ud83d\\ude00\"}")
        assertEquals("代理对拼成 😀", "😀", PackJson.str(PackJson.obj(root)["s"]))
    }

    /** 非法 `\u`：不足四位 / 非 hex / 孤立高位代理，抛异常由入口收口为 null。 */
    @Test
    fun `畸形输入 非法Unicode转义返null`() {
        // 红点：非法 \u 被放行成字面泄漏或落残缺串，断言红。
        assertNull("hex 不足四位返 null", PackJson.parse("\"\\u4e2\""))
        assertNull("hex 含非 hex 字符返 null", PackJson.parse("\"\\u4g2d\""))
        assertNull("孤立高位代理返 null", PackJson.parse("\"\\ud83d\""))
    }
}
