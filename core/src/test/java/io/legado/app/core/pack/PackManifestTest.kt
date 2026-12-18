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
 * 条目级畸形（档位认不出 / 缺摘要）跳过不连坐整份清单；version / memberDigests / 依赖别名容错。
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
    fun `version 与 memberDigests 解析落进 PackSpec`() {
        val json = """
            {
              "packs": [
                {"pack_id": "p1-zh-ci", "tier": "P1", "bytes": 307,
                 "sha256": "ABC123", "member_paths": ["dict/zh_ci.bin", "dict/aux.bin"],
                 "min_core_version": "1.0", "requires": ["p0-base"],
                 "version": "1.2.0",
                 "member_digests": {"dict/zh_ci.bin": "aaBBcc", "dict/aux.bin": "001122"}}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        assertTrue(manifest.available)
        val spec = manifest.specOf("p1-zh-ci")
        assertNotNull(spec)
        assertEquals("1.2.0", spec!!.version)
        assertEquals(
            mapOf("dict/zh_ci.bin" to "aabbcc", "dict/aux.bin" to "001122"),
            spec.memberDigests,
        )
    }

    @Test
    fun `旧格式清单 缺 version 缺摘要表 回落默认不报错`() {
        // 对齐线上 160 片旧清单的 camelCase 裸口径：无 version / memberDigests / dependsOn。
        val json = """
            {
              "packs": [
                {"packId": "p0-builtin", "tier": "P0", "bytes": 13210043,
                 "sha256": "f3cdb1", "memberPaths": ["astro/SOURCES.md"],
                 "minCoreVersion": 1, "requires": []}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        assertTrue("旧清单应可解析", manifest.available)
        val spec = manifest.specOf("p0-builtin")
        assertNotNull(spec)
        assertEquals(PackSpec.DEFAULT_VERSION, spec!!.version)
        assertTrue(spec.memberDigests.isEmpty())
        assertEquals(emptyList<String>(), spec.requires)
    }

    @Test
    fun `dependsOn 别名合并进 requires 去重保留顺序`() {
        val json = """
            {
              "packs": [
                {"pack_id": "p2", "tier": "P2", "bytes": 10, "sha256": "de",
                 "requires": ["p0", "p1"], "depends_on": ["p1", "p2-base"]}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        val spec = manifest.specOf("p2")
        assertNotNull(spec)
        assertEquals(listOf("p0", "p1", "p2-base"), spec!!.requires)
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
}
