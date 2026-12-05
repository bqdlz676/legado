package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 补给线 / 断粮判定契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：日运力折减后覆盖消耗 → Sufficient；存量按日亏空可支撑 ≤ 3 日 → Tight；
 * 存量触底 → Starving（带衰减 / 折损 / 倾向可推演数据）；粮道切断 → Cut；缺字段 / 负值 /
 * 系数越界 → InsufficientData，不兜底成充足。
 */
class SupplyLineContractTest {

    private fun snapshot(
        routeLength: Double? = 120.0,
        dailyCapacity: Double? = 30.0,
        currentStock: Double? = 90.0,
        dailyConsumption: Double? = 20.0,
        terrainFactor: Double? = 1.0,
        cutOff: Boolean = false,
        armyId: String = "army-1",
        armyName: String = "红一军团",
    ) = SupplyLineContract.SupplySnapshot(
        armyId = armyId,
        armyName = armyName,
        routeLength = routeLength,
        dailyCapacity = dailyCapacity,
        currentStock = currentStock,
        dailyConsumption = dailyConsumption,
        terrainFactor = terrainFactor,
        cutOff = cutOff,
    )

    @Test
    fun `sufficient when daily capacity covers consumption with surplus`() {
        // 主路径·充足：折减后日运力 ≥ 日消耗，存量自给，不计算耗尽日；结余 = 运力 - 消耗。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(dailyCapacity = 30.0, dailyConsumption = 20.0, terrainFactor = 1.0),
        )
        assertTrue("运力覆盖消耗应判充足", outcome is SupplyLineContract.SupplyOutcome.Sufficient)
        val sufficient = outcome as SupplyLineContract.SupplyOutcome.Sufficient
        assertEquals("自给口径下不计算耗尽日", null, sufficient.remainingDays)
        assertEquals("日结余 = 运力 - 消耗", 10.0, sufficient.dailySurplus, 1e-9)
    }

    @Test
    fun `sufficient when stock outlasts tight threshold despite deficit`() {
        // 主路径·充足（耗存量）：日运力低于消耗，但存量可支撑天数高于临界门槛，仍判充足。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(dailyCapacity = 10.0, currentStock = 90.0, dailyConsumption = 20.0),
        )
        assertTrue("存量充足应判充足", outcome is SupplyLineContract.SupplyOutcome.Sufficient)
        val sufficient = outcome as SupplyLineContract.SupplyOutcome.Sufficient
        assertEquals("可支撑天数 = 存量 / 日亏空", 9.0, sufficient.remainingDays!!, 1e-9)
        assertTrue("可支撑天数应高于临界门槛",
            sufficient.remainingDays!! > SupplyLineContract.Contract.TIGHT_DAYS_THRESHOLD)
    }

    @Test
    fun `tight when remaining days fall inside critical window`() {
        // 临界档：日亏空 10、存量 20 → 2.0 日，落在 ≤ 3 日窗口，落 Tight 并回传亏空与天数。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(dailyCapacity = 10.0, currentStock = 20.0, dailyConsumption = 20.0),
        )
        assertTrue("贴近断粮应判临界", outcome is SupplyLineContract.SupplyOutcome.Tight)
        val tight = outcome as SupplyLineContract.SupplyOutcome.Tight
        assertEquals("可支撑天数 = 20 / 10", 2.0, tight.remainingDays, 1e-9)
        assertEquals("日亏空 = 消耗 - 运力", 10.0, tight.dailyDeficit, 1e-9)
        assertTrue("临界亏空必须为正", tight.dailyDeficit > 0.0)
    }

    @Test
    fun `starving when stock hits floor carries derivable decay and loss data`() {
        // 断粮档：存量触底落 Starving；后果必须是可推演数据（剩余天数 / 士气衰减 / 兵力折损 / 倾向），
        // 不许只给布尔值。
        // 日运力 10 < 日耗 20 → 日亏空 10；存量 0 触底，落断粮。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(currentStock = 0.0, dailyCapacity = 10.0, dailyConsumption = 20.0),
        )
        assertTrue("存量触底应判断粮", outcome is SupplyLineContract.SupplyOutcome.Starving)
        val starving = outcome as SupplyLineContract.SupplyOutcome.Starving
        assertEquals("断粮当日剩余天数为 0.0", 0.0, starving.remainingDays, 1e-9)
        assertEquals("每日士气衰减量取常量",
            SupplyLineContract.Contract.MORALE_DECAY_PER_DAY, starving.moraleDecayPerDay, 1e-9)
        assertEquals("每日兵力折损比例取常量",
            SupplyLineContract.Contract.STRENGTH_LOSS_RATIO_PER_DAY,
            starving.strengthLossRatioPerDay, 1e-9)
        assertTrue("投降倾向度落在 [0,1]",
            starving.surrenderTendency in 0.0..1.0)
        assertTrue("断粮理由应写明衰减与折损", starving.reason.contains("断粮"))
    }

    @Test
    fun `cut outcome takes priority over starving stock when route severed`() {
        // 断线：粮道被切断是硬生存条件，即使存量已触底，结论也落 Cut 而非 Starving。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(currentStock = 0.0, cutOff = true, routeLength = 120.0),
        )
        assertTrue("粮道切断应判 Cut", outcome is SupplyLineContract.SupplyOutcome.Cut)
        val cut = outcome as SupplyLineContract.SupplyOutcome.Cut
        assertEquals("被切折线长度回传快照原值", 120.0, cut.routeLength, 1e-9)
        assertTrue("断线理由应点明切断", cut.reason.contains("切断"))
    }

    @Test
    fun `zero capacity means deficit equals daily consumption`() {
        // 运力为 0：无后方补给，日亏空即当日消耗；存量 60、日耗 20 → 3.0 日，落临界。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(dailyCapacity = 0.0, currentStock = 60.0, dailyConsumption = 20.0),
        )
        assertTrue("零运力不应判数据异常", outcome !is SupplyLineContract.SupplyOutcome.InsufficientData)
        assertTrue("零运力应按亏空记账", outcome is SupplyLineContract.SupplyOutcome.Tight)
        val tight = outcome as SupplyLineContract.SupplyOutcome.Tight
        assertEquals("零运力时日亏空 = 日消耗", 20.0, tight.dailyDeficit, 1e-9)
        assertEquals("可支撑天数 = 60 / 20", 3.0, tight.remainingDays, 1e-9)
    }

    @Test
    fun `zero consumption keeps stock and reports capacity surplus`() {
        // 消耗为 0：不耗存量，不计算耗尽日；结余按地形折减后的日运力记。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(dailyConsumption = 0.0, dailyCapacity = 30.0, terrainFactor = 0.8),
        )
        assertTrue("无消耗应判充足", outcome is SupplyLineContract.SupplyOutcome.Sufficient)
        val sufficient = outcome as SupplyLineContract.SupplyOutcome.Sufficient
        assertEquals("无消耗口径下不计算耗尽日", null, sufficient.remainingDays)
        assertEquals("结余 = 运力 × 地形系数", 24.0, sufficient.dailySurplus, 1e-9)
    }

    @Test
    fun `missing route length yields insufficient data`() {
        // 边界·折线长度缺失：落 InsufficientData，不许按默认长度凑成充足。
        val outcome = SupplyLineContract.Contract.evaluate(snapshot(routeLength = null))
        assertTrue("缺折线长度应数据不足",
            outcome is SupplyLineContract.SupplyOutcome.InsufficientData)
        if (outcome is SupplyLineContract.SupplyOutcome.Sufficient) {
            fail("缺折线长度不得返回充足结论")
        }
    }

    @Test
    fun `terrain factor out of range yields insufficient data`() {
        // 边界·地形系数越界：> 1.0 的加成档与 ≤ 0 的不通档均判异常，不补正到 1.0。
        val tooHigh = SupplyLineContract.Contract.evaluate(snapshot(terrainFactor = 1.5))
        val nonPositive = SupplyLineContract.Contract.evaluate(snapshot(terrainFactor = -0.2))
        assertTrue("系数 > 1.0 应数据不足",
            tooHigh is SupplyLineContract.SupplyOutcome.InsufficientData)
        assertTrue("系数 ≤ 0 应数据不足",
            nonPositive is SupplyLineContract.SupplyOutcome.InsufficientData)
    }

    @Test
    fun `missing snapshot field yields insufficient data not sufficient`() {
        // 边界·快照缺字段：存量缺失落 InsufficientData；断言类型不为充足 / 临界 / 断粮 / 断线。
        val outcome = SupplyLineContract.Contract.evaluate(snapshot(currentStock = null))
        assertTrue("缺存量应数据不足",
            outcome is SupplyLineContract.SupplyOutcome.InsufficientData)
        when (outcome) {
            is SupplyLineContract.SupplyOutcome.Sufficient,
            is SupplyLineContract.SupplyOutcome.Tight,
            is SupplyLineContract.SupplyOutcome.Starving,
            is SupplyLineContract.SupplyOutcome.Cut -> fail("缺字段不得落入任何补给结论态")
            is SupplyLineContract.SupplyOutcome.InsufficientData -> Unit
        }
    }

    @Test
    fun `invalid data gate wins over cut flag in priority stack`() {
        // 多因素叠加优先级：数据闸门先于断线标志——系数越界且粮道被切，先落 InsufficientData，
        // 不把异常数据解释成断线。
        val outcome = SupplyLineContract.Contract.evaluate(
            snapshot(terrainFactor = 1.5, cutOff = true),
        )
        assertTrue("数据越界应优先判数据不足",
            outcome is SupplyLineContract.SupplyOutcome.InsufficientData)
        if (outcome is SupplyLineContract.SupplyOutcome.Cut) {
            fail("越界数据不得被断线结论覆盖")
        }
    }

    @Test
    fun `negative stock yields insufficient data`() {
        // 边界·负值越界：存量为负属快照数据异常，落 InsufficientData，不按 0 兜底成断粮。
        val outcome = SupplyLineContract.Contract.evaluate(snapshot(currentStock = -5.0))
        assertTrue("存量为负应数据不足",
            outcome is SupplyLineContract.SupplyOutcome.InsufficientData)
        if (outcome is SupplyLineContract.SupplyOutcome.Starving) {
            fail("负存量不得兜底成断粮")
        }
    }
}
