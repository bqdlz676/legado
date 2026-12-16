package io.legado.app.core.pack.wire

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.pack.MemPackDisk
import io.legado.app.core.pack.PackLayout
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackSpec
import io.legado.app.core.pack.PackStore
import io.legado.app.core.pack.PackTier
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * 数据包落位接缝单测（纯 JVM，磁盘走内存假实现，时钟固定注入；不引 Android / ui 类型）。
 *
 * 覆盖七点：①已装片内路径命中；②未命中回落内置；③Missing 带 needsPack 与 tier；
 * ④索引不可读全缺失且记日志；⑤uninstall 后立即 Missing；⑥同路径两片取低档位不重复；
 * ⑦两次 build 同输入结论一致；另补一条依赖全缺省最小实现不落抛。
 */
class PackWireTest {

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun spec(id: String, tier: PackTier, members: List<String>, bytes: Long = 11L, sha: String = "sha-$id") =
        PackSpec(id, tier, bytes, sha, members, "1.0", emptyList())

    private fun emptyStore(disk: MemPackDisk): PackStore =
        PackStore(disk, FixedClock(1_700_000_000_000L), PackManifest(emptyList(), null))

    private fun writeMember(disk: MemPackDisk, packId: String, member: String, body: String) {
        disk.openWrite("pack/$packId/$member")!!.use {
            it.write(body.toByteArray(StandardCharsets.UTF_8))
        }
    }

    @Test
    fun `已装片内路径命中 读包内不回落内置`() {
        val disk = MemPackDisk()
        val packSpec = spec("p1-core", PackTier.P1, listOf("zh_ci.bin"))
        val store = emptyStore(disk)
        store.markInstalled(packSpec)
        writeMember(disk, "p1-core", "zh_ci.bin", "pack-bytes")

        val builtin = MapAssetSource { path ->
            if (path == "zh_ci.bin") "builtin-bytes".toByteArray() else null
        }
        val index = PackPresenceIndex(
            store,
            PackManifest(listOf(packSpec), null),
            DegradationLog(),
        )
        val source = PackAssetSource(disk, index, builtin)

        assertTrue(source.exists("zh_ci.bin"))
        val opened = source.open("zh_ci.bin")!!.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        assertEquals("pack-bytes", opened)
        assertEquals("pack-bytes".length.toLong(), source.bytes("zh_ci.bin"))
    }

    @Test
    fun `包内未命中 回落内置源`() {
        val disk = MemPackDisk()
        val store = emptyStore(disk)
        val builtin = MapAssetSource { path ->
            if (path == "char_dict.txt") "builtin-dict".toByteArray() else null
        }
        val index = PackPresenceIndex(store, PackManifest(emptyList(), null), DegradationLog())
        val source = PackAssetSource(disk, index, builtin)

        assertTrue(source.exists("char_dict.txt"))
        val opened = source.open("char_dict.txt")!!.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        assertEquals("builtin-dict", opened)
        assertEquals("builtin-dict".length.toLong(), source.bytes("char_dict.txt"))
        assertNull("内置也没有的路径落空", source.open("ghost.bin"))
    }

    @Test
    fun `Missing 结论带 needsPack 与档位`() {
        val disk = MemPackDisk()
        val packSpec = spec("p1-core", PackTier.P1, listOf("person.txt"))
        val manifest = PackManifest(listOf(packSpec), null)
        val wired = PackWiring.buildWired(emptyStore(disk), manifest, MapAssetSource { null }, DegradationLog(), disk)

        val asset = wired.resolver.resolve(DataDomain.PERSON, "person.txt")
        assertNotNull(asset)
        assertEquals(ResolveStatus.Missing, asset!!.status)
        assertEquals("p1-core", asset.needsPack)
        assertEquals(PackTier.P1, asset.packTier)
        assertNull("Missing 不带可读句柄", asset.handle)
    }

    @Test
    fun `索引不可读 在场全缺失且记降级日志`() {
        val disk = MemPackDisk()
        disk.openWrite(PackLayout.INDEX_FILE)!!.use { it.write("{ broken".toByteArray()) }
        val store = emptyStore(disk)
        val log = DegradationLog()
        val index = PackPresenceIndex(store, PackManifest(emptyList(), null), log)

        assertTrue(index.degraded)
        assertNull("降级态在场表落空", index.presentOwner("char_dict.txt"))
        assertTrue("降级应记一条日志", log.snapshot().isNotEmpty())
        assertTrue(log.snapshot().any { it.reason.contains("索引不可读") })
    }

