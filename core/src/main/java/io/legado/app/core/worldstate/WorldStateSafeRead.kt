package io.legado.app.core.worldstate

/**
 * 世界状态安全读取件：对外部快照来源做「fail-safe 回落」包装。
 *
 * 〔为什么需要〕MAP-STATE-01 断言 kill switch「状态读取失败回落内置默认预设」：
 * 沙盘状态来源可能来自缓存、接线层或回放状态机，读取过程中一旦抛异常或返回空，
 * 渲染层、通行规则、知识卡片不能跟着崩溃或读到空白态；本件把所有失败收敛为
 * 一份可预期的 [WorldStateSnapshot.default()]，并把回落事实留在可观测标记上。
 *
 * 〔同源口径〕安全读取件只做读取与兜底，不另算一套状态；成功时原样返回来源实例
 * （同一份只读引用，不生成副本），回落时才用内置默认预设，保证冰面渲染与通行判定
 * 始终读同一份快照。
 *
 * 〔零依赖〕纯 Kotlin 标准库实现，不接 Android / 接线层，可在纯 JVM 下单测。
 *
 * @param load 快照来源 lambda；正常返回当前快照或 null；实现内部不做归一，归一归快照构造。
 */
class SafeWorldStateReader(
    private val load: () -> WorldStateSnapshot?,
) : WorldStateReader {

    /** 上一次读取是否走了回落预设；成功读取后清 false，失败置 true，供上层观测降级状态。 */
    var fellBack: Boolean = false
        private set

    /** 上一次回落原因（异常类型 + 消息，或返回 null 的说明）；成功读取后清 null。 */
    var lastReason: String? = null
        private set

    /**
     * 同源快照：成功时持有本次读取到的同一实例；失败（lambda 抛任何 [Throwable] 或返回 null）
     * 时回落 [WorldStateSnapshot.default()]，异常不外抛。
     *
     * 〔固定实例口径〕首次成功读取后，同一成功实例由本件持有；后续若再次读取成功，
     * 恢复为新读到的实例并清回落标记；失败期间仍返回默认预设，不污染缓存。
     */
    override val snapshot: WorldStateSnapshot
        get() {
            val produced: WorldStateSnapshot? = try {
                load()
            } catch (t: Throwable) {
                // 兜底吞掉一切异常（含 Error）：读取失败属于可恢复的边界，不让一次接线抖动掀翻渲染链。
                fellBack = true
                lastReason = "读取快照抛出异常: ${t.javaClass.simpleName}" +
                    (t.message?.let { ": $it" } ?: "")
                return WorldStateSnapshot.default()
            }
            if (produced == null) {
                // 来源给出空引用：按空数据口径回落默认预设，不把 null 传给渲染 / 通行规则。
                fellBack = true
                lastReason = "读取快照返回 null"
                return WorldStateSnapshot.default()
            }
            fellBack = false
            lastReason = null
            return produced
        }
}
