package io.legado.app.core.host.recycle2

/**
 * 对象池层只读快照：取用、还回、新建、重复归还、溢出支路计数。
 *
 * @param acquireCount 取用总次数
 * @param releaseCount 还回总次数
 * @param createdCount 空池新建次数
 * @param doubleReturnCount 重复归还被丢弃次数
 * @param overflowCount 尺寸超上限归末桶次数
 */
data class RecycleStats(
    val acquireCount: Long,
    val releaseCount: Long,
    val createdCount: Long,
    val doubleReturnCount: Long,
    val overflowCount: Long,
) {

    companion object {
        /** 空基线：五项归零。 */
        val Empty: RecycleStats = RecycleStats(0, 0, 0, 0, 0)
    }
}

/** 可变累加器：取用与还回决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做回收。 */
class RecycleStatsRecorder {

    private var acquires = 0L
    private var releases = 0L
    private var created = 0L
    private var doubleReturns = 0L
    private var overflows = 0L

    /** 登记一次取用；新建件另计入 created 支路。 */
    fun recordAcquire(fresh: Boolean) {
        acquires++
        if (fresh) created++
    }

    /** 登记一次还回；重复归还另计入 doubleReturn 支路。 */
    fun recordRelease(doubleReturn: Boolean) {
        releases++
        if (doubleReturn) doubleReturns++
    }

    /** 登记一次尺寸溢出归末桶。 */
    fun recordOverflow() {
        overflows++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RecycleStats =
        RecycleStats(acquires, releases, created, doubleReturns, overflows)
}
