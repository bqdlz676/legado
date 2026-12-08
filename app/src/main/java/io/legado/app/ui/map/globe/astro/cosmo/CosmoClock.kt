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

    /** 是否处于推演态（注入非空）；供 S4 装配判定，不参与纯函数派生。 */
    fun hasInjection(): Boolean = injectedUtcMillis != null
}
