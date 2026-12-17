package io.legado.app.help.config

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关粒子实时态单测（纯 JVM，不起 Application / 不触 Compose）。
 *
 * 覆盖：
 * - 流初值按持久化落盘值回填，不再硬编码 false（冷启动落盘 true 不再被顶成 false）；
 * - 落盘口写值后状态流快照跟随刷新；
 * - [resetForTest] 拆流后下次取流重新回填落盘值，用例间不串扰；
 * - [AppConfig] 接线源码契约：getter 读持久化字段（不回流读实时态，避免相互递归），
 *   setter 与 SP 监听回填都回写同一实时态。
 *
 * 说明：持有物是进程内单例，用例间共享；[After] 统一解绑桩并拆流，避免执行顺序串扰。
 */
class NoParticleRuntimeStateTest {

    @After
    fun tearDown() {
        NoParticleRuntimeState.resetForTest()
    }

    @Test
    fun `初值回填持久化落盘值`() {
        // 桩口模拟 AppConfig.noParticle 当前落盘 true；取流即按落盘值回填，不再硬编码 false。
        NoParticleRuntimeState.bindPersistedReader { true }
        assertTrue(NoParticleRuntimeState.particleDisabledState.value)
        assertTrue(NoParticleRuntimeState.current)
    }

    @Test
    fun `未禁用落盘值回填默认出粒子`() {
        NoParticleRuntimeState.bindPersistedReader { false }
        assertFalse(NoParticleRuntimeState.particleDisabledState.value)
        assertFalse(NoParticleRuntimeState.current)
    }

    @Test
    fun `写禁用后状态流快照跟随刷新`() {
        NoParticleRuntimeState.bindPersistedReader { false }
        NoParticleRuntimeState.publish(true)
        assertTrue(NoParticleRuntimeState.current)
        assertTrue(NoParticleRuntimeState.particleDisabledState.value)
        NoParticleRuntimeState.publish(false)
        assertFalse(NoParticleRuntimeState.particleDisabledState.value)
    }

    @Test
    fun `复位后下次取流重新回填落盘值`() {
        NoParticleRuntimeState.bindPersistedReader { true }
        assertTrue(NoParticleRuntimeState.particleDisabledState.value)
        NoParticleRuntimeState.resetForTest()
        // 拆流后重绑另一落盘值，下次取流必须重新回填，不带旧流残留。
        NoParticleRuntimeState.bindPersistedReader { false }
        assertFalse(NoParticleRuntimeState.particleDisabledState.value)
    }

    @Test
    fun `AppConfig 落盘口与实时态同步接线`() {
        val source = readProjectFile("app/src/main/java/io/legado/app/help/config/AppConfig.kt")
        // setter 落盘裸偏好后回写实时态，渲染面订阅流即可跟随。
        assertTrue(source.contains("NoParticleRuntimeState.setNoParticle(value)"))
        // SP 监听分支回填：绕过 setter 的裸偏好写 / 备份恢复同样刷新实时态。
        assertTrue(source.contains("PreferKey.noParticle -> NoParticleRuntimeState.setNoParticle"))
        // 读取口径缺省回落 false（默认出粒子），与 no3D 同族。
        assertTrue(source.contains("getPrefBoolean(PreferKey.noParticle, false)"))
        assertEquals(true, source.contains("var noParticle: Boolean"))
        // 真源在 AppConfig：getter 读持久化字段，不回流读实时态，避免两 object 相互递归。
        val blockStart = source.indexOf("var noParticle: Boolean")
        val block = source.substring(blockStart, blockStart + 220)
        assertTrue(block.contains("getPrefBoolean"))
        assertFalse(block.contains("NoParticleRuntimeState.particleDisabledState.value"))
        val stateSource = readProjectFile(
            "app/src/main/java/io/legado/app/help/config/NoParticleRuntimeState.kt"
        )
        // 流初值来自持久化桩 / AppConfig，不再出现硬编码 false 的流构造。
        assertFalse(stateSource.contains("MutableStateFlow(false)"))
        assertTrue(stateSource.contains("AppConfig.noParticle"))
    }

    private fun readProjectFile(path: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        return generateSequence(File(userDir)) { it.parentFile }
            .map { File(it, path) }
            .first { it.isFile }
            .readText()
            .replace("\r\n", "\n")
    }
}
