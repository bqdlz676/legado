package io.legado.app.core.host.scribbleundo

/**
 * 撤销栈只读累计统计：入栈次数、撤销次数、重做次数、无可撤销次数、无可重做次数、
 * 非法次数、退化次数。
 *
 * 为什么独立于栈迁移：统计只做累计上报，不参与栈序判定；两个口径分开，
 * 避免「为了统计好看」反过来改撤销语义。
 *
 * @property pushes 新笔画入栈次数。
 * @property undos 成功撤销次数。
 * @property redos 成功重做次数。
 * @property noUndo 栈空却请求撤销的次数。
 * @property noRedo 重做栈空却请求重做的次数。
 * @property invalid 输入被判定非法的次数。
 * @property degraded 重做栈非空的现场次数。
 */
data class ScribbleundoStats(
    val pushes: Long,
    val undos: Long,
    val redos: Long,
    val noUndo: Long,
    val noRedo: Long,
    val invalid: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ScribbleundoStats = ScribbleundoStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "pushes" to pushes.toInt(),
        "undos" to undos.toInt(),
        "redos" to redos.toInt(),
        "noUndo" to noUndo.toInt(),
        "noRedo" to noRedo.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：操作点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ScribbleundoStatsRecorder {

    private var pushes = 0L
    private var undos = 0L
    private var redos = 0L
    private var noUndo = 0L
    private var noRedo = 0L
    private var invalid = 0L
    private var degraded = 0L

    /** 登记一次入栈请求。 */
    fun recordPush() {
        pushes++
    }

    /** 登记一次成功撤销。 */
    fun recordUndo() {
        undos++
    }

    /** 登记一次成功重做。 */
    fun recordRedo() {
        redos++
    }

    /** 登记一次无可撤销。 */
    fun recordNoUndo() {
        noUndo++
    }

    /** 登记一次无可重做。 */
    fun recordNoRedo() {
        noRedo++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次重做栈非空的退化现场。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ScribbleundoStats = ScribbleundoStats(
        pushes,
        undos,
        redos,
        noUndo,
        noRedo,
        invalid,
        degraded,
    )
}
