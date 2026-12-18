package io.legado.app.core.pack

import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * [PackManager] 单一内容包管理器单测（纯 JVM，磁盘走内存假实现）。
 *
 * 覆盖（对齐 PKG-MANAGER-01 验收锚点）：
 * 1. 合法包挂载成功且入口可读；
 * 2. 篡改 / 换包：sha256 不符拒收，回滚上一完整包，书可读；
 * 3. 截断：字节数不符拒收并回滚；
 * 4. 路径穿越拒绝；5. 可执行 / 脚本扩展拒绝；
 * 6. 依赖环诊断；7. 缺依赖拒收并回落内置；
 * 8. 坏 JSON 不崩，schema 版本 / 废弃策略 / 依赖版本解析落进 PackSpec；
 * 9. 断点续传：偏移续上、校验通过后清断点；
 * 10. LRU 上限淘汰最久未用，内置包受保护；
 * 11. kill switch 回滚内置并关闭入口；12. 卸载后入口回落内置；
 * 13. 语义版本数字段比较。
 */
class PackManagerTest {

    private val utf8 = Charsets.UTF_8

    /** 可拨动时钟：LRU 访问序按注入时刻钉住，不依赖系统时钟。 */
    private class FixedClock(var millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun shaOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun spec(
        id: String,
        archive: ByteArray,
        members: List<String>,
        memberBytes: Map<String, ByteArray>,
        sha: String? = null,
        requires: List<String> = emptyList(),
        version: String = "1.0.0",
    ) = PackSpec(
        packId = id,
        tier = PackTier.P1,
        bytes = archive.size.toLong(),
        sha256 = sha ?: shaOf(archive),
        memberPaths = members,
        minCoreVersion = "1.0",
        requires = requires,
        version = version,
        memberDigests = memberBytes.mapValues { shaOf(it.value) },
    )

    /** 把成员字节落到暂存目录，模拟解包后的 staging 状态。 */
    private fun stageMember(disk: MemPackDisk, packId: String, member: String, bytes: ByteArray) {
        disk.openWrite("pack/$packId.staging/$member")!!.use { it.write(bytes) }
    }

    private fun newManager(disk: MemPackDisk, clock: FixedClock, maxEntries: Int = 16) =
        PackManager(
            disk = disk,
            clock = clock,
            cache = PackCacheLru(clock, maxEntries = maxEntries),
        )

    @Test
    fun `合法包挂载成功 入口可读`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val member = "大观园正门".toByteArray(utf8)
        val archive = buildZip(mapOf("scene/gate.json" to member))
        stageMember(disk, "dayuan", "scene/gate.json", member)
        disk.openWrite(PackLayout.part("dayuan"))!!.use { it.write(archive) }
        val s = spec("dayuan", archive, listOf("scene/gate.json"), mapOf("scene/gate.json" to member))

        val out = manager.mount("scene", s)

        assertTrue(out is MountOutcome.Mounted)
        assertEquals(1, (out as MountOutcome.Mounted).members)
        assertEquals("dayuan", manager.resolveEntry("scene")?.packId)
    }

    @Test
    fun `篡改或换包 sha不符 拒收并回滚上一完整包 书可读`() {
        val disk = MemPackDisk()
        val clock = FixedClock(1000)
        val manager = newManager(disk, clock)

        val builtinBody = "内置兜底".toByteArray(utf8)
        val builtinArchive = buildZip(mapOf("builtin.json" to builtinBody))
        manager.register(
            spec("builtin", builtinArchive, listOf("builtin.json"), mapOf("builtin.json" to builtinBody)),
            builtin = true,
            entryId = "scene",
        )

        val goodBody = "春桃".toByteArray(utf8)
        val goodArchive = buildZip(mapOf("good.json" to goodBody))
        stageMember(disk, "good", "good.json", goodBody)
        disk.openWrite(PackLayout.part("good"))!!.use { it.write(goodArchive) }
        val good = spec("good", goodArchive, listOf("good.json"), mapOf("good.json" to goodBody))
        manager.mount("scene", good)

        // 同长度不同字节：清单摘要是好包的，实测给篡改包 → sha256 不符。
        val tampered = goodArchive.copyOf()
        tampered[tampered.size / 2] = (tampered[tampered.size / 2].toInt() xor 0xFF).toByte()
        disk.openWrite("pack/bad.part")!!.use { it.write(tampered) }
        val bad = spec("bad", goodArchive, listOf("good.json"), mapOf("good.json" to goodBody))
        val out = manager.mount("scene", bad, partPath = "pack/bad.part")

        assertTrue(out is MountOutcome.Rejected)
        val rejected = out as MountOutcome.Rejected
        assertTrue(rejected.reasons.any { it.contains("sha256 不符") })
        assertEquals("good", rejected.rolledBackTo)
        assertEquals("good", manager.resolveEntry("scene")?.packId)
    }

