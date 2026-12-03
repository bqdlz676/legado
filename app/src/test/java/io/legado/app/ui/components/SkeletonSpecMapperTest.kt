package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB290 骨架占位尺寸映射单测（纯 JVM，只用 org.junit + 算术，不引 Compose / Android 类型）。
 *
 * 对账口径：六类边界各走 sealed 拒绝态或确定序；合法输入按「整行铺满 / 末行靠左缘」两档出
 * 卡宽、行高、行高比与末行宽；同一输入幂等。B 段只认云端 CI 单测结果，本件不在本机执行。
 */
class SkeletonSpecMapperTest {

    // ─────────────────────────── 夹具 ───────────────────────────

    /**
     * 夹具 A：视口 360，6 项 3 列，间距 8，边距 12，总高 320。
     * 可用宽 336，预留间距 16，卡宽 106（向下取整），2 行，单行高 160，末行 3 项铺满。
     */
    private val aRequest = SkeletonSpecRequest(
        viewportWidthPx = 360,
        itemCount = 6,
        columnCount = 3,
        spacingPx = 8,
        sideMarginPx = 12,
        contentHeightPx = 320,
    )

    /**
     * 夹具 B：视口 360，5 项 3 列，余同 A；末行 2 项少于 3 列，靠左缘。
     */
    private val bRequest = aRequest.copy(itemCount = 5)

    /**
     * 夹具 C：视口 320，3 项 2 列，间距 10，边距 16，总高 240。
     * 可用宽 288，预留间距 10，卡宽 139，2 行，单行高 120，末行 1 项靠左缘。
     */
    private val cRequest = SkeletonSpecRequest(
        viewportWidthPx = 320,
        itemCount = 3,
        columnCount = 2,
        spacingPx = 10,
        sideMarginPx = 16,
        contentHeightPx = 240,
    )

    private fun resolved(state: SkeletonSpecState): SkeletonSpecState.Resolved =
        state as SkeletonSpecState.Resolved

    private fun rejected(state: SkeletonSpecState): SkeletonSpecState.Rejected =
        state as SkeletonSpecState.Rejected

    // ─────────────────────────── 拒绝态：视口 ───────────────────────────

