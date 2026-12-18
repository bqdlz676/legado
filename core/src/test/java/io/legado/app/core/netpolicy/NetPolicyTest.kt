package io.legado.app.core.netpolicy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DL-NET-01 网络策略三档逐档验证（落文3.0 总规格 v3 §6.6）。
 * 纯 JVM 单测：三档 × WiFi/CELLULAR/NONE 开关、已下载不阻断、kill switch 兜底、
 * 未知值回落、书架询问占用、暂不下载不阻断阅读、格式化稳定与空输入兜底。
 */
class NetPolicyTest {

    // —— WIFI_ONLY 档：仅 WiFi 放行 ——

    @Test
    fun wifiOnly_wifi_allowed() {
        val decision = NetPolicy.decide(
            NetworkMode.WIFI_ONLY, NetAction.AUTO_DOWNLOAD, NetNetwork.WIFI, false
        )
        assertTrue(decision.allowed)
        assertEquals(DecisionKind.ALLOWED, decision.kind)
        assertNull(decision.changePathHint)
    }

    @Test
    fun wifiOnly_cellular_denied_noTraffic() {
        // 规格断言：移动网络档不自动跑流量；被拦时给出设置路径提示。
        val decision = NetPolicy.decide(
            NetworkMode.WIFI_ONLY, NetAction.AUTO_DOWNLOAD, NetNetwork.CELLULAR, false
        )
        assertFalse(decision.allowed)
        assertEquals(DecisionKind.BLOCKED_BY_POLICY, decision.kind)
        assertEquals(NetDecision.CHANGE_PATH_HINT, decision.changePathHint)
        assertTrue(decision.reason.contains("移动网络"))
    }

    @Test
    fun wifiOnly_none_offlineDenied() {
        val decision = NetPolicy.decide(
            NetworkMode.WIFI_ONLY, NetAction.AUTO_DOWNLOAD, NetNetwork.NONE, false
        )
        assertFalse(decision.allowed)
        assertEquals(DecisionKind.OFFLINE, decision.kind)
        assertNull(decision.changePathHint)
        assertTrue(decision.reason.contains("断网"))
    }

    // —— MANUAL_OFF 档：自动行为一律拦截，给修改路径 ——

    @Test
    fun manualOff_wifi_blocked_withPathHint() {
        val decision = NetPolicy.decide(
            NetworkMode.MANUAL_OFF, NetAction.AUTO_DOWNLOAD, NetNetwork.WIFI, false
        )
        assertFalse(decision.allowed)
        assertEquals(DecisionKind.BLOCKED_BY_POLICY, decision.kind)
        assertEquals("设置-下载管理", decision.changePathHint)
    }

    @Test
    fun manualOff_cellular_blocked() {
        val decision = NetPolicy.decide(
            NetworkMode.MANUAL_OFF, NetAction.AUTO_UPDATE, NetNetwork.CELLULAR, false
        )
        assertFalse(decision.allowed)
        assertEquals(NetDecision.CHANGE_PATH_HINT, decision.changePathHint)
    }

    // —— MOBILE_ALLOWED 档：移动网络放行自动下载 ——

    @Test
    fun mobileAllowed_cellular_allowed() {
        val decision = NetPolicy.decide(
            NetworkMode.MOBILE_ALLOWED, NetAction.AUTO_DOWNLOAD, NetNetwork.CELLULAR, false
        )
        assertTrue(decision.allowed)
        assertEquals(DecisionKind.ALLOWED, decision.kind)
    }

    @Test
    fun mobileAllowed_wifi_allowed() {
        val decision = NetPolicy.decide(
            NetworkMode.MOBILE_ALLOWED, NetAction.AUTO_PLAY, NetNetwork.WIFI, false
        )
        assertTrue(decision.allowed)
    }

    // —— 已下载内容：三档 + 断网/未知均不受阻断 ——

    @Test
    fun alreadyDownloaded_allTiers_offlineReadable() {
        NetworkMode.entries.forEach { mode ->
            val decision = NetPolicy.decide(
                mode, NetAction.AUTO_DOWNLOAD, NetNetwork.NONE, true
            )
            assertTrue(decision.allowed)
            assertEquals(DecisionKind.ALREADY_DOWNLOADED, decision.kind)
        }
        // 移动网络与策略未知下，已下载副本同样可读。
        assertTrue(
            NetPolicy.decide(NetworkMode.WIFI_ONLY, NetAction.AUTO_DOWNLOAD, NetNetwork.CELLULAR, true).allowed
        )
        assertTrue(
            NetPolicy.decide(null, NetAction.AUTO_DOWNLOAD, NetNetwork.UNKNOWN, true).allowed
        )
    }

    // —— kill switch：策略读取失败默认仅 WiFi ——