    @Test
    fun `uninstall 后相关路径立即 Missing`() {
        val disk = MemPackDisk()
        val packSpec = spec("p1-core", PackTier.P1, listOf("person.txt"))
        val manifest = PackManifest(listOf(packSpec), null)
        val store = emptyStore(disk)
        store.markInstalled(packSpec)
        writeMember(disk, "p1-core", "person.txt", "张三\t1900\t1980\t唐")
        val wired = PackWiring.buildWired(store, manifest, MapAssetSource { null }, DegradationLog(), disk)

        val before = wired.resolver.resolve(DataDomain.PERSON, "person.txt")
        assertNotNull(before)
        assertNotEquals("卸载前在场可读", ResolveStatus.Missing, before!!.status)

        assertTrue(wired.hooks.uninstall("p1-core"))
        assertNull("摘片后在场归属立即清掉", wired.index.presentOwner("person.txt"))

        val after = wired.resolver.resolve(DataDomain.PERSON, "person.txt")
        assertEquals(ResolveStatus.Missing, after!!.status)
        assertEquals("p1-core", after.needsPack)
        assertEquals(PackTier.P1, after.packTier)
    }

    @Test
    fun `同路径两片包含 取档位更低者且不重复`() {
        val disk = MemPackDisk()
        val low = spec("p0-like", PackTier.P0, listOf("shared.txt"))
        val high = spec("p2-like", PackTier.P2, listOf("shared.txt"))
        val store = emptyStore(disk)
        store.markInstalled(low)
        store.markInstalled(high)
        writeMember(disk, "p0-like", "shared.txt", "low")
        writeMember(disk, "p2-like", "shared.txt", "high")

        val index = PackPresenceIndex(store, PackManifest(listOf(low, high), null), DegradationLog())
        val owner = index.presentOwner("shared.txt")
        assertNotNull(owner)
        assertEquals("低档位片胜", "p0-like", owner!!.packId)
        assertEquals(PackTier.P0, owner.tier)
        assertEquals("一条路径只留一条归属", 1, index.presentSize())
    }

    @Test
    fun `两次 build 同输入 解析结论一致`() {
        val disk = MemPackDisk()
        val manifest = PackManifest(listOf(spec("p1-core", PackTier.P1, listOf("person.txt"))), null)
        val builtin = MapAssetSource { null }

        val first = PackWiring.build(emptyStore(disk), manifest, builtin, DegradationLog(), disk)
        val second = PackWiring.build(emptyStore(disk), manifest, builtin, DegradationLog(), disk)

        val a = first.resolve(DataDomain.PERSON, "person.txt")
        val b = second.resolve(DataDomain.PERSON, "person.txt")
        assertNotNull(a)
        assertNotNull(b)
        assertEquals(a!!.status, b!!.status)
        assertEquals(a.needsPack, b.needsPack)
        assertEquals(a.packTier, b.packTier)
        assertEquals(a.healthy, b.healthy)
    }

    @Test
    fun `依赖全缺省 装配不落抛 结论落缺失`() {
        val resolver = PackWiring.build(null, null, null, null)
        val asset = resolver.resolve(DataDomain.DICT, "char_dict.txt")
        assertNotNull(asset)
        assertEquals(ResolveStatus.Missing, asset!!.status)
        assertNull(asset.needsPack)
        assertNull(asset.packTier)
    }

    @Test
    fun `体检层委托 外层与底层共用目录源日志 Missing 只记一条`() {
        val disk = MemPackDisk()
        val packSpec = spec("p1-core", PackTier.P1, listOf("person.txt"))
        val manifest = PackManifest(listOf(packSpec), null)
        val wired = PackWiring.buildWired(
            emptyStore(disk), manifest, MapAssetSource { null }, DegradationLog(), disk,
        )

        assertNotNull("装配应带出底层 core 解析器供体检层取", wired.coreResolver)
        assertNotNull("装配应带出清单目录供对账", wired.catalog)

        val outer = wired.resolver.resolve(DataDomain.PERSON, "person.txt")
        assertNotNull(outer)
        assertEquals(ResolveStatus.Missing, outer!!.status)

        val outerSnap = wired.resolver.degradationSnapshot()
        val innerSnap = wired.coreResolver.degradationSnapshot()
        assertEquals("外层包装与底层解析器读同一条共享降级日志", outerSnap, innerSnap)
        assertEquals("Missing 只写一套 issue，不双记", 1, innerSnap.size)
    }
}
