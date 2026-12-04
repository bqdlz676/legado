package io.legado.app.core.host.recycle2

/**
 * 取用回执：复用件还是新建件。
 *
 * @param item 取出的对象
 * @param created 空池新建标 true；复用既有游离件标 false
 */
data class PoolEntry<T>(val item: T, val created: Boolean)

/**
 * 还回回执：是否为重复归还；重复件丢弃不入池。
 *
 * @param doubleReturn 重复归还标 true：已在池内或未发出过的件二次还回
 */
data class Release2Result(val doubleReturn: Boolean)

/**
 * 泛型对象池：空池取用走工厂新建；还回入池复用。
 *
 * 口径与兜底：
 * - 同一对象重复还回：第二次起标 doubleReturn 并丢弃，不重复占槽。
 * - 池内只记游离件；已发出的件不重复入池，避免两个持有者共用同一实例。
 * - 相等比较走类型自身 equals/hashCode；值类型若不判等需调用方另持身份键。
 */
class Pool<T>(private val factory: () -> T) {

    private val free = mutableListOf<T>()
    private val issued = mutableSetOf<T>()

    /** 取用：池空则新建；有游离件则复用队尾件。 */
    fun acquire(): PoolEntry<T> {
        val recycled = free.removeLastOrNull()
        if (recycled != null) {
            issued.add(recycled)
            return PoolEntry(recycled, created = false)
        }
        val fresh = factory()
        issued.add(fresh)
        return PoolEntry(fresh, created = true)
    }

    /**
     * 还回：未发出过或已在池内的重复件标 doubleReturn 丢弃。
     *
     * @return 还回结果；doubleReturn 为 true 时件未入池
     */
    fun release(item: T): Release2Result {
        if (item in free || item !in issued) {
            return Release2Result(doubleReturn = true)
        }
        issued.remove(item)
        free.add(item)
        return Release2Result(doubleReturn = false)
    }

    /** 池内游离件数。 */
    fun idleCount(): Int = free.size
}
