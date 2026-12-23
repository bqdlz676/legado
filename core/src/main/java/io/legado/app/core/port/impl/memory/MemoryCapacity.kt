package io.legado.app.core.port.impl.memory

/**
 * 内存档容量闸：上限收口、淘汰最旧、清空，供三个内存端口实现共用。
 *
 * 为什么单列而不是各端口自己管链表：容量口径（上限多少、谁先被挤掉、清空是否连次序一起清）
 * 必须三处一致；集中到本件后，端口只负责「键 → 值」登记，淘汰次序由本件统一裁决。
 *
 * 边界口径：
 * - 容量上限 ≤0 时钳到 1（不抛异常：坏配置退化为最小容量，而不是崩装配）；
 * - 淘汰策略为 FIFO 最旧优先：重复登记同一键会挪到队尾（视为最新写入）；
 * - 纯内存操作，只用 [HashMap] / 有序表，不读系统时钟、不碰文件 IO、不取随机数；
 * - 键类型泛型化，由各端口传入自己的键类型（关键字串 / URL / 坐标点）。
 *
 * @param K 登记键类型；要求 equals / hashCode 语义稳定（数据类或不可变值类型）。
 * @param maxEntries 容量上限（条目数）；<1 时钳为 1。
 */
class MemoryCapacity<K>(maxEntries: Int) {

    /** 实际生效上限；构造期收敛非法值，运行期不再变。 */
    private val limit: Int = if (maxEntries < 1) 1 else maxEntries

    /** 写入次序表：队首最旧、队尾最新；与端口值表同增同减。 */
    private val order: MutableList<K> = mutableListOf()

    /** 生效容量上限（条目数）。 */
    fun maxEntries(): Int = limit

    /** 当前登记条目数。 */
    fun size(): Int = order.size

    /** 键是否已登记。 */
    fun contains(key: K): Boolean = key in order

    /**
     * 登记一次写入。
     *
     * 键已存在时先摘出再挂队尾（刷新为最新）；总数越过上限时从队首逐条淘汰最旧键。
     *
     * @return 本次被淘汰的最旧键；未发生淘汰返回 `null`。
     */
    fun insert(key: K): K? {
        order.remove(key)
        order.add(key)
        var evicted: K? = null
        while (order.size > limit) {
            evicted = order.removeAt(0)
        }
        return evicted
    }

    /** 摘除单个键；键不存在时静默无操作（不抛异常）。 */
    fun remove(key: K) {
        order.remove(key)
    }

    /** 清空全部次序记录；与端口值表的 [clear] 配对调用。 */
    fun clear() {
        order.clear()
    }
}
