package io.legado.app.core.host.settingfind

import io.legado.app.core.host.settingfind.FindEvent
import io.legado.app.core.host.settingfind.FindField
import io.legado.app.core.host.settingfind.FindHostState
import io.legado.app.core.host.settingfind.FindMark
import io.legado.app.core.host.settingfind.FindStage
import io.legado.app.core.host.settingfind.FindState
import io.legado.app.core.host.settingfind.SettingEntry
import io.legado.app.core.host.settingfind.SettingfindHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingfind 设置项搜索状态机纯 JVM 单测。
 *
 * 覆盖：四档优先级、同分确定性排序、高亮区间半开口径、重复出现多段区间、截断丢弃、
 * 未命中剔除、空白关键词、非法截断上限、失败回填、清空 / 复位 / 幂等、降级口径。
 * 断言按列表与计数全等比对，改坏即红，不做子串放宽。
 */
class SettingfindHostTest {

    private fun host(): SettingfindHost = SettingfindHost()

    private fun snapState(state: FindHostState): FindState =
        when (state) {
            is FindHostState.Ready -> state.snapshot
            is FindHostState.Degraded -> state.snapshot
            is FindHostState.Empty -> state.snapshot
            is FindHostState.Failed -> state.snapshot
        }

    private fun snap(result: io.legado.app.core.host.settingfind.FindResult): FindState =
        snapState(result.state)

    private fun entry(
        id: String,
        title: String,
        keywords: List<String> = emptyList(),
        initials: String = "",
    ): SettingEntry = SettingEntry(id, title, keywords, initials)

    // 正例①：Input 只挂起关键词，不自行生成命中。
    @Test
    fun `input records keyword without matches`() {
        val h = host()
        val result = h.accept(FindEvent.Input("read"))
        val state = snap(result)
        assertEquals("read", state.keyword)
        assertTrue(state.matched.isEmpty())
        assertEquals(0, state.dropped)
    }

