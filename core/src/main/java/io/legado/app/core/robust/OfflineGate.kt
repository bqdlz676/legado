package io.legado.app.core.robust

/**
 * 断网闸（N-005）。
 *
 * 为什么要有它：没网时界面要么空白要么转圈，用户以为卡死；其实上一次成功的数据还在手里，
 * 只是需要明确告诉用户「这是旧图，不是新图」。这个类只干一件事：记住最后一次成功快照，断网时把它交出来并标注新鲜度。
 *
 * 适用条件：任何「有网才更新、没网就停在那」的展示面（书架、发现页、名物详情、沙盘数据）。
 * 不适用：一次性的下单/支付类动作 —— 那些必须硬失败，不能拿旧快照糊过去。
 *
 * 纯 JVM，不持线程、不起定时器、不引 Android：时钟由外部注入，单测可给定任意时刻。
 */
class OfflineGate<T>(
    /** 快照过期阈值（毫秒）。超过它仍然可用，但会被标成 [OfflineResolution.Stale]，界面须明示"离线旧图"。 */
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    /** 时钟注入：生产传 System::currentTimeMillis，单测传真值，避免测试依赖真实时间。 */
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private var snapshot: T? = null
    private var snapshotAt: Long = 0L

    /** 记一次成功：只有成功才覆盖，失败绝不清空旧快照（清空等于把用户已有内容抢走）。 */
    fun onSuccess(value: T) {
        snapshot = value
        snapshotAt = clock()
    }

    /** 快照是否还在手里（不判断新鲜度）。 */
    fun hasSnapshot(): Boolean = snapshot != null

    /** 主动丢弃快照：仅在数据归属变了（换书、换账号）时调用，避免串档。 */
    fun clear() {
        snapshot = null
        snapshotAt = 0L
    }

    /**
     * 按当前在线状态给出结论。
     *
     * 幂等：同一时刻重复调用结果一致，不推进任何内部计数 —— 因为界面重组会反复调它，
     * 一旦带副作用就会出现「刷新一次掉一档」的诡异表现。
     *
     * @param online 当前是否在线（由宿主传入，本类不自己探测网络）
     */
    fun resolve(online: Boolean): OfflineResolution<T> {
        val value = snapshot
        // 在线时一律等新数据：在线还用旧图会让用户以为数据没更新，这是最隐蔽的错
        if (online) return OfflineResolution.Awaiting
        if (value == null) return OfflineResolution.Empty
        val age = (clock() - snapshotAt).coerceAtLeast(0L)
        return if (age <= ttlMillis) {
            OfflineResolution.Cached(value, age)
        } else {
            OfflineResolution.Stale(value, age)
        }
    }

    companion object {
        /** 6 小时：一天内多次开合 App 都能看到内容，又不会把上周的沙盘当成今天的。 */
        const val DEFAULT_TTL_MILLIS: Long = 6L * 60L * 60L * 1000L
    }
}

/**
 * 断网闸的输出。四种情形各有名字，宿主必须写全分支，
 * 不能靠 if (data != null) 一把梭 —— 那正是空白态的来源。
 */
sealed class OfflineResolution<out T> {

    /** 在线且还没有数据：正常加载中，给骨架屏。 */
    data object Awaiting : OfflineResolution<Nothing>()

    /** 断网且从未成功过，或在线但没有可展示内容：给空态文案。 */
    data object Empty : OfflineResolution<Nothing>()

    /** 断网但有新鲜快照（age ≤ ttl）：正常展示，可加"离线"小标。 */
    data class Cached<T>(val value: T, val ageMillis: Long) : OfflineResolution<T>()

    /** 断网且快照已过期：仍然展示（用户手里得有东西看），但必须明示"离线旧图 + 最后更新时间"。 */
    data class Stale<T>(val value: T, val ageMillis: Long) : OfflineResolution<T>()
}
