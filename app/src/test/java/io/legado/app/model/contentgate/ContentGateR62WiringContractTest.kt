package io.legado.app.model.contentgate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R62 接线收口契约（纯 JVM 源码对照，不实例化 Android 组件）。
 *
 * 守住两条接线：
 * - 复核队列：Review 结论入账 ContentGate 复核台账（CacheManager 永久口径，不新增 Room
 *   实体 / DAO），安全台仓库三动作接同一通道；
 * - 媒体探针：MEDIA_URL 判定接收 MediaProbe 采样输入，时长未知回落原判定，不下载媒体。
 */
class ContentGateR62WiringContractTest {

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")

    private fun read(path: String): String =
        projectFile(path).readText().replace("\r\n", "\n")

    @Test
    fun `content gate persists review queue and manual deny on existing cache channel`() {
        val gate = read("src/main/java/io/legado/app/model/ContentGate.kt")
        // 复核队列台账 key 与人工拦截名单 key（CacheManager 永久口径）
        assertTrue(gate.contains("content_gate_review_queue_v1"))
        assertTrue(gate.contains("content_gate_deny_v1"))
        assertTrue(gate.contains("fun enqueueReview("))
        assertTrue(gate.contains("fun resolveReview("))
        assertTrue(gate.contains("fun addDeny("))
        assertTrue(gate.contains("REVIEW_QUEUE_MAX"))
        // 不新增 Room 实体 / DAO：闸门层不直连 appDb / Room
        assertFalse(gate.contains("appDb"))
        assertFalse(gate.contains("Room"))
    }

    @Test
    fun `security repository wires three review actions to content gate`() {
        val repo = read("src/main/java/io/legado/app/ui/security/SecurityRepository.kt")
        assertTrue(repo.contains("fun loadReviewQueue(): List<ReviewQueueEntry>"))
        assertTrue(repo.contains("fun allowReview(entry: ReviewQueueEntry)"))
        assertTrue(repo.contains("fun dropReview(entry: ReviewQueueEntry)"))
        assertTrue(repo.contains("fun ignoreReview(entry: ReviewQueueEntry)"))
        // 放行写白名单；拦截写人工拦截名单；三动作都回写复核台账处置状态
        assertTrue(repo.contains("ContentGate.addWhitelist(entry.kind.toGateKind(), gateKey(entry))"))
        assertTrue(repo.contains("ContentGate.addDeny(entry.kind.toGateKind(), gateKey(entry))"))
        assertTrue(repo.contains("ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_ALLOWED"))
        assertTrue(repo.contains("ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_DROPPED"))
        assertTrue(repo.contains("ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_IGNORED"))
    }

    @Test
    fun `security screen renders review queue section with three actions`() {
        val screen = read("src/main/java/io/legado/app/ui/security/SecurityConsoleScreen.kt")
        assertTrue(screen.contains("SectionHeader(\"复核队列\""))
        assertTrue(screen.contains("ReviewQueueCard("))
        assertTrue(screen.contains("onAllowReview: (ReviewQueueEntry) -> Unit"))
        assertTrue(screen.contains("onDropReview: (ReviewQueueEntry) -> Unit"))
        assertTrue(screen.contains("onIgnoreReview: (ReviewQueueEntry) -> Unit"))
        // 空态文案
        assertTrue(screen.contains("暂无待复核"))
    }

    @Test
    fun `activity dispatches review actions through repository`() {
        val activity = read("src/main/java/io/legado/app/ui/security/SecurityConsoleActivity.kt")
        assertTrue(activity.contains("SecurityRepository.allowReview(entry)"))
        assertTrue(activity.contains("SecurityRepository.dropReview(entry)"))
        assertTrue(activity.contains("SecurityRepository.ignoreReview(entry)"))
    }

    @Test
    fun `media probe carries sampled duration without downloading media`() {
        val gate = read("src/main/java/io/legado/app/model/ContentGate.kt")
        assertTrue(gate.contains("data class MediaProbe("))
        assertTrue(gate.contains("durationMs: Long?"))
        val provider = read("src/main/java/io/legado/app/model/contentgate/DefaultGateRuleProvider.kt")
        assertTrue(provider.contains("MD_SHORT_AD_CLIP"))
        // 时长未知（durationMs == null）时短切片规则不生效
        assertTrue(provider.contains("durationMs != null && durationMs <= GateSignatures.adClipMaxMs"))
        // 判定过程不发起连接：媒体规则不引用 HTTP 客户端 / 下载器
        assertFalse(provider.contains("OkHttpClient"))
        assertFalse(provider.contains("HttpURLConnection"))
    }
}
