package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W912 战役回放闭环接线验收（纯 JVM，不碰 Android / Compose / 资产 / 网络）。
 *
 * 覆盖四条闭环口径：
 *  - 从第 0 帧逐帧推进到末帧：回合单调递增，事件按回合序落地，播完钳制停稳；
 *  - 拖到中间帧：两次独立导演实例同回合状态逐位可复现（时间轴跳转确定性）；
 *  - 重置回初始：替换导演实例后回合 / 进度 / 士气 / 告警台账全量复位；
 *  - 空数据走种子：无棋子 / 无阶段 / 无事件战役推演不崩、不留空白；种子战役字段齐备。
 *
 * 每条用例注释写明「改坏会红在哪一行」。时钟可注入固定毫秒，单测不 sleep、不依赖系统时间。
 */
class ReplayActivityClosureTest {

    private fun director(now: Long = 0L, campaign: Campaign = SeedReplay.changping):
        Pair<ReplayDirector, MutableLongClock> {
        val clock = MutableLongClock(now)
        return ReplayDirector(campaign, clock::get) to clock
    }

    // ── 用例①：从第 0 帧逐帧推进到末帧，状态序列正确 ──────────────────────────────

    /**
     * 播放态按 1.2s/回合逐帧 update：回合必须单调不减；末帧钳在总回合 30，播放态自动收起。
     * 事件按回合序落地：16 回合廉颇动摇 → 22 回合赵括断粮（清补给不降士气）→ 28 回合赵括溃散。
     * 改坏推演：时钟双泵 / 回退 → 单调断言红；事件派发顺序颠倒 → 对应士气 / 补给断言红。
     */
    @Test
    fun `从第0帧逐帧推进到末帧 回合单调递增且事件按序落地`() {
        val (director, _) = director()
        director.play()

        var prevTurn = -1.0
        var monotonic = true
        repeat(SeedReplay.changping.rounds) {
            director.update(ReplayConfig.TURN_DURATION_MS)
            if (director.turn < prevTurn - 1e-9) monotonic = false
            prevTurn = director.turn
        }
        assertTrue("回合推进必须单调不减", monotonic)
        assertEquals(SeedReplay.changping.rounds.toDouble(), director.turn, 1e-9)
        assertFalse("播完必须自动收起播放态", director.playing)

        val lianpo = director.armies().first { it.id == "lianpo" }
        assertEquals(Morale.WAVERING, lianpo.morale)
        val zhaokuo = director.armies().first { it.id == "zhaokuo" }
        assertEquals(0, zhaokuo.supply)
        assertEquals(Morale.ROUT, zhaokuo.morale)
    }

    // ── 用例②：播完钳制末回合，继续 update 不再续推 ────────────────────────────────

    /**
     * 超过总回合帧数后再补帧：turn 仍钳在 30、playing 保持 false，不越界、不挂结束态。
     * 改坏推演：末帧收尾被跳过 → playing 一直 true 或 turn 越过 30，第一条断言红。
     */
    @Test
    fun `播完钳制末回合 继续update不再续推`() {
        val (director, _) = director()
        director.play()
        repeat(SeedReplay.changping.rounds + 10) {
            director.update(ReplayConfig.TURN_DURATION_MS)
        }
        assertEquals(SeedReplay.changping.rounds.toDouble(), director.turn, 1e-9)
        assertFalse(director.playing)
    }

    // ── 用例③：拖到中间帧，状态可复现 ─────────────────────────────────────────────

    /**
     * 两个全新导演实例都 seek 到 15 回合：turn、progress、整份棋子列表必须逐位相等；
     * 15 回合未到 16 号事件，廉颇仍平稳（证明中间帧不含未来事件污染）。
     * 改坏推演：seek 不重算事件台账 / 状态残留 → 两实例 armies() 不等，assertEquals 红。
     */
    @Test
    fun `拖到中间帧 两次独立导演实例状态逐位复现`() {
        val clockA = MutableLongClock(0L)
        val clockB = MutableLongClock(0L)
        val a = ReplayDirector(SeedReplay.changping, clockA::get)
        val b = ReplayDirector(SeedReplay.changping, clockB::get)

        a.seek(15.0); a.update(0)
        b.seek(15.0); b.update(0)

        assertEquals(a.turn, b.turn, 1e-9)
        assertEquals(a.progress(), b.progress(), 1e-9)
        assertEquals(a.armies(), b.armies())
        assertEquals(Morale.STEADY, a.armies().first { it.id == "lianpo" }.morale)
    }

