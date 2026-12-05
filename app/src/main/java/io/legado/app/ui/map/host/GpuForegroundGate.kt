package io.legado.app.ui.map.host

/**
 * FU-503 GPU 前台互斥门（乙-2 地图壳，挂载 D17）。
 *
 * 规则（规格 `docs/规格/乙-宿主界面-详细-20261205.md` §FU-503）：
 *  - 同一时刻只允许阅读页或地图页之一持有 GPU 前台；
 *  - 第二个不同 owner [acquire] 必须拒绝（双持有拒绝），不把既有持有者挤掉；
 *  - 显式抢占（`preempt = true`）时，被抢占方登记为「降级静态帧」而不是抛异常；
 *  - [release] 幂等：释放非持有者 / 门已空均为 no-op，不抛异常、不回滚状态。
 *
 * 本类是纯 JVM 状态机：不持 View、不 startActivity、不触 Android 运行时，可在单测内直跑。
 */
class GpuForegroundGate {

    /** 当前持有者 owner；null 表示门空闲。 */
    private var holder: String? = null

    /** 已被抢占、降级为静态帧的 owner 集合。 */
    private val degraded: MutableSet<String> = mutableSetOf()

    /** 抢占通知登记（副作用回调，不持 View）。 */
    private val preemptCallbacks: MutableList<(String) -> Unit> = mutableListOf()

    /** [release] 被调用的总次数（含幂等空释放），供断言幂等口径。 */
    var releaseCallCount: Int = 0
        private set

    /** 当前持有者；空闲返回 null。 */
    fun currentHolder(): String? = holder

    /** 门是否被持有。 */
    fun isHeld(): Boolean = holder != null

    /** 登记抢占回调：既有持有者被挤下时回调其 owner。 */
    fun registerPreemptCallback(callback: (String) -> Unit) {
        preemptCallbacks += callback
    }

    /**
     * 申请持有 GPU 前台。
     *
     * @param owner 持有方标识（如 `reader-page` / `map-shell:Planar2D`）。
     * @param preempt 门被他人持有时是否抢占；默认 false = 双持有拒绝。
     * @return true 申请到持有权；false 被拒绝（门被其他 owner 占用且未授权抢占）。
     */
    fun acquire(owner: String, preempt: Boolean = false): Boolean {
        val current = holder
        when {
            current == null -> {
                holder = owner
                degraded -= owner
                return true
            }
            current == owner -> return true
            preempt -> {
                degraded += current
                preemptCallbacks.forEach { it(current) }
                holder = owner
                degraded -= owner
                return true
            }
            else -> return false
        }
    }

    /**
     * 释放持有权。幂等：owner 不是当前持有者、或门已空闲，均静默 no-op，不抛异常。
     */
    fun release(owner: String) {
        releaseCallCount++
        if (holder == owner) {
            holder = null
        }
    }

    /** owner 是否处于「被抢占降级静态帧」状态。 */
    fun isDegraded(owner: String): Boolean = owner in degraded

    /** 当前全部降级静态帧 owner（快照）。 */
    fun degradedOwners(): Set<String> = degraded.toSet()
}
