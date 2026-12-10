package io.legado.app.core.srsreview.item

/**
 * 作答档位守卫：把外部传入的 grade 夹紧到 0..5，防止非法档位污染调度与强度模型。
 * 纯函数：越界入参兜底成边界值，不抛异常，保证可重复调用。
 */
object GradeGuard {

    private const val MIN_GRADE: Int = 0 // 最低档：完全遗忘
    private const val MAX_GRADE: Int = 5 // 最高档：秒回

    /** 夹紧 grade 到 0..5；适用条件：所有外部档位入参在进入分支判断前先过本守卫。 */
    fun clamp(grade: Int): Int = grade.coerceIn(MIN_GRADE, MAX_GRADE)
}