    @Test
    fun `视口宽为零拒绝为 VIEWPORT_INVALID 不出一像素兜底`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(viewportWidthPx = 0))

        assertEquals(SkeletonSpecRejectReason.VIEWPORT_INVALID, rejected(state).reason)
        assertTrue(rejected(state).message.isNotEmpty())
    }

    @Test
    fun `视口宽为负拒绝为 VIEWPORT_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(viewportWidthPx = -10))

        assertEquals(SkeletonSpecRejectReason.VIEWPORT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 拒绝态：列数 ───────────────────────────

    @Test
    fun `列数为零拒绝为 COLUMN_COUNT_INVALID 不夹到单列`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(columnCount = 0))

        assertEquals(SkeletonSpecRejectReason.COLUMN_COUNT_INVALID, rejected(state).reason)
    }

    @Test
    fun `列数为负拒绝为 COLUMN_COUNT_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(columnCount = -2))

        assertEquals(SkeletonSpecRejectReason.COLUMN_COUNT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 拒绝态：条目数 ───────────────────────────

    @Test
    fun `条目数为零拒绝为 ITEM_COUNT_INVALID 不出空网格`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(itemCount = 0))

        assertEquals(SkeletonSpecRejectReason.ITEM_COUNT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 拒绝态：边距 ───────────────────────────

    @Test
    fun `边距为负拒绝为 INSET_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(sideMarginPx = -1))

        assertEquals(SkeletonSpecRejectReason.INSET_INVALID, rejected(state).reason)
    }

    @Test
    fun `双边距合计吃满视口拒绝为 INSET_INVALID`() {
        val state = SkeletonSpecMapper.map(
            aRequest.copy(viewportWidthPx = 100, sideMarginPx = 60),
        )

        assertEquals(SkeletonSpecRejectReason.INSET_INVALID, rejected(state).reason)
        assertTrue(rejected(state).message.contains("120"))
    }

    // ─────────────────────────── 拒绝态：间距 ───────────────────────────

    @Test
    fun `间距为负拒绝为 SPACING_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(spacingPx = -3))

        assertEquals(SkeletonSpecRejectReason.SPACING_INVALID, rejected(state).reason)
    }

    @Test
    fun `间距大到放不下列拒绝为 SPACING_EXCEEDS_VIEWPORT 不静默减列`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(spacingPx = 200))

        assertEquals(
            SkeletonSpecRejectReason.SPACING_EXCEEDS_VIEWPORT,
            rejected(state).reason,
        )
    }

    // ─────────────────────────── 拒绝态：内容高 ───────────────────────────

    @Test
    fun `内容高为零拒绝为 CONTENT_HEIGHT_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(contentHeightPx = 0))

        assertEquals(SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID, rejected(state).reason)
    }

    @Test
    fun `内容高为负拒绝为 CONTENT_HEIGHT_INVALID`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(contentHeightPx = -5))

        assertEquals(SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID, rejected(state).reason)
    }

    @Test
    fun `总高均摊后单行高为零拒绝为 CONTENT_HEIGHT_INVALID 不夹到一像素`() {
        // 3 项 2 列切 2 行，总高仅 1px，单行高向下取整为 0。
        val state = SkeletonSpecMapper.map(
            cRequest.copy(itemCount = 3, columnCount = 2, contentHeightPx = 1),
        )

        assertEquals(SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 校验顺序 ───────────────────────────

    @Test
    fun `校验顺序 视口闸先于列数闸 零视口配零列数落 VIEWPORT_INVALID`() {
        val state = SkeletonSpecMapper.map(
            aRequest.copy(viewportWidthPx = 0, columnCount = 0),
        )

        assertEquals(SkeletonSpecRejectReason.VIEWPORT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 合法几何：整行铺满 ───────────────────────────

    @Test
    fun `整行铺满夹具A 反算卡宽行高行数与末行宽`() {
        val resolved = resolved(SkeletonSpecMapper.map(aRequest))

        assertEquals(3, resolved.columnCount)
        assertEquals(6, resolved.itemCount)
        assertEquals(2, resolved.rowCount)
        assertEquals(3, resolved.lastRowCount)
        assertEquals(106, resolved.cardWidthPx)
        assertEquals(160, resolved.rowHeightPx)
        assertEquals(SkeletonRowAlign.FULL, resolved.align)
        assertEquals(334, resolved.lastRowWidthPx)
    }

    @Test
    fun `行高比等于单行高比卡宽 随入参算得不自持常量`() {
        val resolved = resolved(SkeletonSpecMapper.map(aRequest))

        assertEquals(160f / 106f, resolved.rowHeightRatio, 1e-6f)
    }

    // ─────────────────────────── 合法几何：末行靠左缘 ───────────────────────────

    @Test
    fun `末行两项少于三列落 START 末行宽只含两项加一间距`() {
        val resolved = resolved(SkeletonSpecMapper.map(bRequest))

        assertEquals(2, resolved.rowCount)
        assertEquals(2, resolved.lastRowCount)
        assertEquals(SkeletonRowAlign.START, resolved.align)
        assertEquals(220, resolved.lastRowWidthPx)
    }

    @Test
    fun `夹具C 单列末行靠左缘末行宽等于卡宽`() {
        val resolved = resolved(SkeletonSpecMapper.map(cRequest))

        assertEquals(2, resolved.rowCount)
        assertEquals(1, resolved.lastRowCount)
        assertEquals(139, resolved.cardWidthPx)
        assertEquals(120, resolved.rowHeightPx)
        assertEquals(SkeletonRowAlign.START, resolved.align)
        assertEquals(139, resolved.lastRowWidthPx)
    }

    @Test
    fun `单项单列整行铺满 卡宽等于可用宽`() {
        val request = SkeletonSpecRequest(
            viewportWidthPx = 300,
            itemCount = 1,
            columnCount = 1,
            spacingPx = 0,
            sideMarginPx = 16,
            contentHeightPx = 120,
        )
        val resolved = resolved(SkeletonSpecMapper.map(request))

        assertEquals(1, resolved.rowCount)
        assertEquals(1, resolved.lastRowCount)
        assertEquals(268, resolved.cardWidthPx)
        assertEquals(120, resolved.rowHeightPx)
        assertEquals(SkeletonRowAlign.FULL, resolved.align)
        assertEquals(268, resolved.lastRowWidthPx)
    }

    // ─────────────────────────── 幂等与事件入口 ───────────────────────────

    @Test
    fun `同一输入两次映射逐字段一致 纯函数幂等`() {
        val first = resolved(SkeletonSpecMapper.map(aRequest))
        val second = resolved(SkeletonSpecMapper.map(aRequest))

        assertEquals(first, second)
    }

    @Test
    fun `reduce 事件入口与 map 同口径一致`() {
        val event = SkeletonSpecEvent.Specify(aRequest)
        val viaReduce = SkeletonSpecMapper.reduce(
            SkeletonSpecState.Rejected(
                SkeletonSpecRejectReason.ITEM_COUNT_INVALID,
                "上一态不留痕",
                aRequest,
            ),
            event,
        )
        val viaMap = SkeletonSpecMapper.map(aRequest)

        assertEquals(viaMap, viaReduce)
    }

    // ─────────────────────────── 密度换算与留痕 ───────────────────────────

    @Test
    fun `toPx 按传入密度四舍五入换算 不读平台测量`() {
        assertEquals(24, SkeletonSpecMapper.toPx(dp = 12, density = 2.0f))
        assertEquals(18, SkeletonSpecMapper.toPx(dp = 12, density = 1.5f))
    }

    @Test
    fun `拒绝态消息带入读取值 不空泛`() {
        val state = SkeletonSpecMapper.map(aRequest.copy(spacingPx = -3))

        val rejected = rejected(state)
        assertTrue(rejected.message.contains("-3"))
        assertTrue(rejected.message.isNotEmpty())
    }
}
