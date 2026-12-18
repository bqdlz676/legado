package io.legado.app.core.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单一权限说明器内核单测（纯 JVM，不依赖 Android 运行时）。
 *
 * 锁定四类路径：首次拒绝 / 再次拒绝 / 永久拒绝 / 设置页缺失或跳转失败；
 * 另覆盖主流厂商手动路径命中、未知厂商回落通用、替代方案字段齐全、不循环弹窗、
 * 三段式字段非空、应用分身提醒存在、空/未知权限回落诊断不崩、状态机吸收态。
 */
class PermissionKernelTest {

    // ① 首次拒绝：展示三段式说明 + 替代方案，不立即循环再弹。
    @Test
    fun firstDenialShowsExplainerWithoutRePrompt() {
        val explainer = PermissionExplainers.forKind(PermissionKind.CAMERA)
        val decision = DenialFlowPolicy.decide(DenialStatus.DENIED_ONCE, explainer)

        assertEquals(DenialPhase.FIRST_DENIAL, decision.phase)
        assertNotNull(decision.explainer)
        assertTrue(decision.explainer!!.isComplete)
        assertTrue(decision.alternatives.isNotEmpty())
        assertFalse(decision.repeatPrompt)
        assertTrue(decision.message.isNotBlank())
    }

    // ② 再次拒绝：给永久拒绝引导，提示可去系统设置。
    @Test
    fun secondDenialGuidesPermanentDenial() {
        val next = DenialStatus.DENIED_ONCE.recordDeny()
        assertEquals(DenialStatus.DENIED_TWICE, next)

        val explainer = PermissionExplainers.forKind(PermissionKind.NOTIFICATION)
        val decision = DenialFlowPolicy.decide(next, explainer)

        assertEquals(DenialPhase.SECOND_DENIAL, decision.phase)
        assertFalse(decision.repeatPrompt)
        assertTrue(decision.message.contains("系统设置"))
        assertTrue(decision.alternatives.isNotEmpty())
    }

    // ③ 永久拒绝：引导去系统设置；可跳转时带入口提示。
    @Test
    fun permanentDenialGuidesSettingsAndManualPath() {
        val next = DenialStatus.DENIED_TWICE.recordDeny()
        assertEquals(DenialStatus.PERMANENTLY_DENIED, next)

        val explainer = PermissionExplainers.forKind(PermissionKind.STORAGE)
        val decision = DenialFlowPolicy.decide(next, explainer)
        assertEquals(DenialPhase.PERMANENT_DENIAL, decision.phase)
        assertFalse(decision.repeatPrompt)

        val route = SettingsRouteResolver.resolve(DeviceVendor.HONOR, settingsLaunchable = true)
        assertTrue(route.available)
        assertTrue(route.settingsHint.isNotBlank())
        assertTrue(route.manualPath.isNotBlank())
    }

    // ④ 设置页缺失/跳转失败：available=false，回落手动路径，不崩溃。
    @Test
    fun settingsLaunchFailureFallsBackToManualPath() {
        val route = SettingsRouteResolver.resolve(DeviceVendor.XIAOMI, settingsLaunchable = false)

        assertFalse(route.available)
        assertTrue(route.settingsHint.isBlank())
        assertTrue(route.manualPath.isNotBlank())
        assertTrue(route.dualSpaceReminder.isNotBlank())
    }

    // ⑤ 主流厂商手动路径命中各自入口文案。
    @Test
    fun mainstreamVendorManualPathHit() {
        val huawei = SettingsRouteResolver.manualPath(DeviceVendor.HUAWEI)
        val xiaomi = SettingsRouteResolver.manualPath(DeviceVendor.XIAOMI)
        val oppo = SettingsRouteResolver.manualPath(DeviceVendor.OPPO)
        val vivo = SettingsRouteResolver.manualPath(DeviceVendor.VIVO)
        val honor = SettingsRouteResolver.manualPath(DeviceVendor.HONOR)

        assertTrue(huawei.contains("应用和服务"))
        assertTrue(xiaomi.contains("授权管理"))
        assertTrue(oppo.contains("权限管理"))
        assertTrue(vivo.contains("应用与权限"))
        assertTrue(honor.contains("应用和服务"))
    }

    // ⑥ 未知厂商/空串回落通用手动路径，归类 OTHER。
    @Test
    fun unknownVendorFallsBackGenericPath() {
        assertEquals(DeviceVendor.OTHER, SettingsRouteResolver.fromRaw("zzz-brand"))
        assertEquals(DeviceVendor.OTHER, SettingsRouteResolver.fromRaw(""))
        assertEquals(DeviceVendor.OTHER, SettingsRouteResolver.fromRaw("  "))

        val route = SettingsRouteResolver.resolve("unknown-device", settingsLaunchable = false)
        assertEquals(DeviceVendor.OTHER, route.vendor)
        assertTrue(route.manualPath.contains("应用管理"))
    }