    /**
     * 时间轴半程映射：横向 fraction 0.5 × 总回合 30 = 15 回合，对齐 TimelineBar.seekAt
     * 的折算口径。改坏推演：折算系数 / 钳制区间错位 → turn 不等于 15，断言红。
     */
    @Test
    fun `时间轴半程映射 回合数为总回合一半`() {
        val (director, _) = director()
        val fraction = 0.5
        director.seek(fraction * director.campaign.rounds)
        assertEquals(15.0, director.turn, 1e-9)
    }

    // ── 用例④：重置回初始 ─────────────────────────────────────────────────────────

    /**
     * 推进到 28 回合（赵括已溃散）后，对齐 Activity 重置口径：替换导演实例即全量复位——
     * turn 0、progress 0、播放态 false、棋子回到种子初始列表、告警台账清空。
     * 改坏推演：重置路径复用旧实例残留士气 / 告警 → armies() 或 warnings 不等，断言红。
     */
    @Test
    fun `重置换新导演实例 回到初始回合与初始士气`() {
        val (director, _) = director()
        director.seek(28.0); director.update(0)
        assertEquals(28.0, director.turn, 1e-9)
        assertEquals(Morale.ROUT, director.armies().first { it.id == "zhaokuo" }.morale)

        val reset = ReplayDirector(SeedReplay.changping)
        assertEquals(0.0, reset.turn, 1e-9)
        assertEquals(0.0, reset.progress(), 1e-9)
        assertFalse(reset.playing)
        assertEquals(SeedReplay.changping.armies, reset.armies())
        assertTrue(reset.warnings.isEmpty())
    }

    // ── 用例⑤：空数据战役不崩、不留空白 ──────────────────────────────────────────

    /**
     * 无棋子 / 无阶段 / 无事件的边界战役：播放逐帧推进不抛异常，turn 钳在总回合，
     * armies() / visuals() 为空列表（渲染 pass 跳过），progress 落在 [0,1]。
     * 改坏推演：空集合 NPE / 除零 → 用例直接抛异常；progress 越界 → 区间断言红。
     */
    @Test
    fun `空棋子空阶段战役 推演不崩不留空白`() {
        val empty = Campaign(
            id = "empty", title = "空阵", era = "", context = "", rounds = 10,
            sides = listOf(BattleSide("a", "甲", SideRole.OWN)),
            armies = emptyList(), phases = emptyList(), events = emptyList(), dailyLi = 50,
        )
        val director = ReplayDirector(empty)
        director.play()
        repeat(12) { director.update(ReplayConfig.TURN_DURATION_MS) }

        assertEquals(10.0, director.turn, 1e-9)
        assertTrue(director.armies().isEmpty())
        assertTrue(director.visuals().isEmpty())
        assertTrue(director.progress() in 0.0..1.0)
        assertFalse(director.currentPhase() != null)
    }

    // ── 用例⑥：兜底种子战役字段齐备，供离线无资产回放 ────────────────────────────

    /**
     * 数据管道未灌入批量战役时，Activity 固定取 [SeedReplay.changping]：id / 标题 / 年代、
     * 棋子数、阶段数、事件数齐备；导演 armies() 与种子列表一致。
     * 改坏推演：种子被裁空 / 字段对齐 assets 口径错位 → 对应 size 或相等断言红。
     */
    @Test
    fun `兜底种子战役字段齐备 供离线无资产回放`() {
        val seed = SeedReplay.changping
        assertEquals("changping", seed.id)
        assertEquals("长平之战", seed.title)
        assertEquals("前260", seed.era)
        assertEquals(8, seed.armies.size)
        assertEquals(4, seed.phases.size)
        assertEquals(3, seed.events.size)

        val director = ReplayDirector(seed)
        assertEquals(seed.armies, director.armies())
    }

    private class MutableLongClock(var value: Long) {
        fun get(): Long = value
        fun set(v: Long) { value = v }
    }
}
