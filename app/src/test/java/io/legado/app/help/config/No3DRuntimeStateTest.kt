package io.legado.app.help.config

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关 3D 实时态单测（纯 JVM，不起 Application / 不触 Compose）。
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
class No3DRuntimeStateTest {

    @After
    fun tearDown() {
        No3DRuntimeState.resetForTest()
    }

    @Test
    fun `初值回填持久化落盘值`() {
        // 桩口模拟 AppConfig.no3D 当前落盘 true；取流即按落盘值回填，不再硬编码 false。
        No3DRuntimeState.bindPersistedReader { true }
        assertTrue(No3DRuntimeState.no3DState.value)
        assertTrue(No3DRuntimeState.current)
    }

    @Test
    fun `未禁用落盘值回填默认出 3D`() {
        No3DRuntimeState.bindPersistedReader { false }
        assertFalse(No3DRuntimeState.no3DState.value)
        assertFalse(No3DRuntimeState.current)
    }

    @Test
    fun `写禁用后状态流快照跟随刷新`() {
        No3DRuntimeState.bindPersistedReader { false }
        No3DRuntimeState.publish(true)
        assertTrue(No3DRuntimeState.current)
        assertTrue(No3DRuntimeState.no3DState.value)
        No3DRuntimeState.publish(false)
        assertFalse(No3DRuntimeState.no3DState.value)
    }

    @Test
    fun `复位后下次取流重新回填落盘值`() {
        No3DRuntimeState.bindPersistedReader { true }
        assertTrue(No3DRuntimeState.no3DState.value)
        No3DRuntimeState.resetForTest()
        // 拆流后重绑另一落盘值，下次取流必须重新回填，不带旧流残留。
        No3DRuntimeState.bindPersistedReader { false }
        assertFalse(No3DRuntimeState.no3DState.value)
    }

    @Test
    fun `AppConfig 落盘口与实时态同步接线`() {
        val source = readProjectFile("app/src/main/java/io/legado/app/help/config/AppConfig.kt")
        // setter 落盘裸偏好后回写实时态，渲染面订阅流即可跟随。
        assertTrue(source.contains("No3DRuntimeState.setNo3D(value)"))
        // SP 监听分支回填：绕过 setter 的裸偏好写 / 备份恢复同样刷新实时态。
        assertTrue(source.contains("PreferKey.no3D -> No3DRuntimeState.setNo3D"))
        // 读取口径缺省回落 false（默认出 3D），与 noParticle 同族。
        assertTrue(source.contains("getPrefBoolean(PreferKey.no3D, false)"))
        assertEquals(true, source.contains("var no3D: Boolean"))
        // 真源在 AppConfig：getter 读持久化字段，不回流读实时态，避免两 object 相互递归。
        val blockStart = source.indexOf("var no3D: Boolean")
        val block = source.substring(blockStart, blockStart + 220)
        assertTrue(block.contains("getPrefBoolean"))
        assertFalse(block.contains("No3DRuntimeState.no3DState.value"))
        val stateSource = readProjectFile(
            "app/src/main/java/io/legado/app/help/config/No3DRuntimeState.kt"
        )
        // 流初值来自持久化桩 / AppConfig，不再出现硬编码 false 的流构造。
        assertFalse(stateSource.contains("MutableStateFlow(false)"))
        assertTrue(stateSource.contains("AppConfig.no3D"))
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
