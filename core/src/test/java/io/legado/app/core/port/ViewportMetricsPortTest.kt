package io.legado.app.core.port

import io.legado.app.core.card.CardSizeLayout
import io.legado.app.core.card.CardSizeNegotiator
import io.legado.app.core.card.CardSizeResult
import io.legado.app.core.card.CardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ViewportMetricsPort] 视口度量接缝单测（纯 JVM，只用 org.junit，零 Android / ui 依赖）。
 *
 * 本套用例钉的是「fake 端口 → 度量快照 → 卡片尺寸协商」这条接缝：视口宽窄、安全区吃宽、
 * 未知类型键、空标题空描述六类边界，全部经端口快照喂给协商器，不直读平台 Configuration。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ViewportMetricsPortTest {

    /** 夹具：按给定视口度量构造 fake 端口；接口类型持有，钉可换性。 */
    private fun port(
        widthDp: Float,
        heightDp: Float = 800f,
        insetLeftDp: Float = 0f,
        insetTopDp: Float = 0f,
        insetRightDp: Float = 0f,
        insetBottomDp: Float = 0f,
        density: Float = 1f,
    ): ViewportMetricsPort = FakeViewportMetricsPort(
        ViewportMetrics(
            availableWidthDp = widthDp,
            availableHeightDp = heightDp,
            insetLeftDp = insetLeftDp,
            insetTopDp = insetTopDp,
            insetRightDp = insetRightDp,
            insetBottomDp = insetBottomDp,
            density = density,
        ),
    )

    /** 经端口快照取可用宽，再走协商器；类型 / 文本默认战役横卡短内容。 */
    private fun negotiate(
        port: ViewportMetricsPort,
        typeKey: String = CardType.CAMPAIGN_FEATURED_ROW.specKey,
        title: String = "标题",
        desc: String = "描述",
        source: String = "出处",
    ) = CardSizeNegotiator.negotiate(
        rawTypeKey = typeKey,
        title = title,
        desc = desc,
        source = source,
        availableWidthDp = port.currentMetrics().availableWidthDp,
    )

    /** 短内容固定高卡会抬到下限；容纳 / 抬限两态都带同一布局决策，统一取出供行宽断言。 */
    private fun layoutOf(result: CardSizeResult): CardSizeLayout = when (result) {
        is CardSizeResult.Laid -> result.layout
        is CardSizeResult.RaisedToFloor -> result.layout
        else -> throw AssertionError("期望容纳 / 抬限态，实际 $result")
    }

    @Test
    fun `窄屏宽度低于360dp协商出窄版每行字数`() {
        // 红点：窄屏被按常规宽折算行宽，或端口快照宽未透传给协商器，charsPerLine 断言会红。
        val port = port(widthDp = 320f)
        val layout = layoutOf(negotiate(port))
        // 版心宽 = 320 - 2×12 = 296；标题 16sp → floor(296/16) = 18 字 / 行。
        assertEquals(18, layout.title.charsPerLine)
        assertEquals(26, layout.desc.charsPerLine)
    }

    @Test
    fun `常规手机屏宽协商出中行宽档位`() {
        // 红点：常规宽屏行宽与窄屏雷同，说明可用宽未随快照变化，charsPerLine 断言会红。
        val port = port(widthDp = 392f)
        val layout = layoutOf(negotiate(port))
        // 版心宽 = 392 - 24 = 368；标题 16sp → floor(368/16) = 23 字 / 行。
        assertEquals(23, layout.title.charsPerLine)
    }

    @Test
    fun `平板宽屏协商出宽版每行字数`() {
        // 红点：平板宽屏被钳到手机行宽，或宽高 / 密度快照未回读，charsPerLine 断言会红。
        val port = port(widthDp = 800f, heightDp = 1280f, density = 2.75f)
        val metrics = port.currentMetrics()
        assertEquals(800f, metrics.availableWidthDp, 1e-6f)
        assertEquals(2.75f, metrics.density, 1e-6f)
        val layout = layoutOf(negotiate(port))
        // 版心宽 = 800 - 24 = 776；标题 16sp → floor(776/16) = 48 字 / 行。
        assertEquals(48, layout.title.charsPerLine)
    }

    @Test
    fun `安全区左右吃掉宽度后版心收窄仍合法协商`() {
        // 红点：大 Insets 被忽略（按整屏宽折行），或 insets 字段未随快照留存，charsPerLine / insets 断言会红。
        // 屏宽 360dp，左右安全区各吃 150dp，扣减后版心可用宽 60dp。
        val port = port(widthDp = 60f, insetLeftDp = 150f, insetRightDp = 150f)
        val metrics = port.currentMetrics()
        assertEquals(150f, metrics.insetLeftDp, 1e-6f)
        assertEquals(150f, metrics.insetRightDp, 1e-6f)
        val layout = layoutOf(negotiate(port))
        // 版心宽 = 60 - 24 = 36；标题 16sp → floor(36/16) = 2 字 / 行。
        assertEquals(2, layout.title.charsPerLine)
    }

    @Test
    fun `安全区吃光宽度后走宽非法态不猜默认宽兜底`() {
        // 红点：Insets 吃光可用宽被静默按合法宽测算，子类型断言会红。
        val port = port(widthDp = 0f, insetLeftDp = 180f, insetRightDp = 180f)
        val invalid = negotiate(port) as CardSizeResult.InvalidWidth
        assertEquals(0f, invalid.widthDp, 1e-6f)
    }

    @Test
    fun `未知类型键回落未知类型态不兜底成默认档`() {
        // 红点：未知名被静默映射到某默认卡，子类型或原始键名断言会红。
        val port = port(widthDp = 392f)
        val unknown = negotiate(port, typeKey = "雷电卡片") as CardSizeResult.UnknownType
        assertEquals("雷电卡片", unknown.rawKey)
    }

    @Test
    fun `空标题走标题缺失态空描述空出处记零行零高`() {
        // 红点：空标题被按空串折行放行，或空槽位凭空占一行高，子类型 / 行数 / 高度断言会红。
        val blankTitle = negotiate(port(widthDp = 392f), title = "   ")
        assertTrue(blankTitle is CardSizeResult.MissingTitle)

        val port = port(widthDp = 392f)
        val laid = negotiate(
            port,
            typeKey = CardType.SHARE_EXCERPT.specKey,
            title = "文段",
            desc = "",
            source = "出处",
        ) as CardSizeResult.Laid
        assertEquals(0, laid.layout.desc.shownLines)
        assertEquals(0f, laid.layout.desc.heightDp, 1e-6f)
        assertEquals(1, laid.layout.source.shownLines)
    }
}
