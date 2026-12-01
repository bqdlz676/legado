package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旧化痕迹分布契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：对折线居中贯通；四角折角按取定条数落位；奇偶页左右镜像；四向泛黄带峰值
 * 随黄化强度、晕宽随页短边比例；霉斑 / 水渍环总数不超污渍上限； retained 霉斑圆心落在
 * 版心之外；水渍环外缘深、环心浅；叠加顺序先污渍后折痕；全部强度归一 [0,1]；同输入
 * 逐位复现；页面尺寸 ≤ 0、折角数 ≤ 0、污渍上限为负、黄化强度为负、种子缺失 / 非整数
 * 各有显式拒入分支；超上限有界收口；非有限值落 InsufficientData；侵入版心落 Restricted
 * 并登记避让记录。
 */
class PaperAgingMarkTest {

    private val defaultWidth: Double = 300.0
    private val defaultHeight: Double = 420.0

    private fun assemble(
        width: Double = defaultWidth,
        height: Double = defaultHeight,
        pageIndex: Int = 0,
        seed: Number? = 42,
        foldCount: Int = 4,
        maxStains: Int = 8,
        yellowingStrength: Double = 0.35,
        textRect: PaperAgingMarkContract.TextRect? = null,
    ): PaperAgingMarkContract.PaperAgingMarkOutcome =
        PaperAgingMarkContract.Contract.assemble(
            width, height, pageIndex, seed, foldCount, maxStains,
            yellowingStrength, textRect,
        )

    private fun marksOf(outcome: PaperAgingMarkContract.PaperAgingMarkOutcome):
        List<PaperAgingMarkContract.AgingMark> = when (outcome) {
        is PaperAgingMarkContract.PaperAgingMarkOutcome.Aged -> outcome.marks
        is PaperAgingMarkContract.PaperAgingMarkOutcome.Restricted -> outcome.marks
        is PaperAgingMarkContract.PaperAgingMarkOutcome.Degraded -> outcome.marks
        is PaperAgingMarkContract.PaperAgingMarkOutcome.InsufficientData -> emptyList()
    }

    private fun requireDegraded(outcome: PaperAgingMarkContract.PaperAgingMarkOutcome):
        PaperAgingMarkContract.PaperAgingMarkOutcome.Degraded {
        assertTrue("应落 Degraded 边界态，实得 $outcome",
            outcome is PaperAgingMarkContract.PaperAgingMarkOutcome.Degraded)
        val degraded = outcome as PaperAgingMarkContract.PaperAgingMarkOutcome.Degraded
        assertTrue("Degraded 必须带可读理由", degraded.reason.isNotBlank())
        return degraded
    }

    private fun requireInsufficient(outcome: PaperAgingMarkContract.PaperAgingMarkOutcome):
        PaperAgingMarkContract.PaperAgingMarkOutcome.InsufficientData {
        assertTrue("应落 InsufficientData 边界态，实得 $outcome",
            outcome is PaperAgingMarkContract.PaperAgingMarkOutcome.InsufficientData)
        return outcome as PaperAgingMarkContract.PaperAgingMarkOutcome.InsufficientData
    }

    private fun folds(marks: List<PaperAgingMarkContract.AgingMark>) =
        marks.filterIsInstance<PaperAgingMarkContract.AgingMark.CornerMark>()

    private fun lines(marks: List<PaperAgingMarkContract.AgingMark>) =
        marks.filterIsInstance<PaperAgingMarkContract.AgingMark.FoldLineMark>()

    private fun molds(marks: List<PaperAgingMarkContract.AgingMark>) =
        marks.filterIsInstance<PaperAgingMarkContract.AgingMark.MoldMark>()

    private fun rings(marks: List<PaperAgingMarkContract.AgingMark>) =
        marks.filterIsInstance<PaperAgingMarkContract.AgingMark.RingMark>()

    private fun yellows(marks: List<PaperAgingMarkContract.AgingMark>) =
        marks.filterIsInstance<PaperAgingMarkContract.AgingMark.YellowMark>()

