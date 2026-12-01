package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阵法展布推演契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 口径：正常成阵 → Deployed；正面受地形所限 → Cramped；铺不下 → Overflowed；
 * 越界字段 / 阵型未知 → InsufficientData。系数口径见
 * [FormationArrayContract.Contract] 常量 KDoc。
 */
class FormationArrayTest {

    /** 请求构造器：默认 160 兵、网格 10×10、方阵、骑兵比例 0.2、平原、无系数覆盖；
     *  边界用例逐项覆盖。 */
    private fun request(
        strength: Double = 160.0,
        gridWidth: Int = 10,
        gridHeight: Int = 10,
        formation: FormationArrayContract.Formation? = FormationArrayContract.Formation.SQUARE,
        cavalryRatio: Double = 0.2,
        terrain: FormationArrayContract.BattleTerrain = FormationArrayContract.BattleTerrain.PLAIN,
        factorOverride: Double = Double.NaN,
    ) = FormationArrayContract.FormationRequest(
        strength = strength,
        gridWidth = gridWidth,
        gridHeight = gridHeight,
        formation = formation,
        cavalryRatio = cavalryRatio,
        terrain = terrain,
        frontageFactorOverride = factorOverride,
    )

    /** 取各行横队宽（前 → 后）：按 y 分组统计每行格数，确定性顺序。 */
    private fun rowWidths(cells: List<FormationArrayContract.FormationCell>): List<Int> =
        cells.groupBy { it.y }
            .toSortedMap()
            .values
            .map { it.size }

    @Test
    fun `square array keeps even depth and equal cell load`() {
        // 方阵：160 兵 ÷ 10 兵/格 = 16 格，侧排面 4，四行等宽；格内均分 10 兵。
        val outcome = FormationArrayContract.Contract.deploy(request())
        assertTrue("方阵应正常展开", outcome is FormationArrayContract.FormationOutcome.Deployed)
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("四行等宽", listOf(4, 4, 4, 4), rowWidths(deployed.cells))
        assertEquals("总格数 = 160 ÷ 10", 16, deployed.cells.size)
        val loads = deployed.cells.map { it.strength }.distinct()
        assertEquals("格内兵力均分，仅一种负荷", 1, loads.size)
        assertEquals("格内兵力 = 160 ÷ 16", 10.0, loads.first(), 1e-9)
    }

    @Test
    fun `wild goose stretches both wings forward`() {
        // 雁行：100 兵 = 10 格；前排两翼展开 6 格，后排收翅 4 格，前宽后窄。
        val outcome = FormationArrayContract.Contract.deploy(
            request(strength = 100.0, formation = FormationArrayContract.Formation.WILD_GOOSE),
        )
        assertTrue("雁行应正常展开", outcome is FormationArrayContract.FormationOutcome.Deployed)
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        val widths = rowWidths(deployed.cells)
        assertTrue("前排宽于后排", widths.first() > widths.last())
        assertEquals("前排横队 6 格", 6, widths.first())
        val frontRow = deployed.cells.filter { it.y == 0 }
        assertTrue("前排有左翼格", frontRow.any { it.role == FormationArrayContract.CellRole.LEFT_WING })
        assertTrue("前排有右翼格", frontRow.any { it.role == FormationArrayContract.CellRole.RIGHT_WING })
    }

    @Test
    fun `scale fish stays sparse ahead and dense behind`() {
        // 鱼鳞：前列窄（3 格）疏、后列宽（6 格）密，前窄后宽。
        val outcome = FormationArrayContract.Contract.deploy(
            request(strength = 100.0, formation = FormationArrayContract.Formation.SCALE_FISH),
        )
        assertTrue("鱼鳞应正常展开", outcome is FormationArrayContract.FormationOutcome.Deployed)
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        val widths = rowWidths(deployed.cells)
        assertTrue("后队梯队宽于前列", widths[1] > widths.first())
        assertEquals("前列横队 3 格", 3, widths.first())
        assertEquals("后队梯队横队 6 格", 6, widths[1])
    }

