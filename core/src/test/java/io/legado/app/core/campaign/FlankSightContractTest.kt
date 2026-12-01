package io.legado.app.core.campaign

import io.legado.app.core.port.VisionOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 侧翼包抄通视判定契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：敌位可见 + 通路可通行 + 敌方未警戒且未闯入半径 → 可包抄；遮蔽 / 地形阻断 /
 * 已警戒三条不可行路径分型互斥；缺字段、距离异常、端口未知态一律落 InsufficientData，
 * 不许猜成可包抄。
 */
class FlankSightContractTest {

    private fun observer() = MapFocusContract.FocusEntity(
        id = "flank-1",
        name = "侧翼分队",
        lat = 28.00,
        lng = 106.50,
        tier = 2,
    )

    private fun enemy() = MapFocusContract.FocusEntity(
        id = "enemy-1",
        name = "敌营",
        lat = 28.10,
        lng = 106.60,
        tier = 1,
    )

    private fun context(
        vision: VisionOutcome = VisionOutcome.Visible(4.2),
        flankRouteBlocked: Boolean? = false,
        enemyAlert: FlankSightContract.EnemyAlertState? =
            FlankSightContract.EnemyAlertState.UNAWARE,
        picketDistanceKm: Double? = 4.0,
        enemy: MapFocusContract.FocusEntity? = enemy(),
    ) = FlankSightContract.FlankSightContext(
        observer = observer(),
        enemy = enemy,
        vision = vision,
        flankRouteBlocked = flankRouteBlocked,
        enemyAlert = enemyAlert,
        picketDistanceKm = picketDistanceKm,
    )

    @Test
    fun `open sightline and unprepared enemy can flank`() {
        // 主路径：视线通、通路通、敌方未察觉且距离在警戒半径外，必须判可包抄。
        val outcome = FlankSightContract.Contract.evaluate(context())
        assertTrue("视线通 + 未警戒应可包抄", outcome is FlankSightContract.FlankSightOutcome.CanFlank)
        val flank = outcome as FlankSightContract.FlankSightOutcome.CanFlank
        assertEquals("侧翼分队标识回源快照", "flank-1", flank.observerId)
        assertEquals("敌方实体标识回源快照", "enemy-1", flank.enemyId)
    }

    @Test
    fun `occluded enemy position returns enemy not visible`() {
        // 不可行①：敌位被地形遮蔽，结果必须是 EnemyNotVisible，理由点明遮蔽。
        val outcome = FlankSightContract.Contract.evaluate(
            context(vision = VisionOutcome.Occluded("山脊遮断视线", blocker = null)),
        )
        assertTrue("遮蔽应判敌位不可见", outcome is FlankSightContract.FlankSightOutcome.NotFlankable.EnemyNotVisible)
        val blocked = outcome as FlankSightContract.FlankSightOutcome.NotFlankable.EnemyNotVisible
        assertTrue("理由应回源遮蔽原因", blocked.reason.contains("山脊"))
    }

    @Test
    fun `flank route blocked by terrain returns terrain blocked`() {
        // 不可行②：视线虽通，但侧翼通路被地形阻断，结果必须是 TerrainBlocked。
        val outcome = FlankSightContract.Contract.evaluate(
            context(flankRouteBlocked = true),
        )
        assertTrue("通路阻断应判地形阻断", outcome is FlankSightContract.FlankSightOutcome.NotFlankable.TerrainBlocked)
        val blocked = outcome as FlankSightContract.FlankSightOutcome.NotFlankable.TerrainBlocked
        assertTrue("理由应点明侧翼通路", blocked.reason.contains("侧翼通路"))
    }

