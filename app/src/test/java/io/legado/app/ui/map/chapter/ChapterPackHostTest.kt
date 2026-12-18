package io.legado.app.ui.map.chapter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节剧本包宿主状态机单测（纯 JVM，只用 org.junit 与固定值，不依赖 Android / Compose）。
 *
 * 覆盖规格 MAP-CHAPTER-01 断言：
 * 单包独立挂载与卸载、卸载不影响核心阅读、其余包不受影响、活动列表有序稳定；
 * kill switch 回滚：摘要不符 / 坏 JSON / 缺字段 / 版本不支持回落内置，无内置则 Failed 不连坐；
 * 坏存储回落只含内置；同 id 多版本只激活一个。断言全部真实取值，无 assume 跳过。
 */
class ChapterPackHostTest {

    private fun descriptor(
        id: String,
        version: String = "1.0.0",
        title: String = "测试剧本 $id",
        digest: String = "digest-$id",
        builtin: Boolean = false,
        kind: ChapterPackKind = ChapterPackKind.CLASSIC,
        schemaVersion: Int = 1,
        assets: List<ChapterPackAsset> = listOf(
            ChapterPackAsset("scene/$id", 1024, "asset-$id"),
        ),
    ) = ChapterPackDescriptor(
        id = ChapterPackId(id),
        kind = kind,
        version = version,
        title = title,
        digest = digest,
        assets = assets,
        builtin = builtin,
        schemaVersion = schemaVersion,
    )

    @Test
    fun `挂载成功激活包并进入活动列表`() {
        val host = ChapterPackHost()
        val desc = descriptor("daguanyuan")
        val outcome = host.mountDescriptor(desc)

        assertTrue(outcome is ChapterPackMountOutcome.Activated)
        assertEquals(listOf(desc), host.activePacks())
    }

