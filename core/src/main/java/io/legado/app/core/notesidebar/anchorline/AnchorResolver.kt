package io.legado.app.core.notesidebar.anchorline

/**
 * 锚点解析产出：避让 / 钳制后的锚点清单 + 统计留痕。
 *
 * @param anchors 输出锚点，按槽位序、身份 id 确定性排列
 * @param report 处置统计与留痕
 */
data class AnchorOutcome(
    val anchors: List<AnchorResult>,
    val report: AnchorReport,
)

/**
 * 侧栏引线锚点解析纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：「目标行中线落在哪、是否顶到上下边界、相邻锚点是否要让开」是给定
 * 几何后的纯规则计算；不读时钟、不读全局状态、不持视图。
 *
 * 〔口径冻结〕
 * - 脏请求剔除留痕：slotIndex <0、noteId 空白，一律不进解析。
 * - 边界钳制：目标高于上内距钳到上内距，低于下内距钳到下内距；越界不抛异常。
 * - 上下避让：按槽位序遍历，相邻锚点纵向间距不足 [minGap] 时向下推让；推让越下界则
 *   钳到下内距并留痕「避让空间不足」。
 * - 边界脏数据兜底：下内距低于上内距（版面高不足双边距）时压成单线位，不产生倒置区间。
 *
 * 浮点口径：本层几何只做线性加减与大小比较，[EPSILON] 吸收 0.1+0.2 类浮点抖动；
 * 坐标不参与取整 / 哈希，越界与重叠判定一律带此容差比较。
 */
object AnchorResolver {

    /** 浮点比较容差：仅用于越界 / 间距判定，不用于坐标取整。 */
    private const val EPSILON: Float = 1e-6f

    /** 缺省相邻锚点最小纵向间距：避免引线在侧栏上叠成一束。 */
    const val DEFAULT_MIN_GAP: Float = 16f

    /** 缺省上下边界内距：锚点不贴死版心顶 / 底边线。 */
    const val DEFAULT_MARGIN: Float = 8f

    /**
     * 解析入口：脏请求剔除 → 边界钳制 → 相邻间距避让 → 落点与标记一次成型。
     *
     * 为什么收口在本入口：锚定请求清单只由上层注入，本入口不就地改写；剔除、钳制、
     * 避让只随本入口推进，同输入重复解析结论一致。
     *
     * @param anchors 入参锚定请求清单；空表出空结果，不抛运行时异常
     * @param topBound 版心上边界 y（版心顶为 0）
     * @param bottomBound 版心下边界 y
     * @param minGap 相邻锚点最小纵向间距；<0 时回落 [DEFAULT_MIN_GAP]
     * @param margin 上下边界内距；<0 时回落 [DEFAULT_MARGIN]
     */
    fun resolve(
        anchors: List<LineAnchor>,
        topBound: Float,
        bottomBound: Float,
        minGap: Float = DEFAULT_MIN_GAP,
        margin: Float = DEFAULT_MARGIN,
    ): AnchorOutcome {
        val traces = mutableListOf<AnchorTrace>()
        var invalid = 0
        val valid = mutableListOf<LineAnchor>()

        for (anchor in anchors) {
            // 脏槽位序：序号 <0 无对应槽位，剔除留痕。
            if (anchor.slotIndex < 0) {
                invalid++
                traces += AnchorTrace(anchor.noteId, "槽位序号越界（<0），剔除留痕")
                continue
            }
            // 空身份：noteId 空白无法回显注记，剔除留痕。
            if (anchor.noteId.isBlank()) {
                invalid++
                traces += AnchorTrace(anchor.noteId, "注记 id 空白，剔除留痕")
                continue
            }
            valid += anchor
        }

        // 间距 / 内距非法回落缺省：避免调用方传负数导致避让逻辑反向。
        val gap = if (minGap < 0f) DEFAULT_MIN_GAP else minGap
        val pad = if (margin < 0f) DEFAULT_MARGIN else margin

        // 内距区间：版面高不足双边距时压成单线位，杜绝上界高于下界的倒置区间。
        val upper = topBound + pad
        val lower = if (bottomBound - pad < upper) upper else bottomBound - pad

        // 确定性排序：槽位序 → 身份 id；避让遍历顺序由此固定。
        val ordered = valid.sortedWith(compareBy({ it.slotIndex }, { it.noteId }))

        val results = mutableListOf<AnchorResult>()
        var prevY: Float? = null
        var clampedTop = 0
        var clampedBottom = 0
        var pushedCount = 0

        for (anchor in ordered) {
            var y = anchor.targetLineY
            var hitTop = false
            var hitBottom = false
            var pushed = false

            // 上边界钳制：目标高于上内距，拉回上内距并标记。
            if (y < upper - EPSILON) {
                y = upper
                hitTop = true
            }
            // 下边界钳制：目标低于下内距，拉回下内距并标记。
            if (y > lower + EPSILON) {
                y = lower
                hitBottom = true
            }

            // 相邻间距避让：与上一枚锚点间距不足则向下推让；推让越下界再钳制。
            val previous = prevY
            if (previous != null && y < previous + gap - EPSILON) {
                y = previous + gap
                pushed = true
                if (y > lower + EPSILON) {
                    y = lower
                    hitBottom = true
                    traces += AnchorTrace(anchor.noteId, "避让空间不足，保持下边界钳制位")
                }
            }

            if (hitTop) clampedTop++
            if (hitBottom) clampedBottom++
            if (pushed) pushedCount++

            results += AnchorResult(
                slotIndex = anchor.slotIndex,
                noteId = anchor.noteId,
                resolvedY = y,
                clampedTop = hitTop,
                clampedBottom = hitBottom,
                gapPushed = pushed,
            )
            prevY = y
        }

        val report = AnchorReport(
            inputCount = anchors.size,
            resolvedCount = results.size,
            clampedTopCount = clampedTop,
            clampedBottomCount = clampedBottom,
            gapPushedCount = pushedCount,
            traces = traces,
        )
        return AnchorOutcome(results, report)
    }
}
