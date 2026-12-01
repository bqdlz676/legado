package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢帛经纬交叠周期织纹契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：平纹棋盘交替浮沉；斜纹浮沉沿主对角线斜移；绫纹花位按花循环重复；
 * 经 / 纬密各自放大周期根数；交点明暗分浮起 / 沉下两档，浮起偏亮、沉下偏暗；
 * 经线粗细不均逐经施哈希且跨周期一致；周期取模铺贴边缘无缝；同种子逐位复现；
 * 经密 / 纬密 ≤ 0、织法未知且浮沉表缺失、浮沉表非法、周期超上限、非有限输入各有
 * 显式拒入分支。
 */
class SilkWeavePatternTest {

    private val plain = SilkWeavePatternContract.WeaveKind.PLAIN
    private val twill = SilkWeavePatternContract.WeaveKind.TWILL
    private val lampas = SilkWeavePatternContract.WeaveKind.LAMPAS

    private fun build(
        kind: SilkWeavePatternContract.WeaveKind? = plain,
        table: SilkWeavePatternContract.FloatingTable? = null,
        warpDensity: Double = 8.0,
        weftDensity: Double = 8.0,
        seed: Number? = 42,
        unevenness: Double = 0.0,
    ): SilkWeavePatternContract.SilkWeaveOutcome =
        SilkWeavePatternContract.Contract.build(
            kind, table, warpDensity, weftDensity, seed, unevenness,
        )

    private fun requireWoven(outcome: SilkWeavePatternContract.SilkWeaveOutcome):
        SilkWeavePatternContract.WeaveMatrix {
        assertTrue("应生成纯织纹，实得 $outcome",
            outcome is SilkWeavePatternContract.SilkWeaveOutcome.Woven)
        return (outcome as SilkWeavePatternContract.SilkWeaveOutcome.Woven).matrix
    }

    private fun requireUneven(outcome: SilkWeavePatternContract.SilkWeaveOutcome):
        SilkWeavePatternContract.SilkWeaveOutcome.Uneven {
        assertTrue("应落 Uneven 态，实得 $outcome",
            outcome is SilkWeavePatternContract.SilkWeaveOutcome.Uneven)
        val uneven = outcome as SilkWeavePatternContract.SilkWeaveOutcome.Uneven
        assertTrue("Uneven 必须带可读理由", uneven.reason.isNotBlank())
        return uneven
    }

    private fun requireDegraded(outcome: SilkWeavePatternContract.SilkWeaveOutcome):
        SilkWeavePatternContract.SilkWeaveOutcome.Degraded {
        assertTrue("应落 Degraded 边界态，实得 $outcome",
            outcome is SilkWeavePatternContract.SilkWeaveOutcome.Degraded)
        val degraded = outcome as SilkWeavePatternContract.SilkWeaveOutcome.Degraded
        assertTrue("Degraded 必须带可读理由", degraded.reason.isNotBlank())
        return degraded
    }

    private fun cell(matrix: SilkWeavePatternContract.WeaveMatrix, w: Int, e: Int) =
        SilkWeavePatternContract.Contract.cellAt(matrix, w, e)

    private fun upCells(matrix: SilkWeavePatternContract.WeaveMatrix) =
        matrix.cells.filter { it.up }

    private fun downCells(matrix: SilkWeavePatternContract.WeaveMatrix) =
        matrix.cells.filter { !it.up }

    @Test
    fun `plain weave alternates up and down checkerboard`() {
        // 平纹主路径：(w+e) 偶浮奇沉；横邻、纵邻浮沉必反。
        val matrix = requireWoven(build(kind = plain, warpDensity = 4.0, weftDensity = 4.0))
        matrix.cells.forEach { c ->
            assertEquals("平纹浮沉等于奇偶规则",
                (c.warpIndex + c.weftIndex) % 2 == 0, c.up)
        }
        for (e in 0 until matrix.periodWeft) {
            for (w in 0 until matrix.periodWarp) {
                if (w + 1 < matrix.periodWarp) {
                    assertTrue("横邻浮沉相反",
                        cell(matrix, w, e).up != cell(matrix, w + 1, e).up)
                }
                if (e + 1 < matrix.periodWeft) {
                    assertTrue("纵邻浮沉相反",
                        cell(matrix, w, e).up != cell(matrix, w, e + 1).up)
                }
            }
        }
    }