    // ⑦ 替代方案字段齐全：每条 label/detail 均非空白。
    @Test
    fun alternativesFieldsComplete() {
        PermissionKind.entries.forEach { kind ->
            val explainer = PermissionExplainers.forKind(kind)
            assertTrue("${kind.code} 替代方案为空", explainer.alternatives.isNotEmpty())
            explainer.alternatives.forEach { alt ->
                assertTrue("${kind.code} 替代方案 label 空白", alt.label.isNotBlank())
                assertTrue("${kind.code} 替代方案 detail 空白", alt.detail.isNotBlank())
            }
        }
    }

    // ⑧ 不循环弹窗：同一状态连续两次决策，第二次不再弹同一说明。
    @Test
    fun noRepeatPopupOnConsecutiveDecisions() {
        val explainer = PermissionExplainers.forKind(PermissionKind.LOCATION)
        val first = DenialFlowPolicy.decide(DenialStatus.DENIED_ONCE, explainer)
        val second = DenialFlowPolicy.decide(DenialStatus.DENIED_ONCE, explainer)

        assertTrue(DenialFlowPolicy.shouldPrompt(null, first))
        assertFalse(DenialFlowPolicy.shouldPrompt(first, second))
        assertTrue(DenialFlowPolicy.isRepeat(first, second))
        assertFalse(second.repeatPrompt)
    }

    // ⑨ 三段式字段非空：场景/用途/拒绝后仍可用功能逐条非空白。
    @Test
    fun threeSegmentFieldsNonBlank() {
        PermissionKind.entries.forEach { kind ->
            val explainer = PermissionExplainers.forKind(kind)
            assertTrue("${kind.code} 触发场景空白", explainer.sceneTrigger.isNotBlank())
            assertTrue("${kind.code} 用途空白", explainer.purpose.isNotBlank())
            assertTrue("${kind.code} 拒绝后可用清单为空", explainer.availableAfterDeny.isNotEmpty())
            assertTrue(explainer.availableAfterDeny.all { it.isNotBlank() })
            assertTrue(explainer.isComplete)
        }
    }

    // ⑩ 应用分身提醒存在：每个厂商路由都带「分身 + 两边」提醒。
    @Test
    fun dualSpaceReminderPresent() {
        DeviceVendor.entries.forEach { vendor ->
            val route = SettingsRouteResolver.resolve(vendor, settingsLaunchable = true)
            assertTrue("${vendor} 分身提醒缺失", route.dualSpaceReminder.contains("分身"))
            assertTrue("${vendor} 两边授权提醒缺失", route.dualSpaceReminder.contains("两边"))
        }
    }

    // ⑪ 空/未知权限回落诊断说明器，不崩且三段式齐备。
    @Test
    fun unknownOrBlankPermissionFallsBackDiagnostic() {
        val blank = PermissionExplainers.forCode("")
        val unknown = PermissionExplainers.forCode("nope_permission")

        assertNull(blank.kind)
        assertNull(unknown.kind)
        assertTrue(blank.isComplete)
        assertTrue(unknown.isComplete)
        assertTrue(blank.alternatives.isNotEmpty())
        assertTrue(unknown.alternatives.isNotEmpty())
        assertTrue(blank.sceneTrigger.isNotBlank())
        assertTrue(blank.purpose.isNotBlank())
    }

    // ⑫ 状态机吸收态：永久拒绝/已授权重复拒绝不再迁移；主链逐态迁移正确。
    @Test
    fun stateMachineAbsorbsTerminalStates() {
        var status = DenialStatus.NOT_REQUESTED
        status = status.recordDeny()
        assertEquals(DenialStatus.DENIED_ONCE, status)
        status = status.recordDeny()
        assertEquals(DenialStatus.DENIED_TWICE, status)
        status = status.recordDeny()
        assertEquals(DenialStatus.PERMANENTLY_DENIED, status)
        status = status.recordDeny()
        assertEquals(DenialStatus.PERMANENTLY_DENIED, status)

        assertEquals(DenialStatus.GRANTED, DenialStatus.GRANTED.recordDeny())

        val grantedDecision = DenialFlowPolicy.decide(
            DenialStatus.GRANTED,
            PermissionExplainers.forKind(PermissionKind.CLIPBOARD),
        )
        assertEquals(DenialPhase.NONE, grantedDecision.phase)
        assertFalse(DenialFlowPolicy.shouldPrompt(null, grantedDecision))
    }
}
