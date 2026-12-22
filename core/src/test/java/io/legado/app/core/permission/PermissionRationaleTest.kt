package io.legado.app.core.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PRIV-PERM-01 权限三段式说明器内核测试。
 * 断言：三段式（场景/用途/拒绝后仍可用）齐备；拒绝替代方案在位；设置跳转失败给厂商手动路径；
 * 未登记权限回落通用说明；防循环弹窗阈值。纯 JVM。
 */
class PermissionRationaleTest {

    @Test
    fun `camera rationale has three parts and alternatives`() {
        val r = PermissionRationaleCatalog.rationaleFor(PermissionRationaleCatalog.PERMISSION_CAMERA)
        assertTrue(r.scene.isNotBlank())
        assertTrue(r.usage.isNotBlank())
        assertTrue(r.keptCapabilities.isNotEmpty())
        assertTrue(r.alternatives.isNotEmpty())
    }

    @Test
    fun `unknown permission falls back to generic rationale`() {
        val r = PermissionRationaleCatalog.rationaleFor("unknown_perm")
        assertTrue(r.scene.isNotBlank())
        assertTrue(r.keptCapabilities.isNotEmpty())
    }

    @Test
    fun `manual path carries steps and clone hint`() {
        val path = PermissionRationaleCatalog.manualPathFor(
            PermissionRationaleCatalog.PERMISSION_NOTIFICATION, vendor = null,
        )
        assertTrue(path.steps.size >= 3)
        assertTrue(path.cloneHint.isNotBlank())
        assertEquals("本机系统", path.vendorLabel)
    }

    @Test
    fun `deny gate threshold prevents loop dialog`() {
        assertEquals(5, PermissionRationaleCatalog.DENY_GATE_THRESHOLD)
    }
}
