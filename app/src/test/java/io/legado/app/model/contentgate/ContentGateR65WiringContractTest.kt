package io.legado.app.model.contentgate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R65 接线收口契约（纯 JVM 源码对照，不实例化 Android 组件）。
 *
 * 守住 R62 留下的唯一缺口：播放器侧把 [ContentGate.mediaProbeResolver] 真正装上——
 * 媒体开始播放时采样真实时长送入 ContentGate，取不到记 null、不拿 0 冒充；
 * 解析器幂等注册，release 摘除条目；闸门层公开签名与既有规则单测不动。
 */
class ContentGateR65WiringContractTest {

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")

    private fun read(path: String): String =
        projectFile(path).readText().replace("\r\n", "\n")

    @Test
    fun `gate resolver seam keeps its original public signature and consumption point`() {
        val gate = read("src/main/java/io/legado/app/model/ContentGate.kt")
        // 接缝签名原样保留：可注入的 URL -> MediaProbe 解析器，本次不改闸门公开 API
        assertTrue(gate.contains("var mediaProbeResolver: ((String) -> MediaProbe)? = null"))
        // 消费点：入参未带时长时按 URL 回查解析器；补采结果时长仍为 null 则丢弃，回落原判定
        assertTrue(gate.contains("mediaProbeResolver?.invoke(url)?.takeIf { it.durationMs != null }"))
    }

    @Test
    fun `player manager installs resolver idempotently and samples real duration at playback start`() {
        val manager = read("src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt")
        // 幂等注册：安装标记 + 同步收口，重复进入不叠加、不重复闭包
        assertTrue(manager.contains("@Volatile"))
        assertTrue(manager.contains("resolverInstalled"))
        assertTrue(manager.contains("@Synchronized"))
        // 未命中回退 UNKNOWN（durationMs=null，即取不到记 null）；闸门侧 takeIf 仍按未知时长回落原判定。
        assertTrue(manager.contains("ContentGate.mediaProbeResolver = { url -> probeByUrl[url] ?: ContentGate.MediaProbe.UNKNOWN }"))
        // 采样时点：override fun start()（媒体开始播放，非构造、非点击）内回写探针
        assertTrue(manager.contains("override fun start()"))
        assertTrue(manager.contains("recordCurrentProbe()"))
        // 未知时长记 null：getDuration() ≤ 0（含 Exo TIME_UNSET=-1）不作为正时长入表，不传 0 冒充
        assertTrue(manager.contains("durationMs = getDuration().takeIf { it > 0 }"))
    }

    @Test
    fun `player releases probe entry on teardown without leaking listener`() {
        val manager = read("src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt")
        // release 按当前 URL 摘除条目并清空本地身份，探针表不随实例残留
        assertTrue(manager.contains("probeByUrl.remove(it)"))
        assertTrue(manager.contains("mediaUrl = null"))
        // 解析器闭包只回查探针表，不注册 ExoPlayer 监听 / 后台线程，无监听泄漏面
        assertFalse(manager.contains("addListener"))
        assertFalse(manager.contains("Thread("))
    }

    @Test
    fun `player side does not parse redirect hops or download media`() {
        val manager = read("src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt")
        // redirectHops 由闸门静态解析 URL 得出；播放器侧不解析跳转层数、不凑数
        assertFalse(manager.contains("redirectHops("))
        assertFalse(manager.contains("queryParams"))
        // 播放器侧不下载媒体、不发 HTTP：不引用 HTTP 客户端 / 下载器
        assertFalse(manager.contains("OkHttpClient"))
        assertFalse(manager.contains("HttpURLConnection"))
        assertFalse(manager.contains("okhttp"))
    }

    @Test
    fun `player public api surface stays unchanged`() {
        val manager = read("src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt")
        // 既有覆盖方法签名原样保留（其余 11 个解码 / 播放文件依赖）
        assertTrue(manager.contains("override fun initVideoPlayer("))
        assertTrue(manager.contains("override fun getDuration(): Long"))
        assertTrue(manager.contains("override fun release()"))
        assertTrue(manager.contains("override fun isPlaying(): Boolean"))
        // 采样表 / 安装 / 回写全部 private 收口，未向外暴露新公开成员
        assertTrue(manager.contains("private val probeByUrl"))
        assertTrue(manager.contains("private fun recordCurrentProbe()"))
    }
}