    @Test
    fun `central fold line sits on page mid axis full height`() {
        // 对折线主路径：沿页宽中轴贯通上下，相位为折痕；坐标不随页序镜像偏移。
        val marks = marksOf(assemble())
        val central = lines(marks).single { it.line.corner == null }
        assertEquals("对折线起点 x 为页宽一半", defaultWidth / 2.0, central.line.start.x, 1e-9)
        assertEquals("对折线终点 x 为页宽一半", defaultWidth / 2.0, central.line.end.x, 1e-9)
        assertEquals("对折线起点 y 为 0", 0.0, central.line.start.y, 1e-9)
        assertEquals("对折线终点 y 为页高", defaultHeight, central.line.end.y, 1e-9)
        assertEquals("对折线属折痕相位", PaperAgingMarkContract.Phase.FOLD, central.phase)
    }

    @Test
    fun `four corner folds occupy all four corners`() {
        // 四角折角：取定 4 条折角时四个方位各一，折角腿贴相邻页边。
        val marks = marksOf(assemble(foldCount = 4))
        val corners = folds(marks).map { it.fold.corner }.toSet()
        assertEquals("四角折角齐备", PaperAgingMarkContract.Corner.entries.toSet(), corners)
    }

    @Test
    fun `odd page mirrors corner positions left and right`() {
        // 奇偶镜像：偶页首角为左上，奇页左右互换后首角为右上；纵向角位不变。
        val even = marksOf(assemble(pageIndex = 0))
        val odd = marksOf(assemble(pageIndex = 1))
        assertEquals("偶页首折角为左上",
            PaperAgingMarkContract.Corner.TOP_LEFT, folds(even).first().fold.corner)
        assertEquals("奇页首折角镜像为右上",
            PaperAgingMarkContract.Corner.TOP_RIGHT, folds(odd).first().fold.corner)
    }

    @Test
    fun `edge yellowing bands cover four edges at given strength`() {
        // 边缘泛黄：四向各一条泛黄带，贴边峰值等于给定黄化强度。
        val marks = marksOf(assemble(yellowingStrength = 0.6))
        val bands = yellows(marks)
        assertEquals("四向泛黄带齐备", 4, bands.size)
        assertTrue("泛黄带峰值等于黄化强度", bands.all {
            kotlin.math.abs(it.band.peakIntensity - 0.6) < 1e-9
        })
        assertEquals("泛黄属污渍相位", PaperAgingMarkContract.Phase.STAIN, bands.first().phase)
    }

    @Test
    fun `yellowing band width scales with page short side`() {
        // 泛黄宽度：晕宽按短边比例推算；页面等比放大，晕宽同比例放大。
        val small = marksOf(assemble(width = 300.0, height = 420.0))
        val large = marksOf(assemble(width = 600.0, height = 840.0))
        val smallWidth = yellows(small).first().band.bandWidth
        val largeWidth = yellows(large).first().band.bandWidth
        assertTrue("小页晕宽为正", smallWidth > 0.0)
        assertEquals("大页晕宽为小页两倍", 2.0, largeWidth / smallWidth, 1e-9)
    }

    @Test
    fun `mold and ring counts do not exceed stain cap`() {
        // 霉斑数量：污渍上限内一半霉斑一半环，retained 污渍总数等于上限，不越界。
        val cap = 8
        val marks = marksOf(assemble(maxStains = cap))
        val stains = molds(marks) + rings(marks)
        assertEquals("污渍总数等于上限", cap, stains.size)
        assertTrue("霉斑条数不超过上限", molds(marks).size <= cap)
        assertTrue("水渍环条数不超过上限", rings(marks).size <= cap)
    }

