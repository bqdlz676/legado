package io.legado.app.core.downloadstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AutoBehaviorPolicy] 开关策略单测（纯 JVM，配置表注入）。
 *
 * 覆盖：显式开启；显式关闭提示含修改路径；未知 / 缺失配置回落安全默认（关闭）；
 * 开启时不带关闭提示。
 */
class AutoBehaviorPolicyTest {

    @Test
    fun `显式开启 允许行为且不带提示`() {
        val policy = AutoBehaviorPolicy.fromMap(
            mapOf(AutoBehavior.AUTO_DOWNLOAD to true),
        )
        val decision = policy.decide(AutoBehavior.AUTO_DOWNLOAD)
        assertTrue(decision.enabled)
        assertNull(decision.disabledHint)
    }

    @Test
    fun `显式关闭 提示含修改路径`() {
        val policy = AutoBehaviorPolicy.fromMap(
            mapOf(AutoBehavior.AUTO_CLEANUP to false),
        )
        val decision = policy.decide(AutoBehavior.AUTO_CLEANUP)
        assertFalse(decision.enabled)
        val hint = decision.disabledHint
        assertNotNull(hint)
        assertTrue(hint!!.contains("设置-存储与缓存"))
        assertTrue(hint.contains("自动清理缓存"))
    }

    @Test
    fun `未知缺失配置 回落保守默认关闭`() {
        val policy = AutoBehaviorPolicy.fromMap(emptyMap())
        assertFalse(policy.isEnabled(AutoBehavior.AUTO_PLAY))
        val decision = policy.decide(AutoBehavior.AUTO_PLAY)
        assertFalse(decision.enabled)
        assertNotNull(decision.disabledHint)
    }

    @Test
    fun `修改路径按行为分别登记`() {
        assertEquals("设置-下载管理", AutoBehavior.AUTO_DOWNLOAD.settingsPath)
        assertEquals("设置-存储与缓存", AutoBehavior.AUTO_CLEANUP.settingsPath)
        assertEquals("设置-播放与听书", AutoBehavior.AUTO_PLAY.settingsPath)
    }
}
