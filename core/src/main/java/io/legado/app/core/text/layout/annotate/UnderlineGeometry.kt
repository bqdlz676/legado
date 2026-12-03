package io.legado.app.core.text.layout.annotate

/**
 * 一条批注划线的落位结果：附着边坐标 + 折线点表。
 *
 * @property orientation 取向；点表坐标仍按页面系（x 向右、y 向下）给。
 * @property style 批注种类；双线股间距、便签角标归渲染层，本结果只给主线几何。
 * @property points 折线顶点表；直线为两端点，波浪为周期采样点。
 * @property thickness 线厚（格）；样式不带厚时仍按注入值透传，记账由样式标记分流。
 * @property offset 线离附着边的距离（格）；横排为字底下距，竖排为字左外距。
 * @property clamped 点表是否有顶点被页边界钳回。
 */
data class UnderlineStroke(
    val orientation: Orientation,
    val style: AnnotateStyle,
    val points: List<PointF>,
    val thickness: Float,
    val offset: Float,
    val clamped: Boolean,
)

/**
 * 批注划线几何：横排贴字底、竖排贴字左；波浪按周期与振幅给折线点列表。
 *
 * 〔注入口径〕线厚、距字身偏移、波浪周期与振幅全部由上层按主题字号注入；
 * 本层不持字号常量，换一套主题只改注入值，内核无分支要跟。
 *
 * 〔取向口径〕横排主走向为 x，附着边取字底（bottom + offset）；
 * 竖排主走向为 y，附着边取字左（left - offset）。触点两端若颠倒，主走向起止取 min/max。
 */
class UnderlineGeometry(
    val thickness: Float,
    val offset: Float,
    val wavePeriod: Float = DEFAULT_WAVE_PERIOD,
    val waveAmplitude: Float = DEFAULT_WAVE_AMPLITUDE,
) {

    /**
     * 算一条跨字段的划线；首末字矩形为空或退化时返回 null，不产几何。
     *
     * @param first 段首字身矩形。
     * @param last 段末字身矩形。
     * @param orientation 排版取向。
     * @param style 批注种类；波浪走周期采样，其余走两端直线。
     * @param page 版心边界；为 null 不做越界钳制。
     */
    fun stroke(
        first: AnnotateRect,
        last: AnnotateRect,
        orientation: Orientation,
        style: AnnotateStyle,
        page: PageBounds? = null,
    ): UnderlineStroke? {
        if (first.isEmpty || last.isEmpty) return null

        val horizontal = orientation == Orientation.HORIZONTAL
        val mainStart: Float
        val mainEnd: Float
        val attach: Float
        if (horizontal) {
            mainStart = minOf(first.left, last.left)
            mainEnd = maxOf(first.right, last.right)
            attach = first.bottom + offset
        } else {
            mainStart = minOf(first.top, last.top)
            mainEnd = maxOf(first.bottom, last.bottom)
            attach = first.left - offset
        }

        val points: List<PointF>
        var clamped = false
        if (style == AnnotateStyle.WAVE) {
            val built = waveAlong(mainStart, mainEnd, attach, horizontal, page)
            points = built.first
            clamped = built.second
        } else {
            val straight = straightAlong(mainStart, mainEnd, attach, horizontal, page)
            points = straight.first
            clamped = straight.second
        }

        return UnderlineStroke(
            orientation = orientation,
            style = style,
            points = points,
            thickness = thickness,
            offset = offset,
            clamped = clamped,
        )
    }

    /** 直线两端点；横排点 y 固定在字底边，竖排点 x 固定在字左边。 */
    private fun straightAlong(
        mainStart: Float,
        mainEnd: Float,
        attach: Float,
        horizontal: Boolean,
        page: PageBounds?,
    ): Pair<List<PointF>, Boolean> {
        val a = pointOf(mainStart, attach, horizontal, page)
        val b = pointOf(mainEnd, attach, horizontal, page)
        return listOf(a.first, b.first) to (a.second || b.second)
    }

    /**
     * 波浪折线：每个完整周期取两个半周期拐点（波峰 / 波谷交替），
     * 顶点数 = 2×完整周期数 + 1；末点不超出段末主走向坐标。
     */
    private fun waveAlong(
        mainStart: Float,
        mainEnd: Float,
        attach: Float,
        horizontal: Boolean,
        page: PageBounds?,
    ): Pair<List<PointF>, Boolean> {
        val length = mainEnd - mainStart
        val periods = if (wavePeriod > 0f) (length / wavePeriod).toInt().coerceAtLeast(0) else 0
        val half = wavePeriod / 2f
        val vertices = ArrayList<PointF>(2 * periods + 1)
        var clamped = false

        for (i in 0..2 * periods) {
            var main = mainStart + i * half
            if (main > mainEnd) main = mainEnd
            val perp = attach + if (i % 2 == 0) waveAmplitude else -waveAmplitude
            val built = pointOf(main, perp, horizontal, page)
            vertices += built.first
            clamped = clamped || built.second
        }
        return vertices to clamped
    }

    /** 合成一个页面系点；有版心边界时钳回并回传是否越界。 */
    private fun pointOf(
        main: Float,
        cross: Float,
        horizontal: Boolean,
        page: PageBounds?,
    ): Pair<PointF, Boolean> {
        var x = if (horizontal) main else cross
        var y = if (horizontal) cross else main
        var clamped = false
        if (page != null) {
            val cx = page.clampX(x)
            val cy = page.clampY(y)
            clamped = cx != x || cy != y
            x = cx
            y = cy
        }
        return PointF(x, y) to clamped
    }

    companion object {

        /** 波浪兜底周期（格）；注入非正时退回此值，避免除零。 */
        const val DEFAULT_WAVE_PERIOD: Float = 24f

        /** 波浪兜底振幅（格）；振幅取附着边两侧半幅。 */
        const val DEFAULT_WAVE_AMPLITUDE: Float = 3f
    }
}
