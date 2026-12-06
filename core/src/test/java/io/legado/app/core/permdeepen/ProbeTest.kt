package io.legado.app.core.permdeepen

import io.legado.app.core.permdeepen.probe.ProbeCapability
import io.legado.app.core.permdeepen.probe.ProbeEntry
import io.legado.app.core.permdeepen.probe.ProbeReport
import io.legado.app.core.permdeepen.probe.ProbeRunner
import io.legado.app.core.permdeepen.probe.ProbeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 能力探测单测（纯 JVM，不依赖 Android 运行时）。
 * 锁定：权限→能力归因、一次探测多项、未知权限落 UNKNOWN 不抛、空白标识兜底、
 * 信号计数、顺序回写、大小写不敏感、重复标识逐条保留、矛盾信号拒绝优先、确定性、时刻透传。
 */
class ProbeTest {

    private fun probe(
        keys: List<String>,
        granted: Set<String> = emptySet(),
        denied: Set<String> = emptySet(),
        nowMs: Long = 1736200000000L,
    ): ProbeReport = ProbeRunner.probe(keys, granted, denied, nowMs)

    @Test
    fun `granted entry maps to capability and granted status`() {
        // 主路径：已授标识归因到本地存储能力，状态 GRANTED。
        val report = probe(listOf("storage"), granted = setOf("storage"))
        val entry: ProbeEntry = report.entries.first()
        assertEquals("状态已授", ProbeStatus.GRANTED, entry.status)
        assertEquals("归因本地存储", ProbeCapability.LOCAL_STORAGE, entry.capability)
    }

    @Test
    fun `denied entry carries capability and denied status`() {
        // 拒绝路径：已拒标识归因能力不变，状态 DENIED。
        val report = probe(listOf("network"), denied = setOf("network"))
        val entry = report.entries.first()
        assertEquals("状态已拒", ProbeStatus.DENIED, entry.status)
        assertEquals("归因联网获取", ProbeCapability.NETWORK_FETCH, entry.capability)
    }

    @Test
    fun `unregistered permission yields unknown and null capability without throwing`() {
        // 未知权限：未登记串落 UNKNOWN，能力为 null，整轮不抛异常。
        val report = probe(listOf("telephony"))
        val entry = report.entries.first()
        assertEquals("未知状态", ProbeStatus.UNKNOWN, entry.status)
        assertNull("未知权限不归因", entry.capability)
    }

    @Test
    fun `registered key without signal stays unknown with capability`() {
        // 已登记但两组信号都没命中：仍落 UNKNOWN，能力保留供后续再探测。
        val report = probe(listOf("location"))
        val entry = report.entries.first()
        assertEquals("无信号按未知", ProbeStatus.UNKNOWN, entry.status)
        assertTrue("能力已归因", entry.capability == ProbeCapability.LOCATION)
    }

    @Test
    fun `blank key falls back to unknown entry`() {
        // 空白标识：归一为空串，未知收口，不抛空指针。
        val report = probe(listOf("   "))
        val entry = report.entries.first()
        assertEquals("空标识", "", entry.permKey)
        assertEquals("空白按未知", ProbeStatus.UNKNOWN, entry.status)
        assertNull("空白不归因", entry.capability)
    }

    @Test
    fun `multi item probe preserves input order`() {
        // 一次探测多项：条目顺序与入参序列逐项对齐。
        val report = probe(
            keys = listOf("microphone", "notification", "storage"),
            granted = setOf("storage"),
        )
        assertEquals("条目数对齐", 3, report.entries.size)
        assertEquals("首条麦克风", "microphone", report.entries[0].permKey)
        assertEquals("次条通知", "notification", report.entries[1].permKey)
        assertEquals("末条存储", "storage", report.entries[2].permKey)
    }

    @Test
    fun `derived counts split granted denied unknown`() {
        // 派生计数：已授 / 已拒 / 未知三档逐条累计，不重不漏。
        val report = probe(
            keys = listOf("storage", "network", "location", "telephony"),
            granted = setOf("storage"),
            denied = setOf("network"),
        )
        assertEquals("已授 1", 1, report.grantedCount)
        assertEquals("已拒 1", 1, report.deniedCount)
        assertEquals("未知 2", 2, report.unknownCount)
    }

    @Test
    fun `same input reproduces identical report deterministically`() {
        // 可复现：同一份入参两次探测，标识 / 能力 / 状态逐项相等，不读时钟随机源。
        val keys = listOf("storage", "microphone", "telephony")
        val granted = setOf("storage")
        val first = probe(keys, granted)
        val second = probe(keys, granted)
        assertEquals("条目数一致", first.entries.size, second.entries.size)
        first.entries.zip(second.entries).forEach { (a, b) ->
            assertEquals("标识一致", a.permKey, b.permKey)
            assertEquals("能力一致", a.capability, b.capability)
            assertEquals("状态一致", a.status, b.status)
        }
    }

    @Test
    fun `entry lookup and granted convenience predicate`() {
        // 回源查找：首见命中；isGranted 仅对 GRANTED 返回 true。
        val report = probe(listOf("storage", "network"), granted = setOf("storage"))
        assertTrue("查到存储条目", report.entryFor("storage") != null)
        assertTrue("存储已授判定", report.isGranted("storage"))
        assertFalse("网络未授判定", report.isGranted("network"))
        assertNull("未登记标识查不到", report.entryFor("telephony"))
    }

    @Test
    fun `mapping is case and space insensitive`() {
        // 归一化：大写与首尾空白不影响能力归因。
        val report = probe(listOf("  MICROPHONE  "), granted = setOf("microphone"))
        val entry = report.entries.first()
        assertEquals("归一标识", "microphone", entry.permKey)
        assertEquals("归因麦克风", ProbeCapability.VOICE_MIC, entry.capability)
    }

    @Test
    fun `duplicate keys retained per occurrence`() {
        // 重复标识不去重：按出现次数逐条保留，计数同步重复累计。
        val report = probe(listOf("storage", "storage"), granted = setOf("storage"))
        assertEquals("重复条目 2", 2, report.entries.size)
        assertEquals("已授计数 2", 2, report.grantedCount)
    }

    @Test
    fun `contradictory signals resolve to denied by least privilege`() {
        // 矛盾信号：同一标识同时进两组，拒绝优先收口，避免误判已授权。
        val report = probe(
            listOf("notification"),
            granted = setOf("notification"),
            denied = setOf("notification"),
        )
        assertEquals("拒绝优先", ProbeStatus.DENIED, report.entries.first().status)
    }

    @Test
    fun `probe timestamp is injected and passed through`() {
        // 时刻戳：本包不读系统时钟，入参 nowMs 原样透传到快照。
        val report = probe(listOf("storage"), nowMs = 1736209999111L)
        assertEquals("时刻透传", 1736209999111L, report.atMs)
    }
}