    @Test
    fun `twill weave shifts float along main diagonal`() {
        // 斜纹：沿主对角线（下移一行、右移一列）浮沉不变；逐行横移成斜向纹路。
        val matrix = requireWoven(build(kind = twill, warpDensity = 6.0, weftDensity = 6.0))
        for (e in 0 until matrix.periodWeft - 1) {
            for (w in 0 until matrix.periodWarp - 1) {
                assertEquals("主对角线浮沉连续",
                    cell(matrix, w, e).up, cell(matrix, w + 1, e + 1).up)
            }
        }
        val shifted = (0 until matrix.periodWarp).any { w ->
            cell(matrix, w, 0).up != cell(matrix, w, 1).up
        }
        assertTrue("相邻行浮沉沿斜向错开", shifted)
    }

    @Test
    fun `lampas flower cycle repeats every motif period`() {
        // 绫纹：花位母题按 4×4 循环重复；跨一个花回同位置浮沉 / 明暗逐位相等。
        val cycle = SilkWeavePatternContract.Contract.LAMPAS_FLOWER_CYCLE
        val matrix = requireWoven(build(kind = lampas, warpDensity = 8.0, weftDensity = 8.0))
        for (e in 0 until cycle) {
            for (w in 0 until cycle) {
                assertEquals("花循环重复后浮沉一致",
                    cell(matrix, w, e).up, cell(matrix, w + cycle, e + cycle).up)
                assertEquals("花循环重复后明暗一致",
                    cell(matrix, w, e).brightness, cell(matrix, w + cycle, e + cycle).brightness, 0.0)
            }
        }
    }

    @Test
    fun `warp density enlarges warp period threads`() {
        // 经密影响周期：密度越高单周期经线根数越多，纹理越细。
        val coarse = requireWoven(build(kind = plain, warpDensity = 2.0, weftDensity = 4.0))
        val fine = requireWoven(build(kind = plain, warpDensity = 8.0, weftDensity = 4.0))
        assertEquals("低经密周期经线根数", 2, coarse.periodWarp)
        assertEquals("高经密周期经线根数", 8, fine.periodWarp)
        assertTrue("高经密周期经线更多", fine.periodWarp > coarse.periodWarp)
    }

    @Test
    fun `weft density enlarges weft period threads`() {
        // 纬密影响周期：纬密越高单周期纬线根数越多。
        val coarse = requireWoven(build(kind = plain, warpDensity = 4.0, weftDensity = 2.0))
        val fine = requireWoven(build(kind = plain, warpDensity = 4.0, weftDensity = 8.0))
        assertEquals("低纬密周期纬线根数", 2, coarse.periodWeft)
        assertEquals("高纬密周期纬线根数", 8, fine.periodWeft)
        assertTrue("高纬密周期纬线更多", fine.periodWeft > coarse.periodWeft)
    }

    @Test
    fun `intersection brightness has two distinct levels`() {
        // 交点明暗：周期内浮起格与沉下格各成一档，矩阵不是单色平场。
        val matrix = requireWoven(build(kind = plain))
        assertTrue("周期内存在浮起交点", upCells(matrix).isNotEmpty())
        assertTrue("周期内存在沉下交点", downCells(matrix).isNotEmpty())
    }

    @Test
    fun `floating intersection is brighter than sinking`() {
        // 浮起偏亮：无不均度时浮起格平均明暗高于沉下格平均明暗。
        val matrix = requireWoven(build(kind = plain))
        val upMean = upCells(matrix).map { it.brightness }.average()
        val downMean = downCells(matrix).map { it.brightness }.average()
        assertTrue("浮起平均明暗高于沉下", upMean > downMean)
    }

    @Test
    fun `sinking intersection stays dark below floating floor`() {
        // 沉下偏暗：无不均度时最暗的浮起格仍亮于最亮的沉下格，两档不交叉。
        val matrix = requireWoven(build(kind = plain))
        val upMin = upCells(matrix).minOf { it.brightness }
        val downMax = downCells(matrix).maxOf { it.brightness }
        assertTrue("沉下格整体压在浮起格之下", downMax < upMin)
    }

    @Test
    fun `warp thread unevenness produces recorded variance`() {
        // 经线粗细不均：不均度 > 0 落 Uneven 态，方差 > 0，逐经系数不全相等且夹回区间。
        val uneven = requireUneven(build(kind = plain, unevenness = 0.12))
        assertTrue("粗细系数方差为正", uneven.variance > 0.0)
        assertTrue("存在两种以上经线粗细系数",
            uneven.matrix.cells.map { it.thickness }.distinct().size > 1)
        assertTrue("粗细系数夹在不均度区间内",
            uneven.matrix.cells.all { it.thickness in 0.88..1.12 })
    }

