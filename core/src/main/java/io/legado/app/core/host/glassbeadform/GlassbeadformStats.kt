package io.legado.app.core.host.glassbeadform

/**
 * 料坯形制包的只读累计计数。
 * 为什么独立成件：Host 只负责迁移与计算，打点口径单独收口，
 * 后续接线观测可以只快照 Stats 而不触碰状态机内部。
 */
class GlassbeadformStats {

    /** 进入 Host 的总调用次数；含被拒入参与兜底路径。 */
    var eventTotal: Int = 0
        private set

    /** 计算成功、返回 OK 结果的次数。 */
    var validCount: Int = 0
        private set

    /** 被错误码拒入的次数；与 validCount 之和恒等于 eventTotal。 */
    var rejectedCount: Int = 0
        private set

    /** NaN / Infinite 被拦截的次数；浮点第一道闸。 */
    var nanGuardCount: Int = 0
        private set

    /** 数值越出可行区间被拒的次数。 */
    var rangeRejectCount: Int = 0
        private set

    /** 壁厚不小于外径、内腔非正被拒的次数。 */
    var geometryRejectCount: Int = 0
        private set

    /** 分母为零被保护分支接住的次数；正常工艺输入不应触发。 */
    var divZeroGuardCount: Int = 0
        private set

    /** 薄壁近似不成立、成器直径只作近似参考的次数。 */
    var thinWallCount: Int = 0
        private set

    /** 供料不足（裕度为负）的次数。 */
    var marginShortCount: Int = 0
        private set

    /** 供料有余（裕度非负）的次数。 */
    var marginSurplusCount: Int = 0
        private set

    /** 分级为余料档的次数；与裕度口径互为交叉核对。 */
    var surplusGradeCount: Int = 0
        private set

    /** 分级为缺料档的次数；与裕度口径互为交叉核对。 */
    var shortGradeCount: Int = 0
        private set

    fun recordEvent() {
        eventTotal += 1
    }

    fun recordValid(thinWall: Boolean, short: Boolean, grade: SupplyGrade) {
        validCount += 1
        if (thinWall) thinWallCount += 1
        if (short) marginShortCount += 1 else marginSurplusCount += 1
        when (grade) {
            SupplyGrade.SURPLUS -> surplusGradeCount += 1
            SupplyGrade.SHORT -> shortGradeCount += 1
            SupplyGrade.BALANCED -> Unit
        }
    }

    fun recordRejected(kind: RejectKind) {
        rejectedCount += 1
        when (kind) {
            RejectKind.NAN -> nanGuardCount += 1
            RejectKind.RANGE -> rangeRejectCount += 1
            RejectKind.GEOMETRY -> geometryRejectCount += 1
            RejectKind.DIV_ZERO -> divZeroGuardCount += 1
        }
    }

    /** 快照成只读 Map；键名固定，接线侧按键取数，不要依赖枚举序号。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "validCount" to validCount,
        "rejectedCount" to rejectedCount,
        "nanGuardCount" to nanGuardCount,
        "rangeRejectCount" to rangeRejectCount,
        "geometryRejectCount" to geometryRejectCount,
        "divZeroGuardCount" to divZeroGuardCount,
        "thinWallCount" to thinWallCount,
        "marginShortCount" to marginShortCount,
        "marginSurplusCount" to marginSurplusCount,
        "surplusGradeCount" to surplusGradeCount,
        "shortGradeCount" to shortGradeCount
    )

    /** 拒入类别；与 FormCode 对应，但只保留 Stats 需要汇总的四桶。 */
    enum class RejectKind {
        NAN, RANGE, GEOMETRY, DIV_ZERO
    }

    companion object {
        /** 空统计件；供测试与未接线路径使用，字段全部归零。 */
        val Empty: GlassbeadformStats
            get() = GlassbeadformStats()
    }
}
