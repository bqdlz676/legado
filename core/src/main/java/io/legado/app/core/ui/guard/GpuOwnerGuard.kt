package io.legado.app.core.ui.guard

/**
 * D24 架构层 · GPU 前台占用守卫（切片-21-架构层 §1.3「GPU 不竞争 · 前台抑制」/
 * §1.4「GPU 不竞争 · 切回恢复」）。
 *
 * 规格口径：地图前台（resumed 占屏）期间，阅读 `onDraw` 空返回，不与地图抢 GPU 线程、
 * 不发起 GL / Canvas 绘制调用；地图退到后台 / 关闭后，阅读页按生命周期成对恢复绘制，
 * 切回首帧即恢复，不留空白态；无重复订阅、无残留地图渲染回调。
 *
 * 本件只做可测约束件：纯状态机，不含真实 GL 调用、不持有 Android 绘制对象。谁占着前台、
 * 占用是否成立、回调是否成对配对，由本守卫收口；真实绘制抑制由阅读 / 地图两侧接线层在
 * 绘制回调入口查 [isOccupied] 落地。
 *
 * 边界：纯 JVM，零平台包引用；占用以「属主标识」配对，`acquire` / [release] 必须成对，
 * 释放他人占用不成立；监听器在占用翻转时通知，摘监听器后计数归零，供测试断言无残留回调。
 */
class GpuOwnerGuard {

    /** 占用翻转监听：前台被占 / 释放时各回调一次，不重复触发。 */
    interface Listener {
        /** @param occupied true = 前台已被某属主占用；false = 已成对释放 */
        fun onOccupancyChanged(occupied: Boolean)
    }

    /** 当前占用属主标识；`null` = 前台空闲。 */
    private var owner: String? = null

    /** 订阅监听器清单；增删与通知都在锁内收口。 */
    private val listeners = mutableListOf<Listener>()

    /**
     * 申请前台占用。
     *
     * @param owner 属主标识（如地图引擎标识）；空白标识视为非法申请，不改变状态
     * @return true = 占用成立（空闲转入占用，或同一属主重复申请的幂等成立）；
     *   false = 已被其他属主占用，不得抢占
     */
    @Synchronized
    fun acquire(owner: String): Boolean {
        if (owner.isBlank()) return false
        val current = this.owner
        if (current == null) {
            this.owner = owner
            notifyOccupancy(true)
            return true
        }
        // 同一属主重复申请：幂等成立，不重复通知、不重复订阅。
        return current == owner
    }

    /**
     * 成对释放前台占用。
     *
     * @param owner 申请时的同一属主标识
     * @return true = 占用已释放并回到空闲；false = 空闲中，或试图释放他人占用，状态不变
     */
    @Synchronized
    fun release(owner: String): Boolean {
        val current = this.owner ?: return false
        if (current != owner) return false
        this.owner = null
        notifyOccupancy(false)
        return true
    }

    /** 前台是否已被占用；阅读侧绘制回调入口据此判空返回。 */
    @Synchronized
    fun isOccupied(): Boolean = owner != null

    /** 当前占用属主；空闲返回 `null`。 */
    @Synchronized
    fun currentOwner(): String? = owner

    /**
     * 阅读侧是否应抑制本次绘制：前台被占时返回 true，回调空返回，不发起 GL / Canvas 调用。
     */
    @Synchronized
    fun shouldSuppressDraw(): Boolean = owner != null

    /** 订阅占用翻转通知。 */
    @Synchronized
    fun addListener(listener: Listener) {
        if (listener !in listeners) listeners += listener
    }

    /** 摘订监听器；重复摘除不报错。 */
    @Synchronized
    fun removeListener(listener: Listener) {
        listeners -= listener
    }

    /** 已订阅监听器数量；供测试断言切回后无残留回调 listener。 */
    @Synchronized
    fun listenerCount(): Int = listeners.size

    /** 清空占用与监听器；仅供测试隔离使用，生产生命周期路径不调用。 */
    @Synchronized
    fun clear() {
        owner = null
        listeners.clear()
    }

    /** 占用翻转通知；调用方持锁，清单快照遍历，避免回调期间增删导致并发修改。 */
    private fun notifyOccupancy(occupied: Boolean) {
        listeners.toList().forEach { it.onOccupancyChanged(occupied) }
    }
}