    @Test
    fun `period modulo lookup joins edges seamlessly`() {
        // 周期取模一致：周期两端同列 / 同行逐位相等；负序号绕回周期尾端也相等。
        val matrix = requireWoven(build(kind = plain, warpDensity = 6.0, weftDensity = 6.0))
        assertEquals("右缘接左缘（经向取模）",
            cell(matrix, 0, 2).brightness, cell(matrix, matrix.periodWarp, 2).brightness, 0.0)
        assertEquals("下缘接上缘（纬向取模）",
            cell(matrix, 2, 0).brightness, cell(matrix, 2, matrix.periodWeft).brightness, 0.0)
        assertEquals("负经向序号绕回尾端",
            cell(matrix, -1, 0).brightness, cell(matrix, matrix.periodWarp - 1, 0).brightness, 0.0)
    }

    @Test
    fun `zero warp density is rejected explicitly`() {
        // 经密 ≤ 0 显式拒入：线数无从排起，不按 1 根兜底。
        val degraded = requireDegraded(build(warpDensity = 0.0))
        assertTrue("拒入占位矩阵为空", degraded.matrix.cells.isEmpty())
        assertTrue("理由指向经密", degraded.reason.contains("经密"))
    }

    @Test
    fun `zero weft density is rejected explicitly`() {
        // 纬密 ≤ 0 显式拒入，与经密分支分立写明。
        val degraded = requireDegraded(build(weftDensity = 0.0))
        assertTrue("拒入占位矩阵为空", degraded.matrix.cells.isEmpty())
        assertTrue("理由指向纬密", degraded.reason.contains("纬密"))
    }

    @Test
    fun `unknown weave without floating table is rejected explicitly`() {
        // 织法未知且浮沉表缺失：无规则可排浮沉，不猜默认织法。
        val degraded = requireDegraded(build(kind = null, table = null))
        assertTrue("理由指向织法 / 浮沉表",
            degraded.reason.contains("织法") || degraded.reason.contains("浮沉表"))
    }

    @Test
    fun `ragged floating table is rejected explicitly`() {
        // 浮沉表行列不齐：无法构成循环，显式分支拒入。
        val table = SilkWeavePatternContract.FloatingTable(
            rows = listOf(listOf(true, false), listOf(true)),
        )
        val degraded = requireDegraded(build(kind = null, table = table))
        assertTrue("理由指向浮沉表", degraded.reason.contains("浮沉表"))
    }

    @Test
    fun `period over upper limit degrades explicitly`() {
        // 周期超上限：密度过高导致单轴根数 / 总格数超闸，拒入而不是折细周期兜底。
        val degraded = requireDegraded(build(warpDensity = 500.0, weftDensity = 500.0))
        assertTrue("拒入占位矩阵为空", degraded.matrix.cells.isEmpty())
        assertTrue("理由指向周期上限", degraded.reason.contains("周期"))
    }

    @Test
    fun `same inputs reproduce bitwise identical matrix`() {
        // 确定性主路径：同种子同参数两次生成，格列表逐项逐位相等（含不均度系数）。
        val first = requireUneven(build(kind = twill, unevenness = 0.08))
        val second = requireUneven(build(kind = twill, unevenness = 0.08))
        assertEquals("两次生成格数一致", first.matrix.cells.size, second.matrix.cells.size)
        assertEquals("同输入两次生成逐位相同", first.matrix.cells, second.matrix.cells)
    }

    @Test
    fun `non finite density lands in insufficient data`() {
        // 非有限输入（NaN / ±Infinity）沿周期与哈希链污染整份矩阵，入口落 InsufficientData。
        val nanOutcome = build(warpDensity = Double.NaN)
        assertTrue("NaN 经密落 InsufficientData，实得 $nanOutcome",
            nanOutcome is SilkWeavePatternContract.SilkWeaveOutcome.InsufficientData)
        val infOutcome = build(weftDensity = Double.POSITIVE_INFINITY)
        assertTrue("±Infinity 纬密落 InsufficientData，实得 $infOutcome",
            infOutcome is SilkWeavePatternContract.SilkWeaveOutcome.InsufficientData)
    }

    @Test
    fun `explicit floating table overrides weave rule`() {
        // 显式浮沉表优先：1×2 表 [浮, 沉]，周期内各列浮沉严格跟随表项。
        val table = SilkWeavePatternContract.FloatingTable(
            rows = listOf(listOf(true, false)),
        )
        val matrix = requireWoven(build(kind = null, table = table, warpDensity = 4.0, weftDensity = 2.0))
        for (e in 0 until matrix.periodWeft) {
            assertEquals("偶数列按表浮起", true, cell(matrix, 0, e).up)
            assertEquals("奇数列按表沉下", false, cell(matrix, 1, e).up)
        }
    }
}