    @Test
    fun `截断字节数不符 拒收并回滚上一完整包`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val body = "大观园四季长文内容".toByteArray(utf8)
        val goodArchive = buildZip(mapOf("good.json" to body))
        stageMember(disk, "good", "good.json", body)
        disk.openWrite(PackLayout.part("good"))!!.use { it.write(goodArchive) }
        val good = spec("good", goodArchive, listOf("good.json"), mapOf("good.json" to body))
        manager.mount("scene", good)

        val truncated = goodArchive.copyOfRange(0, goodArchive.size / 2)
        disk.openWrite("pack/bad.part")!!.use { it.write(truncated) }
        val bad = spec("bad", goodArchive, listOf("good.json"), mapOf("good.json" to body))
        val out = manager.mount("scene", bad, partPath = "pack/bad.part")

        assertTrue(out is MountOutcome.Rejected)
        assertTrue((out as MountOutcome.Rejected).reasons.any { it.contains("字节数不符") })
        assertEquals("good", manager.resolveEntry("scene")?.packId)
    }

    @Test
    fun `路径穿越拒绝`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val body = "x".toByteArray(utf8)
        val evil = spec("evil", buildZip(emptyMap()), listOf("../evil.json"), emptyMap())

        val out = manager.mount("scene", evil)

        assertTrue(out is MountOutcome.Rejected)
        assertTrue((out as MountOutcome.Rejected).reasons.any { it.contains("路径非法") })
    }

    @Test
    fun `可执行脚本扩展拒绝`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val evil = spec("evil", buildZip(emptyMap()), listOf("lib/payload.so"), emptyMap())

        val out = manager.mount("scene", evil)

        assertTrue(out is MountOutcome.Rejected)
        assertTrue((out as MountOutcome.Rejected).reasons.any { it.contains("黑名单") })
    }

    @Test
    fun `依赖环诊断`() {
        val aBody = "a".toByteArray(utf8)
        val bBody = "b".toByteArray(utf8)
        val a = spec("A", buildZip(mapOf("a.json" to aBody)), listOf("a.json"),
            mapOf("a.json" to aBody), requires = listOf("B"))
        val b = spec("B", buildZip(mapOf("b.json" to bBody)), listOf("b.json"),
            mapOf("b.json" to bBody), requires = listOf("A"))

        val resolution = PackDependencyGraph.resolve(listOf(a, b))

        assertTrue(resolution.cycles.isNotEmpty())
        assertTrue(resolution.loadOrder.isEmpty())
    }

    @Test
    fun `缺依赖诊断 拒收并回落内置兜底`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val builtinBody = "内置".toByteArray(utf8)
        val builtin = spec("builtin", buildZip(mapOf("builtin.json" to builtinBody)),
            listOf("builtin.json"), mapOf("builtin.json" to builtinBody))
        manager.register(builtin, builtin = true, entryId = "scene")

        val body = "外来包".toByteArray(utf8)
        val external = spec(
            "external", buildZip(mapOf("ext.json" to body)), listOf("ext.json"),
            mapOf("ext.json" to body), requires = listOf("ghost"),
        )
        val out = manager.mount("scene", external)

        assertTrue(out is MountOutcome.Rejected)
        assertTrue((out as MountOutcome.Rejected).reasons.any { it.contains("缺依赖") })
        val resolved = manager.resolveEntry("scene")
        assertEquals("builtin", resolved?.packId)
        assertTrue(resolved?.builtin == true)
    }

    @Test
    fun `坏JSON不崩 schema版本废弃策略依赖版本落进PackSpec`() {
        val broken = PackManifest.load(MapAssetSource { "{ oops not json ,,,".toByteArray(utf8) })
        assertFalse(broken.available)
        assertTrue(broken.specs.isEmpty())

        val json = """
            {
              "packs": [
                {"pack_id": "p1", "tier": "P1", "bytes": 10, "sha256": "de",
                 "member_paths": ["x.json"], "requires": ["base"],
                 "version": "1.2.0", "schema_version": 2,
                 "deprecation": "deprecated-2027",
                 "dep_versions": {"base": "1.0.0"}}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(MapAssetSource { json.toByteArray(utf8) })

        assertTrue(manifest.available)
        val s = manifest.specOf("p1")
        assertEquals(2, s!!.schemaVersion)
        assertEquals("deprecated-2027", s.deprecation)
        assertEquals(mapOf("base" to "1.0.0"), s.depVersions)
    }

    @Test
    fun `断点续传 偏移续上后校验通过并清断点`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val body = ByteArray(100) { it.toByte() }
        val archive = buildZip(mapOf("part.json" to body))

        manager.recordResume("resume", downloadedBytes = 40, totalBytes = archive.size.toLong())
        val state = manager.resumeState("resume")
        assertTrue(state!!.resumable)
        assertEquals(40, state.downloadedBytes)

        // 模拟 .part 先落前 40 字节压缩包，续传追加余下字节，拼回完整归档。
        disk.openWrite("pack/resume.part")!!.use { it.write(archive.copyOfRange(0, 40)) }
        disk.openAppend("pack/resume.part")!!.use { it.write(archive.copyOfRange(40, archive.size)) }
        stageMember(disk, "resume", "part.json", body)

        val s = spec("resume", archive, listOf("part.json"), mapOf("part.json" to body))
        val out = manager.mount("scene", s, partPath = "pack/resume.part")

        assertTrue(out is MountOutcome.Mounted)
        assertNull(manager.resumeState("resume"))
    }

    @Test
    fun `LRU上限淘汰最久未用 内置包受保护`() {
        val clock = FixedClock(1000)
        val lru = PackCacheLru(clock, maxEntries = 2)

        clock.millis = 1000
        lru.register("p1", 10)
        clock.millis = 2000
        lru.register("p2", 10)
        clock.millis = 3000
        lru.register("p3", 10)
        lru.register("builtin", 10, isProtected = true)

        val evicted = lru.evict()

        assertEquals(listOf("p1", "p2"), evicted)
        assertEquals(2, lru.size())
        assertTrue(lru.contains("p3"))
        assertTrue(lru.contains("builtin"))
        assertFalse(lru.contains("p1"))
        assertFalse(lru.contains("p2"))
    }

    @Test
    fun `kill switch 坏包回滚内置并关闭入口`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val builtinBody = "内置兜底".toByteArray(utf8)
        val builtin = spec("builtin", buildZip(mapOf("builtin.json" to builtinBody)),
            listOf("builtin.json"), mapOf("builtin.json" to builtinBody))
        manager.register(builtin, builtin = true, entryId = "scene")

        val goodBody = "正常包".toByteArray(utf8)
        val good = spec("good", buildZip(mapOf("good.json" to goodBody)),
            listOf("good.json"), mapOf("good.json" to goodBody))
        manager.mount("scene", good)

        val out = manager.killSwitch("scene", "good", "坏包回滚内置版本并关闭入口")

        assertTrue(out is MountOutcome.Rejected)
        assertTrue((out as MountOutcome.Rejected).entryClosed)
        assertTrue(manager.isClosed("scene"))
        assertNull(manager.resolveEntry("scene"))
    }

    @Test
    fun `卸载后入口回落内置包`() {
        val disk = MemPackDisk()
        val manager = newManager(disk, FixedClock(1000))
        val builtinBody = "内置".toByteArray(utf8)
        val builtin = spec("builtin", buildZip(mapOf("builtin.json" to builtinBody)),
            listOf("builtin.json"), mapOf("builtin.json" to builtinBody))
        manager.register(builtin, builtin = true, entryId = "scene")

        val goodBody = "外来".toByteArray(utf8)
        val good = spec("good", buildZip(mapOf("good.json" to goodBody)),
            listOf("good.json"), mapOf("good.json" to goodBody))
        manager.mount("scene", good)

        manager.uninstall("good")

        val resolved = manager.resolveEntry("scene")
        assertEquals("builtin", resolved?.packId)
        assertTrue(resolved?.builtin == true)
    }

    @Test
    fun `语义版本数字段比较`() {
        assertTrue(PackDependencyGraph.compareVersions("1.10.0", "1.9.0") > 0)
        assertTrue(PackDependencyGraph.compareVersions("1.9.0", "1.10.0") < 0)
        assertEquals(0, PackDependencyGraph.compareVersions("2.0", "2.0.0"))
        assertTrue(PackDependencyGraph.satisfies("1.10.0", "1.9.0"))
        assertFalse(PackDependencyGraph.satisfies("1.8.0", "1.9.0"))
        assertTrue(PackDependencyGraph.satisfies("1.0.0", null))
    }
}