    @Test
    fun `同包重复挂载幂等且不重复入表`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("p1"))

        val second = host.mountDescriptor(descriptor("p1"))

        assertTrue(second is ChapterPackMountOutcome.AlreadyActive)
        assertEquals(1, host.activePacks().size)
    }

    @Test
    fun `多包同时共存互不挤掉`() {
        val host = ChapterPackHost()
        val a = descriptor("honglou")
        val b = descriptor("sanguo")

        host.mountDescriptor(a)
        host.mountDescriptor(b)

        assertEquals(
            setOf("honglou", "sanguo"),
            host.activePacks().map { it.id.normalized() }.toSet(),
        )
    }

    @Test
    fun `卸载只移除目标单包`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("a"))
        host.mountDescriptor(descriptor("b"))

        host.unmount("a")

        assertFalse(host.isActive(ChapterPackId("a")))
        assertTrue(host.isActive(ChapterPackId("b")))
    }

    @Test
    fun `卸载不存在的包安全收口不抛错`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("keep"))

        host.unmount("no-such")

        assertEquals(1, host.activePacks().size)
    }

    @Test
    fun `重复卸载幂等`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("x"))

        host.unmount("x")
        host.unmount("x")

        assertTrue(host.activePacks().isEmpty())
    }

    @Test
    fun `卸载后核心阅读仍可用且章节保留`() {
        val host = ChapterPackHost()
        host.coreReading.enterChapter("chapter-12")
        host.mountDescriptor(descriptor("tmp"))

        host.unmount("tmp")

        assertTrue(host.coreReading.readingAvailable())
        assertEquals("chapter-12", host.coreReading.currentChapterId())
    }

    @Test
    fun `卸载一包不改动其余包描述符`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("a", version = "1.0.0"))
        val b = descriptor("b", version = "2.1.0")
        host.mountDescriptor(b)

        host.unmount("a")

        val remaining = host.activePacks().single()
        assertEquals("b", remaining.id.normalized())
        assertEquals("2.1.0", remaining.version)
    }

    @Test
    fun `活动列表按 id 字典序稳定有序`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("zebra"))
        host.mountDescriptor(descriptor("apple"))
        host.mountDescriptor(descriptor("mango"))

        val first = host.activePacks().map { it.id.normalized() }

        assertEquals(listOf("apple", "mango", "zebra"), first)
        assertEquals(first, host.activePacks().map { it.id.normalized() })
    }

    @Test
    fun `摘要不符回滚内置版本并记录原因`() {
        val host = ChapterPackHost()
        val builtin = descriptor(
            "daguan",
            builtin = true,
            kind = ChapterPackKind.BUILTIN,
            version = "1.0.0",
            digest = "builtin-digest",
        )
        host.registerBuiltin(builtin)
        val external = descriptor("daguan", version = "9.9.9", digest = "evil-digest")

        val outcome = host.mountDescriptor(external, expectedDigest = "expected-ledger")

        assertTrue(outcome is ChapterPackMountOutcome.RolledBackToBuiltin)
        val rollback = (outcome as ChapterPackMountOutcome.RolledBackToBuiltin).rollback
        assertEquals(ChapterPackFailReason.DIGEST_MISMATCH, rollback.reason)
        assertEquals("1.0.0", rollback.builtinVersion)
        assertEquals("builtin-digest", host.activePacks().single().digest)
        assertEquals(1, host.rollbackRecords().size)
    }

    @Test
    fun `坏 JSON 解析为显式 Invalid 不抛异常`() {
        val result = ChapterPackDescriptor.parse("{not a json")

        assertTrue(result is ChapterPackParseResult.Invalid)
        assertEquals(
            ChapterPackInvalidReason.BAD_JSON,
            (result as ChapterPackParseResult.Invalid).reason,
        )

        val host = ChapterPackHost()
        val outcome = host.mountJson("{{{broken")

        assertTrue(outcome is ChapterPackMountOutcome.Failed)
    }

    @Test
    fun `缺标题字段解析为缺字段 Invalid`() {
        val json = """{"id":"p","digest":"abc","assets":[{"path":"s","size":1}]}"""

        val result = ChapterPackDescriptor.parse(json)

        assertTrue(result is ChapterPackParseResult.Invalid)
        assertEquals(
            ChapterPackInvalidReason.MISSING_TITLE,
            (result as ChapterPackParseResult.Invalid).reason,
        )
    }

    @Test
    fun `版本不支持回滚内置版本`() {
        val host = ChapterPackHost()
        host.registerBuiltin(
            descriptor(
                "hist",
                builtin = true,
                kind = ChapterPackKind.BUILTIN,
                version = "1.0.0",
                digest = "b-digest",
            ),
        )
        val json = """{"id":"hist","title":"历史剧","digest":"x","version":"2.0.0","schemaVersion":2,"assets":[{"path":"s","size":1}]}"""

        val outcome = host.mountJson(json)

        assertTrue(outcome is ChapterPackMountOutcome.RolledBackToBuiltin)
        val rollback = (outcome as ChapterPackMountOutcome.RolledBackToBuiltin).rollback
        assertEquals(ChapterPackFailReason.UNSUPPORTED_VERSION, rollback.reason)
        assertEquals("b-digest", host.activePacks().single().digest)
    }

    @Test
    fun `无内置可回滚时标记失败且不影响他包`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("good"))

        val outcome = host.mountDescriptor(
            descriptor("rogue", digest = "rogue"),
            expectedDigest = "ledger",
        )

        assertTrue(outcome is ChapterPackMountOutcome.Failed)
        assertEquals(
            ChapterPackFailReason.DIGEST_MISMATCH,
            (outcome as ChapterPackMountOutcome.Failed).reason,
        )
        assertTrue(host.isActive(ChapterPackId("good")))
        assertFalse(host.isActive(ChapterPackId("rogue")))
        assertNotNull(host.failedOf(ChapterPackId("rogue")))
    }

    @Test
    fun `坏存储恢复回落只含内置包`() {
        val brokenStore = object : ChapterPackStore {
            override fun loadActiveIds(): List<String>? = throw IllegalStateException("storage corrupt")
            override fun saveActiveIds(ids: List<String>) = Unit
        }
        val host = ChapterPackHost(store = brokenStore)
        host.registerBuiltin(
            descriptor("builtin-a", builtin = true, kind = ChapterPackKind.BUILTIN),
        )
        host.mountDescriptor(descriptor("external-x"))

        host.restore()

        assertEquals(listOf("builtin-a"), host.activeIds())
    }

    @Test
    fun `同 id 多版本只激活一个`() {
        val host = ChapterPackHost()
        host.mountDescriptor(descriptor("novel", version = "1.0.0", digest = "v1"))
        host.mountDescriptor(descriptor("novel", version = "1.1.0", digest = "v2"))

        assertEquals(1, host.activePacks().size)
        assertEquals("1.1.0", host.activePacks().single().version)
    }
}
