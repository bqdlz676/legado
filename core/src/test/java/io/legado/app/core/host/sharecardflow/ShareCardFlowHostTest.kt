package io.legado.app.core.host.sharecardflow

import io.legado.app.core.host.sharecardflow.ExportStage
import io.legado.app.core.host.sharecardflow.ShareCardFlowHost
import io.legado.app.core.host.sharecardflow.ShareCardFlowStats
import io.legado.app.core.host.sharecardflow.ShareEvent
import io.legado.app.core.host.sharecardflow.ShareHostState
import io.legado.app.core.host.sharecardflow.ShareMark
import io.legado.app.core.host.sharecardflow.ShareResult
import io.legado.app.core.host.sharecardflow.ShareState
import io.legado.app.core.host.sharecardflow.ShareTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sharecardflow 分享卡流程状态机纯 JVM 单测。
 *
 * 判据回源派单 §3：切模板保值、负值钳零、阶段合法推进、跳步驳回、Fail / Retry
 * 阶段约束、零摘录 Empty、导出中重复 Start 驳回、复位保模板。断言按枚举 / 数值全等
 * 比对，改坏即红，不做子串放宽。
 */
class ShareCardFlowHostTest {

    private fun snapshotOf(result: ShareResult): ShareState = when (result.state) {
        is ShareHostState.Ready -> result.state.snapshot
        is ShareHostState.Empty -> result.state.snapshot
        is ShareHostState.Failed -> result.state.snapshot
    }

    private fun hostWithExcerpts(n: Int = 3): ShareCardFlowHost {
        val host = ShareCardFlowHost()
        host.accept(ShareEvent.SetExcerptCount(n))
        return host
    }

    // §3 判据 1 · 切模板不清空 excerptCount。
    @Test
    fun `switch template keeps excerpt count`() {
        val host = hostWithExcerpts(3)
        val result = host.accept(ShareEvent.PickTemplate(ShareTemplate.SILK))
        val snapshot = snapshotOf(result)
        assertEquals(ShareTemplate.SILK, snapshot.template)
        assertEquals(3, snapshot.excerptCount)
    }

    // §3 判据 1 · excerptCount 越界（负）钳 0，计 clamped。
    @Test
    fun `negative excerpt count clamps to zero and counts clamped`() {
        val host = ShareCardFlowHost()
        val result = host.accept(ShareEvent.SetExcerptCount(-5))
        assertEquals(0, snapshotOf(result).excerptCount)
        assertEquals(1, host.stats().clamped)
    }

    // §3 判据 2 · 合法推进：IDLE→RENDERING→SAVING→DONE。
    @Test
    fun `happy path advances idle rendering saving done`() {
        val host = hostWithExcerpts()
        val started = host.accept(ShareEvent.Start)
        assertEquals(ExportStage.RENDERING, snapshotOf(started).stage)
        val rendered = host.accept(ShareEvent.Rendered)
        assertEquals(ExportStage.SAVING, snapshotOf(rendered).stage)
        val saved = host.accept(ShareEvent.Saved)
        assertEquals(ExportStage.DONE, snapshotOf(saved).stage)
    }

    // §3 判据 2 · 跳步：IDLE 收到 Saved，consumed=false，stage 不变，计 illegal。
    @Test
    fun `skip step saved from idle is illegal and stage unchanged`() {
        val host = hostWithExcerpts()
        val result = host.accept(ShareEvent.Saved)
        assertEquals(ShareMark.ILLEGAL, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.IDLE, snapshotOf(result).stage)
        assertEquals(1, host.stats().illegal)
    }

    // §3 判据 2 · 跳步：IDLE 收到 Rendered 同样非法且不变。
    @Test
    fun `rendered from idle is illegal and stage unchanged`() {
        val host = hostWithExcerpts()
        val result = host.accept(ShareEvent.Rendered)
        assertEquals(ShareMark.ILLEGAL, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.IDLE, snapshotOf(result).stage)
    }

    // §3 判据 3 · Fail 只能从 RENDERING / SAVING 进入；IDLE 收到 Fail 非法不变。
    @Test
    fun `fail from idle is illegal and stage unchanged`() {
        val host = hostWithExcerpts()
        val result = host.accept(ShareEvent.Fail("网络中断"))
        assertEquals(ShareMark.ILLEGAL, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.IDLE, snapshotOf(result).stage)
    }

