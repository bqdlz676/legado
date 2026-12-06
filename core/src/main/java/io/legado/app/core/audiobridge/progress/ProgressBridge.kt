package io.legado.app.core.audiobridge.progress

/**
 * 朗读进度桥（纯 JVM，零平台依赖）。
 *
 * 干什么：维护朗读段有序队列——句号 / 段号换算成 [0,1] 进度分数；支持按句号跨句
 * 跳转与按「章号 + 句号」坐标跳转；目标越界时钳到首句 / 末句并留痕；空队列给
 * 0 进度空态，不崩溃。
 *
 * 〔划界〕本件只做坐标换算与跳转裁决，不发声、不读播放器 / 设备 / 时钟；段列表由
 * 调用方入参提供，当前时间不取自系统钟。
 *
 * 〔进度口径〕队列为空 → fraction 0.0；单段 → fraction 1.0；多段 →
 * currentIndex / (total - 1)，结果恒钳 [0.0, 1.0]。
 */
class ProgressBridge(segments: List<ProgressSegment>) {

    private val segments: List<ProgressSegment> = segments.toList()

    // 为什么：空队列首项指针置 -1，current() 回 null，snapshot() 回空态；不抛。
    private var currentIndex: Int = if (segments.isEmpty()) -1 else 0

    /** 队列段数；空队列为 0。 */
    fun total(): Int = segments.size

    /** 当前在桥段；无在桥段为 null。 */
    fun current(): ProgressSegment? = segments.getOrNull(currentIndex)

    /** 当前进度快照；空队列回 0 进度空态，不崩。 */
    fun snapshot(): BridgeProgress {
        if (segments.isEmpty()) {
            // 为什么：空队列 fraction 必须是确定的 0.0，避免上层除零或拿到 NaN。
            return BridgeProgress(-1, -1, 0.0, 0, empty = true)
        }
        val fraction = when (segments.size) {
            1 -> 1.0 // 为什么：唯一一段视为已就位，进度记满，避免 0/(1-1) 除零。
            else -> currentIndex.toDouble() / (segments.size - 1).toDouble()
        }.coerceIn(0.0, 1.0) // 为什么：指针异常残留时分数也不允许出 [0,1]。
        val cur = segments[currentIndex]
        return BridgeProgress(cur.chapterIndex, cur.sentenceIndex, fraction, segments.size, empty = false)
    }

    /**
     * 按句号跨句跳转：目标小于 0 钳到首句，目标大于等于段数钳到末句；
     * 命中范围内直达。钳制与否与原因写入结论。
     */
    fun jumpTo(targetIndex: Int): ProgressVerdict {
        if (segments.isEmpty()) {
            return ProgressVerdict.EmptyQueue("朗读队列为空：无可跳转段落")
        }
        if (targetIndex < 0) {
            // 为什么：越界向左钳到首句，而不是拒绝；阅读导航不能因点前一次而崩。
            currentIndex = 0
            return ProgressVerdict.Jumped(segments[0], clamped = true, "目标句号 $targetIndex 小于队首，钳制到首句")
        }
        if (targetIndex >= segments.size) {
            // 为什么：越界向右钳到末句，尾部边界同样收敛到有效段。
            currentIndex = segments.size - 1
            return ProgressVerdict.Jumped(
                segments.last(),
                clamped = true,
                "目标句号 $targetIndex 超出队尾 ${segments.size - 1}，钳制到末句",
            )
        }
        currentIndex = targetIndex
        return ProgressVerdict.Jumped(segments[targetIndex], clamped = false, "跳转到指定句")
    }

    /**
     * 按「章号 + 句号」坐标跳转：命中队列中首个同坐标段；未命中回 [Rejected]，
     * 不猜邻近段，避免把朗读起点落到错误章节。
     */
    fun jumpToCoordinate(chapterIndex: Int, sentenceIndex: Int): ProgressVerdict {
        if (segments.isEmpty()) {
            return ProgressVerdict.EmptyQueue("朗读队列为空：无可跳转段落")
        }
        val idx = segments.indexOfFirst {
            it.chapterIndex == chapterIndex && it.sentenceIndex == sentenceIndex
        }
        if (idx < 0) {
            return ProgressVerdict.Rejected("未找到坐标：章 $chapterIndex 句 $sentenceIndex")
        }
        currentIndex = idx
        return ProgressVerdict.Jumped(segments[idx], clamped = false, "按章句坐标跳转")
    }
}