    @Test
    fun `crane wing pushes center ahead and wraps wings`() {
        // 鹤翼：首行单格中军突出，次行两翼展开；首行角色为中军。
        val outcome = FormationArrayContract.Contract.deploy(
            request(strength = 100.0, formation = FormationArrayContract.Formation.CRANE_WING),
        )
        assertTrue("鹤翼应正常展开", outcome is FormationArrayContract.FormationOutcome.Deployed)
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        val widths = rowWidths(deployed.cells)
        assertEquals("首行单格突出", 1, widths.first())
        assertTrue("次行两翼展开", widths[1] > 1)
        val vanguard = deployed.cells.first { it.y == 0 }
        assertEquals("突出部为中军角色", FormationArrayContract.CellRole.CENTER, vanguard.role)
    }

    @Test
    fun `long snake marches as a single column`() {
        // 长蛇：100 兵 = 10 格，单列长线，正面恒 1、纵深 10，格标 x 恒 0。
        val outcome = FormationArrayContract.Contract.deploy(
            request(strength = 100.0, formation = FormationArrayContract.Formation.LONG_SNAKE),
        )
        assertTrue("长蛇应正常展开", outcome is FormationArrayContract.FormationOutcome.Deployed)
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("正面宽 = 1", 1, deployed.shape.frontWidth)
        assertEquals("纵深 = 10 格", 10, deployed.shape.depth)
        assertTrue("全部格标 x = 0", deployed.cells.all { it.x == 0 })
    }

    @Test
    fun `front width equals widest row`() {
        val outcome = FormationArrayContract.Contract.deploy(request())
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("正面宽 = 各行最大横队宽", rowWidths(deployed.cells).max(), deployed.shape.frontWidth)
    }

    @Test
    fun `depth equals row count`() {
        val outcome = FormationArrayContract.Contract.deploy(request())
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("纵深 = 排布行数", rowWidths(deployed.cells).size, deployed.shape.depth)
    }

    @Test
    fun `envelopment angle follows formation registry`() {
        val outcome = FormationArrayContract.Contract.deploy(
            request(formation = FormationArrayContract.Formation.CRANE_WING),
        )
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("鹤翼包抄角 55 度", 55.0, deployed.shape.envelopmentAngleDeg, 1e-9)
    }

    @Test
    fun `weaknesses are tagged from formation registry`() {
        val outcome = FormationArrayContract.Contract.deploy(request())
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertTrue("方阵弱点含侧翼", FormationArrayContract.Weakness.FLANK in deployed.shape.weaknesses)
        assertTrue("方阵弱点含后背", FormationArrayContract.Weakness.REAR in deployed.shape.weaknesses)
    }

    @Test
    fun `cavalry and infantry are split per cell`() {
        // 骑兵比例 0.2：160 兵中骑 32、步 128；每格骑 + 步 = 格内兵力。
        val outcome = FormationArrayContract.Contract.deploy(request())
        val deployed = outcome as FormationArrayContract.FormationOutcome.Deployed
        assertEquals("骑兵合计 = 160 × 0.2", 32.0, deployed.shape.cavalryStrength, 1e-9)
        assertEquals("步卒合计 = 160 × 0.8", 128.0, deployed.shape.infantryStrength, 1e-9)
        deployed.cells.forEach { cell ->
            assertEquals("格内骑 + 步 = 格内兵力", cell.strength, cell.cavalry + cell.infantry, 1e-9)
        }
    }

