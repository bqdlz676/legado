package io.legado.app.core.srsreview.stats

/**
 * 留存率计算：答对数 / 总数；除零兜底 0f，结果夹紧在 0f..1f。
 * 纯函数：不读时钟、不记日志，异常入参靠夹紧与兜底收敛。
 */
object RetentionCalc {

    /**
     * @param correct 答对数
     * @param total   参与复习总数；total<=0 视为无样本，留存率回 0f，不做除零
     */
    fun retention(correct: Int, total: Int): Float {
        if (total <= 0) return 0f // 除零兜底：无样本不参与留存率统计
        val ratio = correct.toFloat() / total.toFloat()
        return ratio.coerceIn(0f, 1f) // 夹紧：correct>total 或负入参不允许留存率越界
    }
}
