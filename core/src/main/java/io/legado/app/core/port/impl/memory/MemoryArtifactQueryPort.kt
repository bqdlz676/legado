package io.legado.app.core.port.impl.memory

import io.legado.app.core.port.ArtifactHit
import io.legado.app.core.port.ArtifactQueryPort
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult

/**
 * 名物查询端口的内存实现（memory 档）：按关键字登记 canned 命中清单，带容量上限与最旧淘汰。
 *
 * 与端口文件内既有 [io.legado.app.core.port.InMemoryArtifactQueryPort] 的分工：既有件面向
 * 「条目原料快照 → 关键字 / 类目 / 章范围过滤」，无容量概念；本件面向「关键字 → 预置结论」
 * 的缓存式登记，受 [MemoryCapacity] 收口上限、FIFO 淘汰最旧、可整体清空。参数合法性校验
 * 归 guard 档，本件不重复做拒绝分支。
 *
 * 边界口径：纯内存 [HashMap]，不碰文件 IO / 系统时钟 / 随机数；未登记关键字落
 * [ArtifactQueryResult.NoHit]，不返回 `null`；命中清单对外回防御性副本，外部改写不污染登记表。
 *
 * @param capacity 登记条目上限；<1 由 [MemoryCapacity] 钳为 1。
 * @param ready 数据源就绪标志；`false` 时查询一律落 [ArtifactQueryResult.Unavailable]。
 */
class MemoryArtifactQueryPort(
    private val capacity: Int = DEFAULT_CAPACITY,
    private val ready: Boolean = true,
) : ArtifactQueryPort {

    /** 关键字（trim 后）→ 预置命中清单；值为不可变副本。 */
    private val hitsByKeyword = HashMap<String, List<ArtifactHit>>()

    /** 容量闸：登记次序与淘汰裁决。 */
    private val tracker = MemoryCapacity<String>(capacity)

    /** 数据源就绪：构造标志为真且登记表非空。 */
    override fun isDataSourceReady(): Boolean = ready && hitsByKeyword.isNotEmpty()

    /**
     * 执行一次查询：按 trim 后的关键字查表；命中回 [ArtifactQueryResult.Found]，未登记落
     * [ArtifactQueryResult.NoHit]；未就绪落 [ArtifactQueryResult.Unavailable]。
     */
    override fun query(request: ArtifactQueryRequest): ArtifactQueryResult {
        if (!ready) {
            return ArtifactQueryResult.Unavailable("memory: 名物数据源标志为未就绪")
        }
        val key = request.keyword.trim()
        val hits = hitsByKeyword[key] ?: return ArtifactQueryResult.NoHit(
            query = request,
            reason = "memory: 无关键字「$key」的预置命中清单",
        )
        return ArtifactQueryResult.Found(hits.toList())
    }

    /**
     * 登记一条关键字 → 命中清单；重复登记刷新为最新。
     *
     * 越过容量上限时淘汰最旧关键字及其清单；入参清单做防御性副本后持有。
     *
     * @return 本次被淘汰的关键字；未淘汰返回 `null`。
     */
    fun register(keyword: String, hits: List<ArtifactHit>): String? {
        val key = keyword.trim()
        hitsByKeyword[key] = hits.toList()
        val evicted = tracker.insert(key)
        if (evicted != null && evicted != key) {
            hitsByKeyword.remove(evicted)
        }
        return evicted
    }

    /** 当前登记条目数。 */
    fun size(): Int = hitsByKeyword.size

    /** 清空登记表与容量次序；清空后查询一律无命中。 */
    fun clear() {
        hitsByKeyword.clear()
        tracker.clear()
    }

    private companion object {
        /** 默认登记上限：内存档占位用，超出由调用方显式传容量。 */
        const val DEFAULT_CAPACITY: Int = 16
    }
}
