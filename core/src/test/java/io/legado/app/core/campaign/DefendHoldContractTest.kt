package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DEFEND 守备目标点失守判定契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：撤出 / 击溃 / 超时未合围三态互斥且按固定优先级取首；未知指令与越界快照落
 * Unspecified，不按守备正常兜底；合围满值或时限未到均仍在守备。
 */
class DefendHoldContractTest {

    private fun target() = MapFocusContract.FocusEntity(
        id = "loushan",
        name = "娄山关",
        lat = 28.0,
        lng = 106.8,
        tier = 1,
    )

    private fun snapshot(
        strength: Int = 100,
        morale: DefendHoldContract.MoraleGrade = DefendHoldContract.MoraleGrade.STEADY,
        onSite: Boolean = true,
        daysHeld: Int = 3,
        encirclement: Double = 0.4,
    ) = DefendHoldContract.DefendSnapshot(
        target = target(),
        defenderStrength = strength,
        defenderMorale = morale,
        defenderOnSite = onSite,
        daysHeld = daysHeld,
        encirclement = encirclement,
    )

    private val directive: DefendHoldContract.DefendDirective =
        DefendHoldContract.DefendDirective.HOLD_POINT

    @Test
    fun `withdrawn defender leaves point yields withdrawn loss`() {
        // 主路径①撤出：守方已离开点位，即便仍有残留兵力，也按撤出失守，不重复记击溃。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(strength = 80, onSite = false),
            directive,
        )
        assertTrue("撤出点位应判撤出失守", outcome is DefendHoldContract.DefendOutcome.Lost.Withdrawn)
        val withdrawn = outcome as DefendHoldContract.DefendOutcome.Lost.Withdrawn
        assertEquals("撤出目标点标识回源快照", "loushan", withdrawn.targetId)
        assertEquals("残留规模回源快照", 80, withdrawn.remainingStrength)
        assertTrue("失守理由应点明撤出", withdrawn.reason.contains("撤出"))
    }

    @Test
    fun `zero strength defender is routed`() {
        // 主路径②击溃：可战规模归零，守方在点位上被击溃。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(strength = 0),
            directive,
        )
        assertTrue("规模归零应判击溃失守", outcome is DefendHoldContract.DefendOutcome.Lost.Routed)
        val routed = outcome as DefendHoldContract.DefendOutcome.Lost.Routed
        assertEquals("溃败时规模回源快照", 0, routed.strength)
        assertTrue("失守理由应点明击溃", routed.reason.contains("击溃"))
    }

    @Test
    fun `broken morale defender is routed even with strength`() {
        // 击溃第二口径：规模尚存但士气触及溃散下限，同样判击溃，不按动摇档放过。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(
                strength = 50,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
            ),
            directive,
        )
        assertTrue("士气溃散应判击溃失守", outcome is DefendHoldContract.DefendOutcome.Lost.Routed)
        val routed = outcome as DefendHoldContract.DefendOutcome.Lost.Routed
        assertEquals("溃败士气回源快照", DefendHoldContract.MoraleGrade.BROKEN, routed.morale)
    }

    @Test
    fun `timeout without full encirclement yields timeout loss`() {
        // 主路径③超时未合围：守满时限而合围未完成，落超时失守。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(daysHeld = DefendHoldContract.Contract.MAX_HOLD_DAYS, encirclement = 0.4),
            directive,
        )
        assertTrue("超时未合围应判超时失守",
            outcome is DefendHoldContract.DefendOutcome.Lost.TimeoutUnencircled)
        val timed = outcome as DefendHoldContract.DefendOutcome.Lost.TimeoutUnencircled
        assertEquals("超时日数回源快照", DefendHoldContract.Contract.MAX_HOLD_DAYS, timed.daysHeld)
        assertTrue("失守理由应点明合围", timed.reason.contains("合围"))
    }

    @Test
    fun `zero strength on site counts routed not withdrawn`() {
        // 边界：规模归零且人仍在点位，是击溃不是撤出；两态不得串账。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(strength = 0, onSite = true),
            directive,
        )
        assertTrue("人在点位且规模归零应判击溃",
            outcome is DefendHoldContract.DefendOutcome.Lost.Routed)
        assertFalse("不得误判为撤出",
            outcome is DefendHoldContract.DefendOutcome.Lost.Withdrawn)
    }

    @Test
    fun `zero encirclement before deadline keeps holding`() {
        // 边界：包围度为 0 但时限未到，合围不足不单独构成失守，仍在守备。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(daysHeld = 3, encirclement = 0.0),
            directive,
        )
        assertTrue("时限未到合围度 0 应仍在守备", outcome is DefendHoldContract.DefendOutcome.Holding)
        val holding = outcome as DefendHoldContract.DefendOutcome.Holding
        assertEquals("守备达成度回源快照", 0.0, holding.encirclement, 1e-9)
    }

    @Test
    fun `zero days held keeps holding`() {
        // 边界：日数为 0 不触发超时口径；目标点标识与日数回源快照。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(daysHeld = 0, encirclement = 0.2),
            directive,
        )
        assertTrue("首日守备应仍在守备", outcome is DefendHoldContract.DefendOutcome.Holding)
        val holding = outcome as DefendHoldContract.DefendOutcome.Holding
        assertEquals("目标点标识回源快照", "loushan", holding.targetId)
        assertEquals("已守日数回源快照", 0, holding.daysHeld)
    }

    @Test
    fun `unknown directive yields unspecified not hold`() {
        // 边界：未知指令落 Unspecified，不静默按据守正常兜底。
        val parsed = DefendHoldContract.Contract.parseDirective("包抄")
        assertEquals("未知指令标签解析不出", null, parsed)
        val outcome = DefendHoldContract.Contract.evaluate(snapshot(), parsed)
        assertTrue("未知指令应未定", outcome is DefendHoldContract.DefendOutcome.Unspecified)
        val unspecified = outcome as DefendHoldContract.DefendOutcome.Unspecified
        assertTrue("未定理由应点明指令", unspecified.reason.contains("指令"))
    }

    @Test
    fun `multiple loss states follow withdrawn first precedence`() {
        // 优先级：撤出 + 击溃 + 超时三态同时满足时，按撤出 → 击溃 → 超时取首条命中。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(
                strength = 0,
                morale = DefendHoldContract.MoraleGrade.BROKEN,
                onSite = false,
                daysHeld = DefendHoldContract.Contract.MAX_HOLD_DAYS,
                encirclement = 0.0,
            ),
            directive,
        )
        assertTrue("并列命中应先判撤出",
            outcome is DefendHoldContract.DefendOutcome.Lost.Withdrawn)
        assertFalse("不得退回击溃态",
            outcome is DefendHoldContract.DefendOutcome.Lost.Routed)
        assertFalse("不得退回超时态",
            outcome is DefendHoldContract.DefendOutcome.Lost.TimeoutUnencircled)
    }

    @Test
    fun `full encirclement at deadline keeps holding`() {
        // 合围完成口径：时限届满但达成度已满值，不构成超时未合围，仍在守备。
        val outcome = DefendHoldContract.Contract.evaluate(
            snapshot(
                daysHeld = DefendHoldContract.Contract.MAX_HOLD_DAYS,
                encirclement = DefendHoldContract.Contract.REQUIRED_ENCIRCLEMENT,
            ),
            directive,
        )
        assertTrue("满值合围到点应仍在守备", outcome is DefendHoldContract.DefendOutcome.Holding)
    }

    @Test
    fun `out of range snapshot fields yield unspecified`() {
        // 边界：负规模 / 负日数 / 达成度越界，均落 Unspecified，不用默认值兜底。
        val negativeStrength = DefendHoldContract.Contract.evaluate(
            snapshot(strength = -5), directive,
        )
        val negativeDays = DefendHoldContract.Contract.evaluate(
            snapshot(daysHeld = -1), directive,
        )
        val outOfRangeEncirclement = DefendHoldContract.Contract.evaluate(
            snapshot(encirclement = 1.2), directive,
        )
        assertTrue("负规模应未定",
            negativeStrength is DefendHoldContract.DefendOutcome.Unspecified)
        assertTrue("负日数应未定",
            negativeDays is DefendHoldContract.DefendOutcome.Unspecified)
        assertTrue("达成度越界应未定",
            outOfRangeEncirclement is DefendHoldContract.DefendOutcome.Unspecified)
    }

    @Test
    fun `directive aliases parse known labels and reject unknown`() {
        // 标签解析：中文 / 英文别名命中 HOLD_POINT；空标签与陌生标签返回 null。
        assertEquals("中文别名「守备」应命中",
            DefendHoldContract.DefendDirective.HOLD_POINT,
            DefendHoldContract.Contract.parseDirective("守备"))
        assertEquals("英文别名 defend 应命中",
            DefendHoldContract.DefendDirective.HOLD_POINT,
            DefendHoldContract.Contract.parseDirective("defend"))
        assertEquals("陌生标签解析不出", null,
            DefendHoldContract.Contract.parseDirective("追击"))
        assertEquals("空标签解析不出", null,
            DefendHoldContract.Contract.parseDirective(null))
    }
}