    @Test
    fun `retained mold spots stay outside reading text rect or are attenuated`() {
        // 霉斑避开版心：位移收口的 retained 霉斑圆心落在版心之外；无法外离而保留者，
        // 强度必须已压到避让阈值以下（侵入则衰减或位移，两条收口路径都有断言）。
        val outcome = assemble(maxStains = 12)
        val rect = when (outcome) {
            is PaperAgingMarkContract.PaperAgingMarkOutcome.Aged -> outcome.field.textRect
            else -> defaultRectOf()
        }
        val marks = marksOf(outcome)
        molds(marks).forEach { spot ->
            val inside = spot.spot.center.x >= rect.x &&
                spot.spot.center.x <= rect.x + rect.width &&
                spot.spot.center.y >= rect.y &&
                spot.spot.center.y <= rect.y + rect.height
            assertTrue(
                "侵入版心的霉斑必须已衰减到阈值以下，实得强度 ${spot.spot.intensity}",
                !inside || spot.spot.intensity <= 0.10 + 1e-9,
            )
        }
    }

    @Test
    fun `water ring has deep rim and shallow center with wider outer radius`() {
        // 水渍环：同心弧带外缘深、环心浅；外半径大于内半径。
        val marks = marksOf(assemble(maxStains = 8))
        rings(marks).forEach { ring ->
            assertTrue("外半径大于内半径", ring.ring.outerRadius > ring.ring.innerRadius)
            assertTrue("外缘深于环心", ring.ring.rimIntensity > ring.ring.centerIntensity)
        }
    }

    @Test
    fun `overlay order places all stains before folds`() {
        // 叠加顺序：列表内所有污渍相位条目前于折痕相位条目；先污渍后折痕。
        val marks = marksOf(assemble())
        val lastStain = marks.indexOfLast { it.phase == PaperAgingMarkContract.Phase.STAIN }
        val firstFold = marks.indexOfFirst { it.phase == PaperAgingMarkContract.Phase.FOLD }
        assertTrue("存在污渍相位条目", lastStain >= 0)
        assertTrue("存在折痕相位条目", firstFold >= 0)
        assertTrue("污渍全部排在折痕之前", lastStain < firstFold)
    }

    @Test
    fun `every mark intensity is normalized within zero to one`() {
        // 强度归一：全部条目主强度落在闭区间 [0,1]，不出现越界值。
        val marks = marksOf(assemble())
        marks.forEach { mark ->
            assertTrue("强度须 ≥ 0，实得 ${mark.intensity}", mark.intensity >= 0.0)
            assertTrue("强度须 ≤ 1，实得 ${mark.intensity}", mark.intensity <= 1.0)
        }
    }

    @Test
    fun `page dimension non positive is rejected`() {
        // 页面 0 拒绝：宽 / 高为非正值落 Degraded 拒入，痕迹列表为空壳占位。
        val zeroWidth = requireDegraded(assemble(width = 0.0, height = 420.0))
        assertTrue("宽 0 拒入无痕迹", zeroWidth.marks.isEmpty())
        val zeroHeight = requireDegraded(assemble(width = 300.0, height = 0.0))
        assertTrue("高 0 拒入无痕迹", zeroHeight.marks.isEmpty())
    }

    @Test
    fun `missing or non integer seed is rejected`() {
        // 种子非法拒绝：null 不猜默认值；非整数无法派生确定性序列，均落 Degraded。
        val missing = requireDegraded(assemble(seed = null))
        assertTrue("种子缺失拒入无痕迹", missing.marks.isEmpty())
        val fractional = requireDegraded(assemble(seed = 42.5))
        assertTrue("种子非整数拒入无痕迹", fractional.marks.isEmpty())
    }

    @Test
    fun `same inputs reproduce bitwise identical marks`() {
        // 确定性主路径：同种子同参数两次生成，痕迹列表逐项逐位相等。
        val first = marksOf(assemble())
        val second = marksOf(assemble())
        assertEquals("两次生成痕迹数一致", first.size, second.size)
        assertEquals("同输入两次生成逐位相同", first, second)
    }

