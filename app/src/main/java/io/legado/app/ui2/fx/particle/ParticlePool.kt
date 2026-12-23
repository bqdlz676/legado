package io.legado.app.ui2.fx.particle

/**
 * 粒子环形缓冲复用池：固定容量，槽位循环覆写，不随爆发次数分配新对象。
 *
 * 容量满时牺牲最老粒子并累计 overflow，保证新爆发不丢帧——
 * 宁可覆盖旧粒子，也不让当帧爆发被拒绝；被牺牲者计入 [overflowCount] 供降级层观察。
 *
 * 纯 Kotlin 数据结构，零 Compose 依赖，可在纯 JVM 单测中复核环形行为。
 */
class ParticlePool(capacity: Int) {

    private val cap = capacity.coerceAtLeast(1)
    private val slots = arrayOfNulls<Particle>(cap)
    private var next = 0
    private var live = 0
    private var over = 0
    private var last = -1

    /**
     * 占用槽位并返回覆写前的旧粒子（空槽为 null）。
     * 满槽绕回时旧粒子即被牺牲，计入 [overflowCount]。
     */
    fun acquire(): Particle? {
        val idx = next
        val old = slots[idx]
        if (old != null) {
            // 绕回覆写：槽内仍是存活粒子，即容量已满，牺牲最老一粒。
            over++
        } else {
            live++
        }
        slots[idx] = null // 待发射器写入新粒子
        next = (next + 1) % cap
        last = idx
        return old
    }

    /** 占用下一个环形槽位；返回槽位下标，容量非法时返回 null。 */
    fun acquireIndex(): Int? {
        acquire()
        return last.takeIf { it >= 0 }
    }

    /** 本次 [acquire] 占用的槽位下标；尚未占用时为 -1。 */
    fun lastIndex(): Int = last

    /** 读取槽内粒子；越界或空槽返回 null。 */
    operator fun get(index: Int): Particle? =
        if (index in 0 until cap) slots[index] else null

    /** 覆写槽位粒子；越界写入被忽略。 */
    operator fun set(index: Int, value: Particle) {
        if (index in 0 until cap) slots[index] = value
    }

    /** 回收槽位：置空并扣减存活数；重复回收同一槽位不会重复计数。 */
    fun release(index: Int) {
        if (index in 0 until cap && slots[index] != null) {
            slots[index] = null
            live--
        }
    }

    /** 当前在册粒子数。 */
    fun liveCount(): Int = live

    /** 自启动起被牺牲（满槽覆写）的粒子总数。 */
    fun overflowCount(): Int = over
}