    // 正例②：标题前缀 > 标题包含，顺序固定。
    @Test
    fun `prefix outranks contain`() {
        val h = host()
        h.accept(FindEvent.Input("a"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("b", "banana"),
                    entry("a", "alpha"),
                    entry("aa", "aa"),
                ),
                8,
            ),
        )
        val matched = snap(result).matched
        assertEquals(listOf("aa", "alpha", "banana"), matched.map { it.title })
        assertEquals(
            listOf(FindField.TITLE_PREFIX, FindField.TITLE_PREFIX, FindField.TITLE_CONTAIN),
            matched.map { it.field },
        )
    }

    // 正例③：标题前缀 > 标题包含 > 关键词包含，三档顺序固定。
    @Test
    fun `prefix outranks contain outranks keyword`() {
        val h = host()
        h.accept(FindEvent.Input("偏好"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("k", "夜间模式", keywords = listOf("阅读偏好")),
                    entry("c", "阅读偏好"),
                    entry("p", "偏好设置"),
                ),
                8,
            ),
        )
        val matched = snap(result).matched
        assertEquals(listOf("偏好设置", "阅读偏好", "夜间模式"), matched.map { it.title })
        assertEquals(
            listOf(FindField.TITLE_PREFIX, FindField.TITLE_CONTAIN, FindField.KEYWORD_CONTAIN),
            matched.map { it.field },
        )
    }

    // 正例④：首字母档只比对 initials 前缀，不回退词面。
    @Test
    fun `initial tier matches initials prefix only`() {
        val h = host()
        h.accept(FindEvent.Input("xyz"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("n", "普通书名", initials = "ptsm"),
                    entry("i", "寻隐者", initials = "xyz"),
                ),
                8,
            ),
        )
        val matched = snap(result).matched
        assertEquals(listOf("寻隐者"), matched.map { it.title })
        assertEquals(FindField.INITIAL, matched.first().field)
    }

    // 边界⑤：前缀高亮区间为半开 [0, 关键词长度)。
    @Test
    fun `prefix span is half open from zero`() {
        val h = host()
        h.accept(FindEvent.Input("阅"))
        val result = h.accept(
            FindEvent.Result(listOf(entry("r", "阅读偏好")), 8),
        )
        val spans = snap(result).matched.first().spans
        assertEquals(1, spans.size)
        assertEquals(0, spans.first().start)
        assertEquals(1, spans.first().end)
    }

    // 边界⑥：词面重复出现时，包含档逐段产出非重叠区间。
    @Test
    fun `contain tier emits non overlapping repeated spans`() {
        val h = host()
        h.accept(FindEvent.Input("an"))
        val result = h.accept(
            FindEvent.Result(listOf(entry("b", "banana")), 8),
        )
        val spans = snap(result).matched.first().spans
        assertEquals(2, spans.size)
        assertEquals(1, spans[0].start)
        assertEquals(3, spans[0].end)
        assertEquals(3, spans[1].start)
        assertEquals(5, spans[1].end)
    }

    // 边界⑦：超出上限的命中被截断，逐条计 dropped。
    @Test
    fun `truncation keeps head and counts dropped`() {
        val h = host()
        h.accept(FindEvent.Input("x"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("1", "xa"),
                    entry("2", "xb"),
                    entry("3", "xc"),
                    entry("4", "xd"),
                ),
                2,
            ),
        )
        val state = snap(result)
        assertEquals(listOf("xa", "xb"), state.matched.map { it.title })
        assertEquals(2, state.dropped)
    }

    // 边界⑧：未命中条目不进上屏清单。
    @Test
    fun `non matching entries are excluded`() {
        val h = host()
        h.accept(FindEvent.Input("zzq"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("a", "夜间模式"),
                    entry("b", "字体大小", initials = "zt"),
                ),
                8,
            ),
        )
        assertTrue(snap(result).matched.isEmpty())
    }

    // 非法⑨：空白关键词直接落 Empty，不产生命中。
    @Test
    fun `blank keyword lands empty`() {
        val h = host()
        h.accept(FindEvent.Input("   "))
        val result = h.accept(
            FindEvent.Result(listOf(entry("a", "alpha")), 8),
        )
        assertEquals(FindStage.Empty, h.stage())
        assertTrue(snap(result).matched.isEmpty())
    }

    // 非法⑩：截断上限非正被拦截，状态不动，计 rejected。
    @Test
    fun `non positive max results is rejected`() {
        val h = host()
        h.accept(FindEvent.Input("a"))
        val result = h.accept(
            FindEvent.Result(listOf(entry("a", "alpha")), 0),
        )
        assertEquals(FindMark.INVALID, result.mark)
        assertEquals("maxResultsNonPositive", result.reasonCode)
        assertEquals(1, h.stats().snapshot()["rejected"])
        assertTrue(snap(result).matched.isEmpty())
    }

    // 正例⑪：失败回执进入 Failed，原因码原样携带。
    @Test
    fun `failure carries reason code`() {
        val h = host()
        val result = h.accept(FindEvent.Failure("offline"))
        assertEquals(FindStage.Failed, h.stage())
        val failed = result.state as FindHostState.Failed
        assertEquals("offline", failed.reasonCode)
    }

    // 正例⑫：Clear 清空关键词与命中。
    @Test
    fun `clear resets keyword and matches`() {
        val h = host()
        h.accept(FindEvent.Input("a"))
        h.accept(FindEvent.Result(listOf(entry("a", "alpha")), 8))
        h.accept(FindEvent.Clear)
        val after = snapState(h.state())
        assertEquals("", after.keyword)
        assertTrue(after.matched.isEmpty())
        assertEquals(FindStage.Empty, h.stage())
    }

    // 正例⑬：Reset 回到空关键词初始态。
    @Test
    fun `reset returns to empty initial state`() {
        val h = host()
        h.accept(FindEvent.Input("b"))
        h.accept(FindEvent.Failure("offline"))
        h.accept(FindEvent.Reset)
        assertEquals(FindStage.Empty, h.stage())
        assertEquals("", snapState(h.state()).keyword)
    }

    // 边界⑭：同词重复 Input 幂等，状态不迁移。
    @Test
    fun `repeated same input is idempotent`() {
        val h = host()
        h.accept(FindEvent.Input("book"))
        val first = h.stats().snapshot()["events"]
        h.accept(FindEvent.Input("book"))
        val second = h.stats().snapshot()["events"]
        assertEquals(first!! + 1, second)
        assertEquals("book", snap(h.accept(FindEvent.Input("book"))).keyword)
    }

    // 正例⑮：混合档位落 Degraded，兜底档位序列按上屏顺序给出。
    @Test
    fun `mixed fields land degraded with tail sequence`() {
        val h = host()
        h.accept(FindEvent.Input("an"))
        val result = h.accept(
            FindEvent.Result(
                listOf(
                    entry("p", "anime"),
                    entry("c", "banana"),
                ),
                8,
            ),
        )
        assertEquals(FindStage.Degraded, h.stage())
        val degraded = result.state as FindHostState.Degraded
        assertEquals(listOf(FindField.TITLE_CONTAIN), degraded.tailFields)
    }

    // 边界⑯：统计快照四档计数与截断计数逐项可取。
    @Test
    fun `stats snapshot carries per field counters`() {
        val h = host()
        h.accept(FindEvent.Input("a"))
        h.accept(
            FindEvent.Result(
                listOf(
                    entry("p", "alpha"),
                    entry("c", "banana"),
                ),
                1,
            ),
        )
        val snap = h.stats().snapshot()
        assertEquals(1, snap["titlePrefix"])
        assertEquals(1, snap["titleContain"])
        assertEquals(1, snap["droppedTail"])
        assertFalse(snap.containsKey("unknown"))
    }

    // 主路径：失败回执后再次正常条目回执，Failed 态可恢复。
    @Test
    fun `failed state recovers on next result`() {
        val h = host()
        h.accept(FindEvent.Failure("offline"))
        h.accept(FindEvent.Input("a"))
        h.accept(FindEvent.Result(listOf(entry("a", "alpha")), 8))
        assertEquals(FindStage.Ready, h.stage())
    }

    // 边界：关键词包含档高亮覆盖整行标题，区间为 [0, 标题长度)。
    @Test
    fun `keyword tier spans whole title`() {
        val h = host()
        h.accept(FindEvent.Input("偏好"))
        val result = h.accept(
            FindEvent.Result(
                listOf(entry("k", "夜间模式", keywords = listOf("阅读偏好"))),
                8,
            ),
        )
        val spans = snap(result).matched.first().spans
        assertEquals(1, spans.size)
        assertEquals(0, spans.first().start)
        assertEquals("夜间模式".length, spans.first().end)
    }
}