    @Test
    fun `fold count non positive is rejected`() {
        // 折痕数 ≤ 0 拒绝：没有折角可排，落 Degraded 拒入，不按 1 兜底。
        val degraded = requireDegraded(assemble(foldCount = 0))
        assertTrue("折角数 0 拒入无痕迹", degraded.marks.isEmpty())
    }

    @Test
    fun `negative stain cap rejected and oversized cap clamped`() {
        // 污渍上限越界：负值拒入；超上限截到 MAX_STAINS，痕迹可用并记收口理由。
        // 零面积版心保证候选不落避让分支，收口单独走 Degraded。
        val negative = requireDegraded(assemble(maxStains = -1))
        assertTrue("污渍上限负值拒入无痕迹", negative.marks.isEmpty())
        val oversized = requireDegraded(assemble(maxStains = 99, textRect = emptyRect()))
        assertTrue("超上限收口理由留痕", oversized.reason.contains("上限"))
        assertTrue("收口后污渍不超上限",
            (molds(oversized.marks) + rings(oversized.marks)).size <=
                PaperAgingMarkContract.Contract.MAX_STAINS)
    }

    @Test
    fun `yellowing strength negative rejected and oversized clamped`() {
        // 黄化强度越界：负值拒入；超上限夹回端点，泛黄峰值收口到 1。
        val negative = requireDegraded(assemble(yellowingStrength = -0.2))
        assertTrue("黄化负值拒入无痕迹", negative.marks.isEmpty())
        val oversized = requireDegraded(assemble(yellowingStrength = 1.5, textRect = emptyRect()))
        val peak = yellows(oversized.marks).first().band.peakIntensity
        assertEquals("超上限泛黄峰值夹回 1", 1.0, peak, 1e-9)
    }

    @Test
    fun `non finite inputs fall into insufficient data`() {
        // 非有限值闸：NaN 页面尺寸无法参与几何推算，落 InsufficientData 而非静默兜底。
        requireInsufficient(assemble(width = Double.NaN, height = 420.0))
        requireInsufficient(assemble(width = 300.0, height = Double.POSITIVE_INFINITY))
    }

    @Test
    fun `marks intruding text rect land in restricted outcome with avoidance records`() {
        // 版心避让：版心覆盖整页时污渍候选全部侵入，经外移 / 衰减收口，落 Restricted，
        // 避让逐条登记；retained 痕迹强度被压到阈值以下。
        val fullRect = PaperAgingMarkContract.TextRect(0.0, 0.0, defaultWidth, defaultHeight)
        val outcome = assemble(maxStains = 6, textRect = fullRect)
        assertTrue("侵入版心应落 Restricted，实得 $outcome",
            outcome is PaperAgingMarkContract.PaperAgingMarkOutcome.Restricted)
        val restricted = outcome as PaperAgingMarkContract.PaperAgingMarkOutcome.Restricted
        assertTrue("避让记录非空", restricted.avoided.isNotEmpty())
        assertTrue("Restricted 必须带可读理由", restricted.reason.isNotBlank())
        restricted.avoided.forEach { avoided ->
            assertTrue("避让动作属于登记的处置枚举",
                PaperAgingMarkContract.AvoidAction.entries.contains(avoided.action))
            assertTrue("收口后强度不越界", avoided.adjustedIntensity in 0.0..1.0)
        }
    }

    /** 零面积版心：仅落在单点上才算侵入，哈希候选几乎不会命中，用于隔离有界收口分支。 */
    private fun emptyRect(): PaperAgingMarkContract.TextRect =
        PaperAgingMarkContract.TextRect(defaultWidth / 2.0, defaultHeight / 2.0, 0.0, 0.0)

    private fun defaultRectOf(): PaperAgingMarkContract.TextRect {
        val inset = kotlin.math.min(defaultWidth, defaultHeight) * 0.10
        return PaperAgingMarkContract.TextRect(
            x = inset, y = inset,
            width = defaultWidth - inset * 2.0,
            height = defaultHeight - inset * 2.0,
        )
    }
}
