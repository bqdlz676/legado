package io.legado.app.core.text.layout.plate

/**
 * 鱼尾（版心上下两端的菱形装饰标记）排布：以版心中线为基准给出上、下两个包围矩形。
 * 本件只落矩形坐标，不画菱形、不压字避让；字与鱼尾的避让归上层排版。
 *
 * 〔偏移口径〕[offsetFromTop] 是相对版框内空顶边的向下偏移；越出内空高（<0 或 >
 * 内空高）即钳到版心中线并标 [clamped]——探出内空的鱼尾会压到框线或框外留白，
 * 中线是古籍鱼尾的对称本位，越界回这里最稳。
 *
 * 〔非法口径〕[heightPx] ≤0 判 [invalid]：零高 / 负高菱形无从落形，返回两个零矩形，
 * 不抛异常、不猜默认高度。
 */
object FishTail {

    /**
     * 算上下两鱼尾矩形。水平方向居中于版心横向中线，半宽取高度之半（菱形方形包围盒）；
     * 上鱼尾贴中线以上、下鱼尾贴中线以下，各占 heightPx 高。矩形探出内空时本件不裁，
     * 由上层按版框边界收口。
     */
    fun tails(
        frame: PlateFrame,
        offsetFromTop: Double,
        heightPx: Int,
    ): FishTailsResult {
        val invalid = heightPx <= 0
        if (invalid) {
            return FishTailsResult(
                centerY = frame.innerTop,
                upper = FishTailRect(0.0, 0.0, 0.0, 0.0),
                lower = FishTailRect(0.0, 0.0, 0.0, 0.0),
                clamped = false,
                invalid = true,
            )
        }
        if (frame.collapsed) {
            return FishTailsResult(
                centerY = frame.innerTop,
                upper = FishTailRect(0.0, 0.0, 0.0, 0.0),
                lower = FishTailRect(0.0, 0.0, 0.0, 0.0),
                clamped = false,
                invalid = false,
            )
        }

        val midY = frame.innerTop + frame.innerHeight / 2.0
        val midX = frame.innerLeft + frame.innerWidth / 2.0
        val beyond = offsetFromTop < 0.0 || offsetFromTop > frame.innerHeight
        val clamped = beyond
        val centerY = if (beyond) midY else frame.innerTop + offsetFromTop

        val h = heightPx.toDouble()
        val halfW = h / 2.0
        val upper = FishTailRect(
            leftX = midX - halfW,
            topY = centerY - h,
            rightX = midX + halfW,
            bottomY = centerY,
        )
        val lower = FishTailRect(
            leftX = midX - halfW,
            topY = centerY,
            rightX = midX + halfW,
            bottomY = centerY + h,
        )
        return FishTailsResult(
            centerY = centerY,
            upper = upper,
            lower = lower,
            clamped = clamped,
            invalid = false,
        )
    }
}

/**
 * 鱼尾包围矩形（半开区间口径：含左 / 上沿，不含右 / 下沿）。
 */
data class FishTailRect(
    val leftX: Double,
    val topY: Double,
    val rightX: Double,
    val bottomY: Double,
)

/**
 * 鱼尾排布回执。
 *
 * @property centerY 钳后鱼尾中线 y；非法高度时回内空上沿。
 * @property upper 上鱼尾矩形（中线以上）。
 * @property lower 下鱼尾矩形（中线以下）。
 * @property clamped 偏移越出内空高、已钳到中线。
 * @property invalid 高度 ≤0，回执为零矩形。
 */
data class FishTailsResult(
    val centerY: Double,
    val upper: FishTailRect,
    val lower: FishTailRect,
    val clamped: Boolean,
    val invalid: Boolean,
)