    @Test
    fun `enemy already alerted returns enemy alerted`() {
        // 不可行③：敌方已拉哨示警，结果必须是 EnemyAlerted，警戒态回源 ALERT。
        val outcome = FlankSightContract.Contract.evaluate(
            context(enemyAlert = FlankSightContract.EnemyAlertState.ALERT),
        )
        assertTrue("已警戒应判不可包抄", outcome is FlankSightContract.FlankSightOutcome.NotFlankable.EnemyAlerted)
        val alerted = outcome as FlankSightContract.FlankSightOutcome.NotFlankable.EnemyAlerted
        assertEquals("警戒态回源快照", FlankSightContract.EnemyAlertState.ALERT, alerted.alertState)
    }

    @Test
    fun `missing enemy entity yields insufficient data not guess`() {
        // 数据不足①：缺敌方实体，必须 InsufficientData，不许按可包抄兜底。
        val outcome = FlankSightContract.Contract.evaluate(context(enemy = null))
        assertTrue("缺敌方实体应数据不足", outcome is FlankSightContract.FlankSightOutcome.InsufficientData)
        if (outcome is FlankSightContract.FlankSightOutcome.CanFlank) {
            fail("缺敌方实体不得返回可包抄")
        }
    }

    @Test
    fun `vision unknown degrades explicitly to insufficient data`() {
        // 降级路径：端口返回未知（地形数据缺失），必须显式落 InsufficientData，
        // 不猜可见、不猜遮蔽，更不判可包抄。
        val outcome = FlankSightContract.Contract.evaluate(
            context(vision = VisionOutcome.Unknown("地形快照过期未采")),
        )
        assertTrue("端口未知应数据不足", outcome is FlankSightContract.FlankSightOutcome.InsufficientData)
        val missing = outcome as FlankSightContract.FlankSightOutcome.InsufficientData
        assertTrue("理由应回源端口未知原因", missing.reason.contains("地形快照过期"))
        if (outcome is FlankSightContract.FlankSightOutcome.CanFlank) {
            fail("端口未知不得返回可包抄")
        }
    }

    @Test
    fun `inside sentry radius counts as alerted even if unaware`() {
        // 距离硬证据：快照虽标未察觉，但距敌哨 0.8 公里（≤ 警戒半径 1.5），视同已警戒。
        val outcome = FlankSightContract.Contract.evaluate(
            context(
                enemyAlert = FlankSightContract.EnemyAlertState.UNAWARE,
                picketDistanceKm = 0.8,
            ),
        )
        assertTrue("闯入警戒半径应判已警戒", outcome is FlankSightContract.FlankSightOutcome.NotFlankable.EnemyAlerted)
    }

    @Test
    fun `missing route state or alert snapshot yields insufficient data`() {
        // 数据不足②：通路状态 / 警戒态任一为 null，均落 InsufficientData，不猜默认通行或未警戒。
        val missingRoute = FlankSightContract.Contract.evaluate(context(flankRouteBlocked = null))
        val missingAlert = FlankSightContract.Contract.evaluate(context(enemyAlert = null))
        assertTrue("缺通路状态应数据不足", missingRoute is FlankSightContract.FlankSightOutcome.InsufficientData)
        assertTrue("缺警戒态应数据不足", missingAlert is FlankSightContract.FlankSightOutcome.InsufficientData)
    }

    @Test
    fun `wary enemy does not count as already alerted`() {
        // 档位对账：警惕（WARY）尚未拉哨，不按已警戒封死；距离在半径外时仍可包抄。
        val outcome = FlankSightContract.Contract.evaluate(
            context(enemyAlert = FlankSightContract.EnemyAlertState.WARY, picketDistanceKm = 4.0),
        )
        assertTrue("警惕未拉哨不应判已警戒", outcome is FlankSightContract.FlankSightOutcome.CanFlank)
    }

    @Test
    fun `negative picket distance yields insufficient data`() {
        // 边界：距离为负属数据异常，落 InsufficientData，不参与半径比对。
        val outcome = FlankSightContract.Contract.evaluate(context(picketDistanceKm = -1.0))
        assertTrue("负距离应数据不足", outcome is FlankSightContract.FlankSightOutcome.InsufficientData)
    }
}