    // §3 判据 4 · RENDERING 失败回 RENDERING，计 retried。
    @Test
    fun `fail from rendering then retry returns to rendering`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.Start)
        val failed = host.accept(ShareEvent.Fail("网络中断"))
        assertTrue(failed.state is ShareHostState.Failed)
        assertEquals(ExportStage.FAILED, snapshotOf(failed).stage)
        val retried = host.accept(ShareEvent.Retry)
        assertEquals(ExportStage.RENDERING, snapshotOf(retried).stage)
        assertEquals(1, host.stats().retried)
    }

    // §3 判据 4 · SAVING 失败回 SAVING。
    @Test
    fun `fail from saving then retry returns to saving`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.Start)
        host.accept(ShareEvent.Rendered)
        host.accept(ShareEvent.Fail("磁盘已满"))
        val retried = host.accept(ShareEvent.Retry)
        assertEquals(ExportStage.SAVING, snapshotOf(retried).stage)
    }

    // §3 判据 4 · 非 FAILED 发 Retry 计 illegal，状态不变。
    @Test
    fun `retry from non failed is illegal`() {
        val host = hostWithExcerpts()
        val result = host.accept(ShareEvent.Retry)
        assertEquals(ShareMark.ILLEGAL, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.IDLE, snapshotOf(result).stage)
        assertEquals(1, host.stats().illegal)
    }

    // §3 判据 5 · Start 在 excerptCount==0 时拒绝并进 Empty，原因码 NO_EXCERPT。
    @Test
    fun `start with zero excerpts enters empty with no excerpt reason`() {
        val host = ShareCardFlowHost()
        val result = host.accept(ShareEvent.Start)
        assertTrue(result.state is ShareHostState.Empty)
        assertEquals("NO_EXCERPT", (result.state as ShareHostState.Empty).reason)
        assertEquals(ExportStage.IDLE, snapshotOf(result).stage)
        assertEquals(1, host.stats().rejected)
    }

    // §3 判据 6 · 导出中重复 Start 计 rejected，stage 不变。
    @Test
    fun `repeated start while exporting is rejected and stage unchanged`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.Start)
        val result = host.accept(ShareEvent.Start)
        assertEquals(ShareMark.REJECTED, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.RENDERING, snapshotOf(result).stage)
        assertEquals(1, host.stats().rejected)
    }

    // §3 判据 7 · Reset 回 IDLE 且保留模板。
    @Test
    fun `reset returns to idle keeping template`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.PickTemplate(ShareTemplate.GOLD))
        host.accept(ShareEvent.Start)
        val result = host.accept(ShareEvent.Reset)
        val snapshot = snapshotOf(result)
        assertEquals(ExportStage.IDLE, snapshot.stage)
        assertEquals(ShareTemplate.GOLD, snapshot.template)
    }

    // 对账：Failed 携带原因；Empty 基线与实测快照不同对象，键名固定。
    @Test
    fun `failed state carries reason and stats baseline`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.Start)
        val failed = host.accept(ShareEvent.Fail("磁盘已满"))
        assertTrue(failed.state is ShareHostState.Failed)
        assertEquals("磁盘已满", (failed.state as ShareHostState.Failed).reason)
        val stats: ShareCardFlowStats = host.stats()
        assertTrue(stats.events >= 3)
        assertFalse(ShareCardFlowStats.Empty === stats)
        assertEquals(0, ShareCardFlowStats.Empty.snapshot()["retried"])
        assertEquals(0, ShareCardFlowStats.Empty.snapshot()["clamped"])
    }

    // 主路径：Reset 回 IDLE，模板与摘录条数一并保留。
    @Test
    fun `reset keeps excerpt count`() {
        val host = hostWithExcerpts(5)
        host.accept(ShareEvent.Start)
        val result = host.accept(ShareEvent.Reset)
        val snapshot = snapshotOf(result)
        assertEquals(ExportStage.IDLE, snapshot.stage)
        assertEquals(5, snapshot.excerptCount)
    }

    // 边界：DONE 阶段再发 Start 属非法跳步，stage 不变，计 illegal。
    @Test
    fun `start after done is illegal`() {
        val host = hostWithExcerpts()
        host.accept(ShareEvent.Start)
        host.accept(ShareEvent.Rendered)
        host.accept(ShareEvent.Saved)
        val result = host.accept(ShareEvent.Start)
        assertEquals(ShareMark.ILLEGAL, result.mark)
        assertFalse(result.consumed)
        assertEquals(ExportStage.DONE, snapshotOf(result).stage)
        assertEquals(1, host.stats().illegal)
    }
}
