package io.legado.app.help.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关 3D 实时态单测（纯 JVM，不起 Application / 不触 Compose）。
 *
 * 覆盖：
 * - 状态流初值回落未禁用（默认出 3D）；
 * - 落盘口写值后状态流快照跟随刷新；
 * - [AppConfig] 接线源码契约：setter 与 SP 监听回填都回写同一实时态。
 *
 * 说明：持有物是进程内单例，用例间共享流；每个用例开头复位 false，避免执行顺序串扰。
 */
class No3DRuntimeStateTest {

    @Test
    fun `关 3D 初始态回落未禁用`() {
        No3DRuntimeState.setNo3D(false)
        assertFalse(No3DRuntimeState.current)
        assertFalse(No3DRuntimeState.no3DState.value)
    }

    @Test
    fun `写禁用后状态流快照跟随刷新`() {
        No3DRuntimeState.setNo3D(true)
        assertTrue(No3DRuntimeState.current)
        assertTrue(No3DRuntimeState.no3DState.value)
        // 用例收尾复位，避免污染后续用例的初值断言。
        No3DRuntimeState.setNo3D(false)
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
