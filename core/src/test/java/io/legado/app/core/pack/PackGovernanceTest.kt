package io.legado.app.core.pack

import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 内容包治理纯 JVM 单测（离线，不触 Android / 真机盘）：
 * - schema 版本 / 废弃字段解析；
 * - 包内脚本 / 可执行 / 归档类型拦截；
 * - LRU 淘汰（旧→新、保留 P0）；
 * - 坏包回滚上一完整包、单包回滚摘除；
 * - 规划器跳过废弃片。
 */
class PackGovernanceTest {

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun spec(
        id: String,
        tier: PackTier,
        bytes: Long = 1024L,
        members: List<String> = listOf("$id/data.bin"),
        deprecated: Boolean = false,
        reason: String? = null,
    ) = PackSpec(
        packId = id,
        tier = tier,
        bytes = bytes,
        sha256 = "sha-$id",
        memberPaths = members,
        minCoreVersion = "1.0",
        requires = emptyList(),
        deprecated = deprecated,
        deprecationReason = reason,
    )

    private fun sourceWith(manifestJson: String?): MapAssetSource = MapAssetSource { path ->
        if (path == PackManifest.MANIFEST_PATH) manifestJson?.toByteArray(Charsets.UTF_8) else null
    }

    // ── schema 版本 / 废弃字段 ──────────────────────────────────────────────

