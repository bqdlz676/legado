package io.legado.app.ui.screenshot

/**
 * 长截图分段拼接纯函数规划器（功能内核，零 android / androidx import）。
 *
 * 裁决输入：段表 [List]<[ScreenshotSegment]> 与相邻段重叠像素 [Int]；输出封闭的
 * [ScreenshotStitchDecision]。不做 IO、不解码位图、不读图片、不读时钟、不起线程、
 * 不持有界面类型，也不就地改动入参段表。叠图绘制、像素比对与落盘由后置接线层完成，
 * 本件只出裁决。
 *
 * 判定顺序（确定序，闸闸相扣，前闸不过不进后闸）：
 * 1. 段表为空 → 拒绝 EMPTY_SEGMENTS（段数为 0 拒绝拼接）；
 * 2. 重叠像素为负 → 拒绝 NEGATIVE_OVERLAP；
 * 3. 任一段高非正 → 拒绝 INVALID_SEGMENT_HEIGHT；
 * 4. 序号不连续 / 重号 → 拒绝 GAPPED_SEQUENCE（缺段拒绝拼接）；
 * 5. 段高不一致 → 拒绝 UNIFORM_HEIGHT_MISMATCH（全段同高校验）；
 * 6. 重叠达到 / 超过段高 → 拒绝 OVERLAP_EXCEEDS_HEIGHT；
 * 7. 有效高度合计超预算 / 溢出 → 拒绝 TOTAL_HEIGHT_OVERFLOW；
 * 8. 成立态出 Accepted：拼接顺序为序号升序，有效高度 = 首段全高 + 其后每段（段高 − 重叠）。
 *
 * 纯度承诺：同一输入两次调用结论逐项一致；不抛运行时异常；边界一律走 sealed 出口，
 * 禁 `null`、禁默认值兜底、禁静默降级。
 */
object ScreenshotStitchPlanner {

    /**
     * 裁决主入口：段表 + 重叠像素 → 封闭结论。
     *
     * @param segments 待拼段表；空表、负重叠、非正段高、跳号 / 重号、段高不齐、
     * 重叠吃光段高或合计溢出均进对应拒绝分支
     * @param overlap 相邻两段上下叠接时忽略的重叠像素（非负且小于段高）
     */
    fun plan(segments: List<ScreenshotSegment>, overlap: Int): ScreenshotStitchDecision {
        if (segments.isEmpty()) {
            return reject(
                StitchRejectReason.EMPTY_SEGMENTS,
                "段列表为空：段数为 0，无段可拼，拒绝拼接",
            )
        }

        if (overlap < 0) {
            return reject(
                StitchRejectReason.NEGATIVE_OVERLAP,
                "重叠像素为负（$overlap）：叠接回退量不能小于 0",
            )
        }

        segments.forEach { segment ->
            if (segment.height <= 0) {
                return reject(
                    StitchRejectReason.INVALID_SEGMENT_HEIGHT,
                    "段 ${segment.order} 段高非正（${segment.height}）：段高必须为正像素",
                )
            }
        }

        val ordered = segments.sortedBy { it.order }
        ordered.forEachIndexed { index, segment ->
            if (segment.order != index) {
                return reject(
                    StitchRejectReason.GAPPED_SEQUENCE,
                    "序号不连续：排序后第 $index 位序号为 ${segment.order}，应为 $index；缺段或同号重复，拒绝拼接",
                )
            }
        }

        val firstHeight = ordered.first().height
        val mismatched = ordered.firstOrNull { it.height != firstHeight }
        if (mismatched != null) {
            return reject(
                StitchRejectReason.UNIFORM_HEIGHT_MISMATCH,
                "段高不一致：段 0 高 $firstHeight，段 ${mismatched.order} 高 ${mismatched.height}，无法按统一重叠量叠接",
            )
        }

        if (overlap >= firstHeight) {
            return reject(
                StitchRejectReason.OVERLAP_EXCEEDS_HEIGHT,
                "重叠 $overlap 达到 / 超过段高 $firstHeight：下一段贡献不出新像素，叠接口径不成立",
            )
        }

        val total = accumulateTotal(ordered.size, firstHeight, overlap)
        if (total < 0 || total > ScreenshotStitchLimits.MAX_EFFECTIVE_HEIGHT) {
            return reject(
                StitchRejectReason.TOTAL_HEIGHT_OVERFLOW,
                "有效高度合计超出预算上限（上限 ${ScreenshotStitchLimits.MAX_EFFECTIVE_HEIGHT} px），不截断不静默降级",
            )
        }

        return ScreenshotStitchDecision.Accepted(
            segmentCount = ordered.size,
            segmentHeight = firstHeight,
            overlap = overlap,
            orderedOrders = ordered.map { it.order },
            totalEffectiveHeight = total,
        )
    }

    /**
     * 累计有效高度：首段全高，其后每段扣除重叠量；逐步相加并护栏 Long 回绕。
     * 返回负值表示相加过程发生 Long 溢出（回绕），交上层判 TOTAL_HEIGHT_OVERFLOW。
     */
    private fun accumulateTotal(segmentCount: Int, height: Int, overlap: Int): Long {
        var total: Long = 0
        val firstDelta = height.toLong()
        if (total > Long.MAX_VALUE - firstDelta) {
            return -1L
        }
        total += firstDelta
        val nextDelta = (height - overlap).toLong()
        repeat(segmentCount - 1) {
            if (total > Long.MAX_VALUE - nextDelta) {
                return -1L
            }
            total += nextDelta
        }
        return total
    }

    /** 拒绝结论装配：裁决层不改写入参段表。 */
    private fun reject(
        reason: StitchRejectReason,
        message: String,
    ): ScreenshotStitchDecision.Rejected = ScreenshotStitchDecision.Rejected(
        reason = reason,
        message = message,
    )
}