    @Test
    fun `mountain terrain compresses frontage and adds depth`() {
        // 平原雁行纵深 2；山地系数 0.5、网格宽 6 → 允许正面 3，裁翼后余量转入纵深（3 行）。
        val plain = FormationArrayContract.Contract.deploy(
            request(
                strength = 100.0,
                gridWidth = 10,
                formation = FormationArrayContract.Formation.WILD_GOOSE,
                terrain = FormationArrayContract.BattleTerrain.PLAIN,
            ),
        )
        val mountain = FormationArrayContract.Contract.deploy(
            request(
                strength = 100.0,
                gridWidth = 6,
                formation = FormationArrayContract.Formation.WILD_GOOSE,
                terrain = FormationArrayContract.BattleTerrain.MOUNTAIN,
            ),
        )
        assertTrue("山地应落压缩态", mountain is FormationArrayContract.FormationOutcome.Cramped)
        val cramped = mountain as FormationArrayContract.FormationOutcome.Cramped
        val plainDepth = (plain as FormationArrayContract.FormationOutcome.Deployed).shape.depth
        assertTrue("压缩正面损失格数 > 0", cramped.widthLoss > 0)
        assertTrue("加纵深：山地纵深 ≥ 平原纵深", cramped.shape.depth >= plainDepth)
        assertEquals("山地正面战力系数 0.50", 0.50, cramped.shape.frontPowerFactor, 1e-9)
        assertTrue("标记为地形压缩成阵", cramped.shape.terrainCompressed)
    }

    @Test
    fun `zero strength is rejected`() {
        val outcome = FormationArrayContract.Contract.deploy(request(strength = 0.0))
        assertTrue("零兵应落数据不足", outcome is FormationArrayContract.FormationOutcome.InsufficientData)
    }

    @Test
    fun `unknown formation is rejected without default fallback`() {
        val outcome = FormationArrayContract.Contract.deploy(request(formation = null))
        assertTrue("阵型未知应落数据不足", outcome is FormationArrayContract.FormationOutcome.InsufficientData)
    }

    @Test
    fun `deployment is deterministic across repeated calls`() {
        val first = FormationArrayContract.Contract.deploy(request())
        val second = FormationArrayContract.Contract.deploy(request())
        assertEquals("两次展布格表一致", first, second)
    }

    @Test
    fun `cavalry ratio above one is rejected`() {
        val outcome = FormationArrayContract.Contract.deploy(request(cavalryRatio = 1.2))
        assertTrue("骑兵比例 > 1 应落数据不足", outcome is FormationArrayContract.FormationOutcome.InsufficientData)
    }

    @Test
    fun `cavalry ratio below zero is rejected`() {
        val outcome = FormationArrayContract.Contract.deploy(request(cavalryRatio = -0.05))
        assertTrue("骑兵比例 < 0 应落数据不足", outcome is FormationArrayContract.FormationOutcome.InsufficientData)
    }

    @Test
    fun `non positive grid dimensions are rejected`() {
        val noWidth = FormationArrayContract.Contract.deploy(request(gridWidth = 0))
        assertTrue("网格宽 ≤ 0 应落数据不足", noWidth is FormationArrayContract.FormationOutcome.InsufficientData)
        val noHeight = FormationArrayContract.Contract.deploy(request(gridHeight = 0))
        assertTrue("网格高 ≤ 0 应落数据不足", noHeight is FormationArrayContract.FormationOutcome.InsufficientData)
    }

    @Test
    fun `army too large for grid overflows`() {
        // 1000 兵 = 100 格，2×2 网格仅 4 格容量，压缩后仍铺不下。
        val outcome = FormationArrayContract.Contract.deploy(
            request(strength = 1000.0, gridWidth = 2, gridHeight = 2),
        )
        assertTrue("兵力超网格应落铺不下", outcome is FormationArrayContract.FormationOutcome.Overflowed)
        val overflowed = outcome as FormationArrayContract.FormationOutcome.Overflowed
        assertTrue("溢出理由非空", overflowed.reason.isNotBlank())
    }

    @Test
    fun `out of bounds frontage factor is rejected`() {
        val outcome = FormationArrayContract.Contract.deploy(request(factorOverride = 1.5))
        assertTrue("压缩系数 > 1 应落数据不足", outcome is FormationArrayContract.FormationOutcome.InsufficientData)
    }
}
