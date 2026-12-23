package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 观察 / 推演双时钟源汇入口（纯 JVM 内核）。
 *
 * 出处：切片-27 §4.6.1（370 行）、冲突 6 第 1 条（双时钟禁令沿用）。
 * 口径：观察态返回系统时钟；推演态返回注入的 `injectedUtcMillis`，注入通道复用既有
 * `GlobeController.setObservationTime(utcMillis?)`（§2.1.6），本层不另开时钟源、不读第二个时钟。
 * 适用条件：契约派生统一从 [currentUtcMillis] 取时刻；观察 ↔ 推演切换只换时钟源，不改几何（§4.7 跨态约束 2）。
 * 线程安全：注入值用 `@Volatile` 可见性保证；纯函数派生本身无共享可变状态。
 */
object CosmoClock {

    /** 推演注入时刻；null = 观察态，走系统时钟。 */
    @Volatile
    private var injectedUtcMillis: Long? = null

    /** 取当前 UTC 毫秒：推演态返回注入值，观察态返回 `System.currentTimeMillis()`。 */
    fun currentUtcMillis(): Long = injectedUtcMillis ?: System.currentTimeMillis()

    /** 注入推演时刻；传 null 回到观察态（复用 `setObservationTime` 既有通道语义）。 */
    fun setInjected(utcMillis: Long?) {
        injectedUtcMillis = utcMillis
    }

    /**
     * 显式清除注入（退道相 / 宿主销毁时调）。
     *
     * 为什么单列一个方法：`setInjected(null)` 语义上「用户点了回实时」，而进程级静态变量在
     * 页面销毁后不会自己复位——不显式清，下次进道相会读到上一次的推演时刻，出现「时间穿越」残留；
     * 零残留验收要求视图销毁后无引用，静态可变状态是唯一可能越过销毁的那一个。
     * 幂等：重复调用不抛、状态一致。
     */
    fun clearInjection() {
        injectedUtcMillis = null
    }

    /**
     * 是否处于观察态（未注入）；供宿主在 onDispose 里做补齐判断。
     * 与 [hasInjection] **严格互补**（`isObserving() == !hasInjection()`，两者读同一个变量）：
     * 保留两个名字是因为调用侧读起来更顺（销毁时问「还在观察吗」、装配时问「有推演值吗」），
     * 不是两个不同状态——谁要把它们做成两个字段，就等于给同一事实留两份真相。
     */
    fun isObserving(): Boolean = injectedUtcMillis == null

    /** 是否处于推演态（注入非空）；供 S4 装配判定，不参与纯函数派生。 */
    fun hasInjection(): Boolean = injectedUtcMillis != null
}
