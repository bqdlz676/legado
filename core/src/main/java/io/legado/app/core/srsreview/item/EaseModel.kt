package io.legado.app.core.srsreview.item

/**
 * SM-2 简化强度模型：依据作答档位微调 ease，夹紧在 1.3..2.8 防止系数漂移失控。
 * 纯函数：同入参必得同结果，不读时钟、不产生副作用。
 */
object EaseModel {

    private const val MIN_EASE: Float = 1.3f   // 强度下限：低于此值间隔无法继续压缩，避免遗忘死循环
    private const val MAX_EASE: Float = 2.8f   // 强度上限：高于此值间隔增长过快，复习节奏失稳
    private const val HARD_DELTA: Float = 0.2f // 低分下调幅度：grade<3 视为遗忘，强度衰减
    private const val EASY_DELTA: Float = 0.1f // 高分上调幅度：grade>=4 视为熟练，强度小幅提升

    /**
     * 调整 ease：grade<3 减 0.2，grade>=4 加 0.1，grade==3 维持不变。
     * @param ease  当前强度系数
     * @param grade 作答档位 0..5，外部由 GradeGuard 夹紧后再传入
     */
    fun adjust(ease: Float, grade: Int): Float {
        val next = when {
            grade < 3 -> ease - HARD_DELTA  // 低分：遗忘一次，强度走弱
            grade >= 4 -> ease + EASY_DELTA // 高分：熟练一次，强度走强
            else -> ease                    // grade==3：中性档，保持原系数
        }
        return next.coerceIn(MIN_EASE, MAX_EASE) // 夹紧区间：避免 ease 越界导致间隔异常放大或塌缩
    }
}
