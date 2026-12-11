package io.legado.app.core.bookidentity.match

/**
 * 阈值判定：达到最低分才允许进入合并流程；默认 0.75f 覆盖 ISBN 或书名+作者等强证据组合。
 */
object Threshold {

    /** 接受判定：分数 >= min 即通过；min 只做下界比较，不在此处二次夹紧分数。 */
    fun accept(score: CandidateScore, min: Float = 0.75f): Boolean {
        return score.score >= min
    }
}