    @Test
    fun `清单解析 schema 版本与废弃标记`() {
        val json = """
            {
              "schema": 2,
              "packs": [
                {"pack_id": "active", "tier": "P1", "bytes": 10, "sha256": "a",
                 "member_paths": ["active.bin"], "schema_version": 1},
                {"pack_id": "dead", "tier": "P2", "bytes": 20, "sha256": "b",
                 "member_paths": ["dead.bin"], "deprecated": true,
                 "deprecation_reason": "旧表已并入 p2-root-data"}
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.load(sourceWith(json))

        assertEquals(2, manifest.schema)
        val active = manifest.specOf("active")
        val dead = manifest.specOf("dead")
        assertNotNull(active)
        assertNotNull(dead)
        assertEquals(1, active!!.schemaVersion)
        assertTrue(active.usable)
        assertTrue(dead!!.deprecated)
        assertFalse(dead.usable)
        assertEquals("旧表已并入 p2-root-data", dead.deprecationReason)
    }

    // ── 成员类型拦截 ────────────────────────────────────────────────────────

    @Test
    fun `脚本与可执行类型被拒 数据类型放行`() {
        listOf("x.js", "lib/so.so", "tool.exe", "script.sh", "app.apk", "bundle.zip", "plugin.jar")
            .forEach { name ->
                assertNotNull("应拒收 $name", PackMemberPolicy.rejectReason(name))
            }
        listOf("dict/zh_ci.bin", "text/char_dict.txt", "data/people.tsv", "map/star.csv",
            "meta/info.json", "image/icon.png")
            .forEach { name ->
                assertNull("应放行 $name", PackMemberPolicy.rejectReason(name))
            }
    }

    @Test
    fun `安装器拒收夹带脚本的坏包不落正式目录`() {
        val body = buildZip(mapOf("evil.js" to "alert(1)".toByteArray()))
        val disk = MemPackDisk()
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))
        val installer = PackInstaller(disk, PackVerifier(disk), store)
        val spec = spec("bad-js", PackTier.P1, body.size.toLong(), listOf("evil.js"))
            .copy(sha256 = shaOf(body))

        val outcome = installer.install(spec)
        assertTrue(outcome is InstallOutcome.Failed)
        assertFalse("脚本坏包不得进正式目录", disk.exists(PackLayout.formal("bad-js")))
        assertFalse("索引不得登记坏包", store.isInstalled("bad-js"))
    }

    // ── LRU 淘汰 ────────────────────────────────────────────────────────────

    @Test
    fun `LRU 按落位时刻从旧到新淘汰非 P0 保留内置片`() {
        val disk = MemPackDisk()
        val p0 = spec("p0-builtin", PackTier.P0, 500L, listOf("p0/a.bin"))
        val p1Old = spec("p1-old", PackTier.P1, 400L, listOf("p1/a.bin"))
        val p1New = spec("p1-new", PackTier.P1, 400L, listOf("p1/b.bin"))
        val manifest = PackManifest(listOf(p0, p1Old, p1New), null)
        val clock = FixedClock(1_700_000_000_000L)
        val store = PackStore(disk, clock, manifest)

        store.markInstalled(p0)
        store.markInstalled(p1Old)
        // 新片落位时刻更晚
        val later = FixedClock(1_700_000_100_000L)
        val storeLater = PackStore(disk, later, manifest)
        storeLater.markInstalled(p1New)

        // 上限 600 字节：p0 500 保留，两片 P1 合计 800，先摘旧的 p1-old，再摘 p1-new。
        val evicted = storeLater.evictLru(600L)
        assertEquals(listOf("p1-old", "p1-new"), evicted)
        assertTrue("P0 内置片不参与淘汰", storeLater.isInstalled("p0-builtin"))
        assertFalse("旧 P1 已摘", storeLater.isInstalled("p1-old"))
        assertFalse("新 P1 已摘", storeLater.isInstalled("p1-new"))
    }

    // ── 回滚 ───────────────────────────────────────────────────────────────

    @Test
    fun `坏包回滚恢复上一完整包`() {
        val disk = MemPackDisk()
        val old = spec("dict", PackTier.P1, 300L, listOf("dict/old.bin"))
        val new = spec("dict", PackTier.P1, 310L, listOf("dict/new.bin"))
        val manifest = PackManifest(listOf(old), null)
        val store = PackStore(disk, FixedClock(1_700_000_000_000L), manifest)
        store.markInstalled(old)

        val guard = PackRollbackGuard(store, disk, manifest)
        guard.snapshotBeforeInstall(new)

        // 模拟坏包落盘：formal 被新片占用后校验失败
        disk.delete(PackLayout.formal("dict"))
        disk.openWrite(PackLayout.formal("dict/dict/new.bin"))?.use { it.write("x".toByteArray()) }

        val restored = guard.rollbackFailed("dict")
        assertNotNull("应恢复上一完整包", restored)
        assertEquals("sha-dict", restored!!.sha256)
        assertTrue("旧包索引已恢复", store.isInstalled("dict"))
        assertEquals(300L, store.entryOf("dict")!!.bytes)
    }

    @Test
    fun `单包回滚摘除片且不恢复旧包`() {
        val disk = MemPackDisk()
        val old = spec("dict", PackTier.P1, 300L, listOf("dict/old.bin"))
        val manifest = PackManifest(listOf(old), null)
        val store = PackStore(disk, FixedClock(1_700_000_000_000L), manifest)
        store.markInstalled(old)
        val guard = PackRollbackGuard(store, disk, manifest)

        assertTrue(guard.rollbackSingle("dict"))
        assertFalse(store.isInstalled("dict"))
        assertFalse(disk.exists(PackLayout.formal("dict")))
    }

    // ── 规划跳过废弃片 ──────────────────────────────────────────────────────

    @Test
    fun `规划器不下载废弃片并记推迟原因`() {
        val active = spec("active", PackTier.P1, 100L)
        val dead = spec("dead", PackTier.P2, 100L, deprecated = true, reason = "并入 active")
        val manifest = PackManifest(listOf(active, dead), null)
        val planner = PackPlanner(StorageGuard(MemPackDisk()), 10_000L)
        val network = NetworkState(online = true, wifi = true)
        val power = PowerState(charging = true, batteryPercent = 100)
        val selection = PackSelection(chosen = setOf("active", "dead"))

        val plan = planner.plan(manifest, emptySet(), network, power, selection)
        assertEquals(listOf("active"), plan.downloads.map { it.packId })
        assertTrue(plan.deferred.containsKey("dead"))
    }

    private fun shaOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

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
}
