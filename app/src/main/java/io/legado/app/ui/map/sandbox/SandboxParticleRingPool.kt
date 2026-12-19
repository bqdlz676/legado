package io.legado.app.ui.map.sandbox

/**
 * 零分配固定槽位粒子池：容量固定、预分配数组、空闲槽用 IntArray 做环形队列（FIFO，槽号按 0..n-1 顺序发放）、原地覆写。
 * 取代「每帧 map/associateBy/copy」的表重建；泛型，不绑定任何具体粒子类型。
 *
 * 稳态（acquire/release 循环）不分配任何新对象：内部只用到数组与整数，不引入 List/Map/装箱。
 */
class SandboxParticleRingPool<T : Any>(val capacity: Int) {

    // 容量与两张数组标 @PublishedApi internal：只为让 forEachAlive 能 inline 消除每帧 lambda/闭包
    // 分配（public inline 不能直接读 private 成员）；对外语义仍是只读遍历，不暴露写口。
    // capacity <= 0 一律按 1 处理：防零长数组后续除零/越界，保证至少有一个可用槽位
    @PublishedApi
    internal val n: Int = if (capacity <= 0) 1 else capacity

    // 构造时一次性分配值数组；容量固定，后续不再扩容或复制
    @PublishedApi
    internal val values: Array<Any?> = arrayOfNulls(n)

    // 空闲槽环形队列：队列头 head，长度 freeCount；初始依次装入槽 0..n-1
    private val stack: IntArray = IntArray(n)

    // 占用标记：与值数组分离，用来区分「已占用但尚未 put」和「已释放」两种状态
    @PublishedApi
    internal val alive: BooleanArray = BooleanArray(n)

    // 队列头下标（0..n-1）
    private var head: Int = 0

    // 当前空闲槽数量；初值 n（全部空闲）
    private var freeCountValue: Int = n

    init {
        for (i in 0 until n) {
            stack[i] = i
        }
    }

    // size 用整数减法算，不额外维护计数器：少一个可能与队列状态不一致的状态源
    val size: Int
        get() = n - freeCountValue

    val freeCount: Int
        get() = freeCountValue

    /**
     * 取一个空闲槽下标；栈空（池满）时返回 -1 表示分配失败。
     */
    fun acquire(): Int {
        if (freeCountValue == 0) return -1 // 队列空安全：无空闲槽，不越界访问
        val slot = stack[head]
        head = if (head + 1 == n) 0 else head + 1 // 环回，避免额外取模
        freeCountValue--
        alive[slot] = true
        return slot
    }

    /**
     * 释放槽位；越界或重复释放同一槽一律静默忽略。
     * 重复 release 必须被忽略：已在空闲栈中的槽若再压一次会造成同一槽入栈两次，
     * 后续 acquire 可能把同一槽分给两个使用者，因此先用 alive 标记去重。
     */
    fun release(slot: Int) {
        if (slot < 0 || slot >= n) return // 越界静默忽略，不抛异常
        if (!alive[slot]) return // 已释放/非法槽：忽略，避免同一槽入队两次
        alive[slot] = false
        values[slot] = null
        var tail = head + freeCountValue
        if (tail >= n) tail -= n // 队尾环回
        stack[tail] = slot
        freeCountValue++
    }

    /**
     * 写入槽位载荷；只写值数组，不改变占用状态（占用状态由 acquire/release 管）。
     * slot 越界或槽位非法（未占用）时静默忽略，不抛异常。
     */
    fun put(slot: Int, value: T) {
        if (slot < 0 || slot >= n) return // 越界静默忽略
        if (!alive[slot]) return // 非法槽静默忽略，不改动占用状态
        values[slot] = value
    }

    /**
     * 读取槽位载荷；越界返回 null。
     */
    @Suppress("UNCHECKED_CAST")
    fun get(slot: Int): T? {
        if (slot < 0 || slot >= n) return null // 越界返回 null
        return values[slot] as T?
    }

    /**
     * 线性扫描数组，跳过 null 与未占用槽，逐个回调存活槽。
     * 遍历期间 action 内部调用 release 只改空闲队列、alive 标记和值元素，
     * 不挪动数组元素顺序；本方法按固定索引 0..n-1 推进，因此不会越界，
     * 也不会因为当前槽被释放而跳过后续存活槽。
     */
    inline fun forEachAlive(action: (slot: Int, value: T) -> Unit) {
        for (slot in 0 until n) {
            if (!alive[slot]) continue
            @Suppress("UNCHECKED_CAST")
            val value = values[slot] as T?
            if (value == null) continue // 跳过 null（占用但尚未 put 的槽）
            action(slot, value)
        }
    }

    /**
     * 清空整池：值数组全部置 null，占用标记复位，空闲队列恢复为 0..n-1、头下标归零。
     */
    fun clear() {
        values.fill(null)
        alive.fill(false)
        head = 0
        freeCountValue = n
        for (i in 0 until n) {
            stack[i] = i
        }
    }

    /**
     * 判断槽位是否存活；越界返回 false。
     */
    fun isAlive(slot: Int): Boolean {
        return slot >= 0 && slot < n && alive[slot]
    }
}
