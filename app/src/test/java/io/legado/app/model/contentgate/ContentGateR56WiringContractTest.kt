package io.legado.app.model.contentgate

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R56 接线收口契约（纯 JVM 源码对照，不实例化 Android 组件）。
 *
 * 守住两条接线：
 * - 白名单管理：ContentGate 暴露列表 / 撤销 / 清空，安全台仓库与屏接同一持久化通道；
 * - 图片字节闸：BookHelp.saveImage 落盘前走传输层 + 落盘层探针，失败构造 Review 留痕，不加重试。
 */
class ContentGateR56WiringContractTest {

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")

    private fun read(path: String): String =
        projectFile(path).readText().replace("\r\n", "\n")

    @Test
    fun `content gate exposes whitelist list revoke and clear on the stored channel`() {
        val gate = read("src/main/java/io/legado/app/model/ContentGate.kt")
        assertTrue(gate.contains("fun listWhitelist(): List<WhitelistEntry>"))
        assertTrue(gate.contains("fun removeWhitelist(kind: Kind, key: String)"))
        assertTrue(gate.contains("fun clearWhitelist()"))
        // 存储 key 形状不变；撤销 / 清空走既有 CacheManager 通道
        assertTrue(gate.contains("content_gate_whitelist_v1"))
        assertTrue(gate.contains("CacheManager.delete(WHITELIST_KEY)"))
    }

    @Test
    fun `security repository wires whitelist management to content gate`() {
        val repo = read("src/main/java/io/legado/app/ui/security/SecurityRepository.kt")
        assertTrue(repo.contains("fun loadWhitelist(): List<ContentGate.WhitelistEntry>"))
        assertTrue(repo.contains("fun revokeWhitelist(kind: ThreatKind, key: String)"))
        assertTrue(repo.contains("fun clearWhitelist()"))
        assertTrue(repo.contains("ContentGate.removeWhitelist(kind.toGateKind(), key)"))
        assertTrue(repo.contains("ContentGate.clearWhitelist()"))
    }

    @Test
    fun `security screen renders whitelist section with revoke and two-step clear`() {
        val screen = read("src/main/java/io/legado/app/ui/security/SecurityConsoleScreen.kt")
        assertTrue(screen.contains("SectionHeader(\"白名单\""))
        assertTrue(screen.contains("WhitelistCard(entry, onRevoke = { onRevokeWhitelist(entry) })"))
        assertTrue(screen.contains("onRevokeWhitelist: (ContentGate.WhitelistEntry) -> Unit"))
        assertTrue(screen.contains("onClearWhitelist: () -> Unit"))
        // 二次确认：先武装「确认清空？」，二次点击才真正清空
        assertTrue(screen.contains("确认清空？"))
    }

    @Test
    fun `book help probes bytes before write and routes bad image to review without retry`() {
        val help = read("src/main/java/io/legado/app/help/book/BookHelp.kt")
        assertTrue(help.contains("ImageByteProbe.inspectTransport(fetched.raw, fetched.declaredLength)"))
        assertTrue(help.contains("ImageByteProbe.inspectPayload(fetched.decoded)"))
        assertTrue(help.contains("ruleId = \"IM_BAD_IMAGE_BYTES\""))
        assertTrue(help.contains("ContentGate.Verdict.Review(badReason, evidence)"))
        // 探针判定在 writeImage 之前；不新增阻塞重试循环
        val probeAt = help.indexOf("ImageByteProbe.inspectTransport")
        val writeAt = help.indexOf("writeImage(book, src, fetched.decoded)")
        assertTrue(probeAt in 0..writeAt)
        assertTrue(!help.contains("while (true)"))
    }
}
