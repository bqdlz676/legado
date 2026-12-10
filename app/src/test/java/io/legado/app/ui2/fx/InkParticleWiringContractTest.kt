package io.legado.app.ui2.fx

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关粒子接线契约（纯 JVM 源码文本断言）。
 *
 * 收口点：渲染侧唯一收口在 [io.legado.app.ui2.fx.render.InkSplatCanvas]——读
 * `AppConfig.noParticle`，镜像到发射器 `enabled` 开关，关闭当帧跳过绘制；发射器本体
 * 只认 `enabled` 布尔，不读 SP，保持纯 JVM 可测。不在各个爆发调用点重复判定。
 */
class InkParticleWiringContractTest {

    @Test
    fun `canvas reads noParticle and mirrors the emitter gate once`() {
        val canvas = source("ui2/fx/render/InkSplatCanvas.kt")
        assertTrue(canvas.contains("val particlesDisabled = AppConfig.noParticle"))
        assertTrue(canvas.contains("emitter.enabled = !particlesDisabled"))
        assertTrue(canvas.contains("if (particlesDisabled) return@Canvas"))
    }

    @Test
    fun `emitter blocks new burst while disabled and stays pure jvm`() {
        val emitter = source("ui2/fx/particle/ParticleEmitter.kt")
        assertTrue(emitter.contains("var enabled: Boolean = true"))
        assertTrue(emitter.contains("if (!enabled) return"))
        // 物理件不得反向依赖配置层 / Android 上下文。
        assertTrue(!emitter.contains("AppConfig"))
        assertTrue(!emitter.contains("appCtx"))
    }

    private fun source(path: String): String = sequenceOf(
        File("src/main/java/io/legado/app/$path"),
        File("app/src/main/java/io/legado/app/$path"),
    ).first { it.isFile }.readText().replace("\r\n", "\n")
}