    @Test
    fun nullMode_killSwitch_defaultWifi() {
        val onWifi = NetPolicy.decide(null, NetAction.AUTO_DOWNLOAD, NetNetwork.WIFI, false)
        assertTrue(onWifi.allowed)
        assertTrue(onWifi.reason.contains("兜底"))

        val onCellular = NetPolicy.decide(null, NetAction.AUTO_DOWNLOAD, NetNetwork.CELLULAR, false)
        assertFalse(onCellular.allowed)
        assertTrue(onCellular.reason.contains("兜底"))
        assertEquals(NetDecision.CHANGE_PATH_HINT, onCellular.changePathHint)
    }

    @Test
    fun unknownRaw_fallsBackWifi() {
        val bogus = NetworkMode.fromRaw("SOME_BOGUS_MODE")
        assertEquals(NetworkMode.WIFI_ONLY, bogus)
        // 空白/空串同样回落默认仅 WiFi，不抛异常。
        assertEquals(NetworkMode.WIFI_ONLY, NetworkMode.fromRaw(" "))
        assertEquals(NetworkMode.WIFI_ONLY, NetworkMode.fromRaw(null))

        val decision = NetPolicy.decide(bogus, NetAction.AUTO_DOWNLOAD, NetNetwork.CELLULAR, false)
        assertFalse(decision.allowed)
    }

    // —— 加入书架询问离线包/语音包与预计占用 ——

    @Test
    fun shelfPrompt_carriesEstimatedOccupancy() {
        val pack = ShelfOfflinePrompt.askAfterShelfAdd(OfflinePackKind.OFFLINE_PACK, 2L * 1024 * 1024)
        assertTrue(pack.askOnAddShelf)
        assertEquals("2.0 MB", pack.estimatedSizeText)
        assertEquals(OfflinePackKind.OFFLINE_PACK, pack.kind)

        val voice = ShelfOfflinePrompt.askAfterShelfAdd(OfflinePackKind.VOICE_PACK, 512 * 1024L)
        assertEquals(OfflinePackKind.VOICE_PACK, voice.kind)
        assertEquals("512.0 KB", voice.estimatedSizeText)
    }

    @Test
    fun declineChoice_doesNotBlockReading() {
        val prompt = ShelfOfflinePrompt.askAfterShelfAdd(OfflinePackKind.OFFLINE_PACK, 1024L)

        val declined = ShelfOffline.resolveChoice(prompt, ShelfChoice.DECLINE)
        assertFalse(declined.readingBlocked)
        assertEquals(ShelfChoice.DECLINE, declined.choice)

        // 选择缺失按暂不下载兜底，仍不阻断阅读。
        val unknown = ShelfOffline.resolveChoice(prompt, null)
        assertFalse(unknown.readingBlocked)

        val downloaded = ShelfOffline.resolveChoice(prompt, ShelfChoice.DOWNLOAD)
        assertFalse(downloaded.readingBlocked)
        assertEquals(ShelfChoice.DOWNLOAD, downloaded.choice)
    }

    @Test
    fun sizeFormat_zeroAndLargeBytes_stable() {
        assertEquals("0 B", formatEstimatedSize(0L))
        assertEquals("512 B", formatEstimatedSize(512L))
        assertEquals("1.0 KB", formatEstimatedSize(1024L))
        assertEquals("2.0 MB", formatEstimatedSize(2L * 1024 * 1024))
        assertEquals("1.0 GB", formatEstimatedSize(1024L * 1024 * 1024))

        // 同一输入重复调用文案恒定，格式化结果确定。
        assertEquals(formatEstimatedSize(3L * 1024 * 1024), formatEstimatedSize(3L * 1024 * 1024))

        // null 与负值兜底为未知占用，不崩不空白。
        assertNull(formatEstimatedSize(null))
        assertNull(formatEstimatedSize(-1L))
    }

    @Test
    fun nullInputs_noCrash() {
        // 策略/网络/已下载标记全空：网络未知保守拦截，不抛异常。
        val decision = NetPolicy.decide(null, NetAction.AUTO_DOWNLOAD, null, null)
        assertFalse(decision.allowed)
        assertEquals(DecisionKind.NETWORK_UNKNOWN, decision.kind)

        val offFlag = NetPolicy.decide(
            NetworkMode.MANUAL_OFF, NetAction.AUTO_PLAY, NetNetwork.WIFI, null
        )
        assertFalse(offFlag.allowed)

        // 空字节询问不崩，占用未知文案为 null。
        val prompt = ShelfOfflinePrompt.askAfterShelfAdd(OfflinePackKind.VOICE_PACK, null)
        assertNull(prompt.estimatedSizeText)
        assertTrue(prompt.askOnAddShelf)
    }
}
