package io.legado.app.ui.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * [UpdateCheckPlanner] 纯函数单测：主路径可升级 / 节流间隔 / 已忽略 / 强制不可忽略 /
 * 退避窗口 / 失败上限，六类边界（首查缺失、负间隔、空白版本、强制与忽略冲突、时钟回拨、
 * 连续失败达上限），边界恰值、忽略集去空白匹配、空失败上限、零失败不启用退避、幂等确定序。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断原因码、提示版本串与跳过去向，可失败。
 */
class UpdateCheckPlannerTest {

    private fun plan(
        lastCheckedAtMs: Long = 0L,
        currentMs: Long = 1_000_000L,
        intervalMs: Long = 60_000L,
        forceUpdate: Boolean = false,
        versionName: String = "1.2.0",
        ignored: Set<String> = setOf<String>(),
        consecutiveFailures: Int = 0,
        failedAtMs: Long = UpdateCheckLimits.NEVER_CHECKED_AT,
        backoffMs: Long = UpdateCheckLimits.DEFAULT_BACKOFF_MS,
        failureCap: Int = UpdateCheckLimits.DEFAULT_FAILURE_CAP,
    ): UpdateCheckState = UpdateCheckPlanner.plan(
        lastCheckedAtMs = lastCheckedAtMs,
        currentMs = currentMs,
        intervalMs = intervalMs,
        forceUpdate = forceUpdate,
        candidateVersionName = versionName,
        ignoredVersions = ignored,
        consecutiveFailures = consecutiveFailures,
        failedAtMs = failedAtMs,
        backoffMs = backoffMs,
        failureCap = failureCap,
    )

    private fun prompt(state: UpdateCheckState): UpdateCheckState.PromptUpdate =
        state as UpdateCheckState.PromptUpdate

    private fun skip(state: UpdateCheckState): UpdateCheckState.SkipSilently =
        state as UpdateCheckState.SkipSilently

    private fun rejected(state: UpdateCheckState): UpdateCheckState.Rejected =
        state as UpdateCheckState.Rejected

    @Test
    fun `fresh eligible check prompts new version`() {
        val state = plan()

        val prompted = prompt(state)
        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompted.reason)
        assertEquals("1.2.0", prompted.versionName)
    }

    @Test
    fun `within interval skips recently checked`() {
        val state = plan(lastCheckedAtMs = 0L, currentMs = 50_000L, intervalMs = 60_000L)

        assertEquals(UpdateSkipReason.RECENTLY_CHECKED, skip(state).reason)
    }

    @Test
    fun `ignored version skips silently`() {
        val state = plan(ignored = setOf<String>("1.2.0"))

        assertEquals(UpdateSkipReason.IGNORED_VERSION, skip(state).reason)
    }

    @Test
    fun `forced update overrides ignored version`() {
        val state = plan(forceUpdate = true, ignored = setOf<String>("1.2.0"))

        val prompted = prompt(state)
        assertEquals(UpdatePromptReason.FORCED_UPDATE, prompted.reason)
        assertEquals("1.2.0", prompted.versionName)
    }

    @Test
    fun `forced update bypasses interval throttle`() {
        val state = plan(
            forceUpdate = true,
            lastCheckedAtMs = 0L,
            currentMs = 10_000L,
            intervalMs = 60_000L,
        )

        assertEquals(UpdatePromptReason.FORCED_UPDATE, prompt(state).reason)
    }

    @Test
    fun `recent failure stays in backoff`() {
        val state = plan(
            consecutiveFailures = 1,
            failedAtMs = 990_000L,
            backoffMs = 30_000L,
        )

        assertEquals(UpdateSkipReason.BACKOFF_ACTIVE, skip(state).reason)
    }

    @Test
    fun `backoff elapsed allows check again`() {
        val state = plan(
            consecutiveFailures = 1,
            failedAtMs = 970_000L,
            backoffMs = 30_000L,
        )

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `failure cap reached skips automatically`() {
        val state = plan(consecutiveFailures = 3, failureCap = 3)

        assertEquals(UpdateSkipReason.FAILURE_CAPPED, skip(state).reason)
    }

    @Test
    fun `one below cap is not capped`() {
        val state = plan(
            consecutiveFailures = 2,
            failureCap = 3,
            failedAtMs = UpdateCheckLimits.NEVER_CHECKED_AT,
        )

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `missing last check record passes throttle`() {
        val state = plan(lastCheckedAtMs = UpdateCheckLimits.NEVER_CHECKED_AT)

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `negative interval is rejected`() {
        val state = plan(intervalMs = -1L)

        assertEquals(UpdateCheckRejectReason.INVALID_INTERVAL, rejected(state).reason)
    }

    @Test
    fun `blank version is rejected`() {
        val state = plan(versionName = "")

        assertEquals(UpdateCheckRejectReason.BLANK_VERSION, rejected(state).reason)
    }

    @Test
    fun `whitespace only version is rejected`() {
        val state = plan(versionName = "   ")

        assertEquals(UpdateCheckRejectReason.BLANK_VERSION, rejected(state).reason)
    }

    @Test
    fun `clock rollback is rejected`() {
        val state = plan(lastCheckedAtMs = 2_000_000L, currentMs = 1_000_000L)

        assertEquals(UpdateCheckRejectReason.CLOCK_ROLLBACK, rejected(state).reason)
    }

    @Test
    fun `negative failure count is rejected`() {
        val state = plan(consecutiveFailures = -1)

        assertEquals(
            UpdateCheckRejectReason.INVALID_FAILURE_COUNT,
            rejected(state).reason,
        )
    }

    @Test
    fun `negative failure cap is rejected`() {
        val state = plan(failureCap = -1)

        assertEquals(
            UpdateCheckRejectReason.INVALID_FAILURE_CAP,
            rejected(state).reason,
        )
    }

    @Test
    fun `negative backoff window is rejected`() {
        val state = plan(backoffMs = -1L)

        assertEquals(
            UpdateCheckRejectReason.INVALID_BACKOFF_WINDOW,
            rejected(state).reason,
        )
    }

    @Test
    fun `elapsed exactly interval boundary is eligible`() {
        val state = plan(lastCheckedAtMs = 0L, currentMs = 60_000L, intervalMs = 60_000L)

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `zero failure cap disables cap gate`() {
        val state = plan(
            consecutiveFailures = 99,
            failureCap = 0,
            failedAtMs = UpdateCheckLimits.NEVER_CHECKED_AT,
        )

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `zero failures do not enable backoff`() {
        val state = plan(
            consecutiveFailures = 0,
            failedAtMs = 1L,
            backoffMs = UpdateCheckLimits.DEFAULT_BACKOFF_MS,
        )

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `ignored entry matches after trim`() {
        val state = plan(ignored = setOf<String>("  1.2.0  "))

        assertEquals(UpdateSkipReason.IGNORED_VERSION, skip(state).reason)
    }

    @Test
    fun `unrelated version passes ignore gate`() {
        val state = plan(ignored = setOf<String>("0.9.9"))

        assertEquals(UpdatePromptReason.NEW_VERSION_AVAILABLE, prompt(state).reason)
    }

    @Test
    fun `same input repeats identical verdict`() {
        val first = plan(ignored = setOf<String>("1.2.0"))
        val second = plan(ignored = setOf<String>("1.2.0"))

        assertFalse(first is UpdateCheckState.PromptUpdate)
        assertEquals(first, second)
    }

    @Test
    fun `forced prompt carries trimmed version`() {
        val state = plan(forceUpdate = true, versionName = " 2.3.1 ")

        assertEquals("2.3.1", prompt(state).versionName)
    }
}
