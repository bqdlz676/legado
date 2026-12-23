package io.legado.app.core.pack.wire

import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackSpec
import io.legado.app.core.pack.PackStore
import io.legado.app.core.pack.PackTier

/**
 * 一条归属引用：成员路径落在哪一片、该片档位。
 *
 * @param packId 片标识；[tier] 取清单登记档位，清单未登记时为 null。
 */
data class PackRef(
    val packId: String,
    val tier: PackTier?,
)

/**
 * 成员路径在场 / 可补下反查索引：由 [PackStore] 已装索引 + [PackManifest] 清单反推，供 O(1) 查询。
 *
 * 为什么独立成缝：装配期一次性把「路径 → 片」摊平成内存表，解析热路径不再遍历百级片记录；
 * 表只存归属与档位，不缓存任何业务字节，大表读取仍走源层流式句柄。
 *
 * 降级口径：已装索引未注入 / 不可读（`parseError` 非空）时，在场表一律按空处理（全当缺失），
 * 向 [DegradationLog] 记一条；清单侧反查不受影响——缺件仍能报出「哪一片可补下」，不崩、不空白。
 *
 * 同路径多片归属：两片都含同一成员时取档位更低（更早可用，P0 先于 P1 先于 P2 先于 P3）的那片，
 * 一条路径只留一条归属，不重复登记；档位相同按清单先后定，先登者胜。
 */
class PackPresenceIndex(
    store: PackStore?,
    manifest: PackManifest?,
    log: DegradationLog?,
) {
    private val storeRef: PackStore?
    private val manifestRef: PackManifest

    /** 清单反查表：路径 → 可补下归属（含已卸载片），供 Missing 结论带 `needsPack`。 */
    private val catalog: Map<String, PackRef>

    /** 在场表：路径 → 已装归属；降级态恒为空表。 */
    private var present: Map<String, PackRef> = emptyMap()

    /** 索引是否落降级态：true 表示在场查询一律按缺失处理。 */
    val degraded: Boolean

    /** 降级原因文案；可读态为 null。 */
    val degradedReason: String?

    init {
        storeRef = store
        manifestRef = manifest ?: PackManifest.empty("数据包清单未注入")
        catalog = buildCatalog(manifestRef.specs)

        when {
            store == null -> {
                degraded = true
                degradedReason = "已装片索引未注入：在场路径全按缺失处理"
                log?.record(INDEX_PATH, degradedReason)
            }
            else -> {
                // 触发惰性装载：索引不可读须在构造期落 parseError，否则降级态判不出来。
                store.installedIds()
                if (store.parseError != null) {
                    degraded = true
                    degradedReason = "已装片索引不可读：${store.parseError}；在场路径全按缺失处理"
                    log?.record(INDEX_PATH, degradedReason)
                } else {
                    degraded = false
                    degradedReason = null
                    present = buildPresent(store, manifestRef)
                }
            }
        }
    }

    /** 已装归属反查；未装 / 降级态返 null。O(1)。 */
    fun presentOwner(path: String): PackRef? = present[path]

    /** 清单归属反查（含已卸载 / 未选片）；清单未登记返 null。O(1)。 */
    fun catalogOwner(path: String): PackRef? = catalog[path]

    /** 在场表条目数；供测试断言同路径不重复登记。 */
    fun presentSize(): Int = present.size

    /**
     * 摘除一片的在场归属：卸载落库后调用，相关成员路径立刻从在场表消失，不留脏命中。
     *
     * 为什么重建而不是逐条删：另一片若也含该成员，摘除后归属应重新裁决；重建以 [PackStore]
     * 当前索引为准，口径与装配期一致。降级态无在场表可清，直接返回。
     */
    fun evictPack(packId: String) {
        if (degraded) return
        val store = storeRef ?: return
        present = buildPresent(store, manifestRef)
    }

    /** 摊平已装索引：成员路径 → 低档位已装片归属。 */
    private fun buildPresent(store: PackStore, manifest: PackManifest): Map<String, PackRef> {
        val tierByPack = manifest.specs.associateBy { it.packId }.mapValues { it.value.tier }
        val out = LinkedHashMap<String, PackRef>()
        for (packId in store.installedIds()) {
            val entry = store.entryOf(packId) ?: continue
            val ref = PackRef(packId, tierByPack[packId])
            for (member in entry.memberPaths) {
                val current = out[member]
                if (current == null || rank(ref) < rank(current)) out[member] = ref
            }
        }
        return out
    }

    /** 摊平清单：成员路径 → 低档位片归属；供缺件定位可补下的那一片。 */
    private fun buildCatalog(specs: List<PackSpec>): Map<String, PackRef> {
        val out = LinkedHashMap<String, PackRef>()
        for (spec in specs) {
            val ref = PackRef(spec.packId, spec.tier)
            for (member in spec.memberPaths) {
                val current = out[member]
                if (current == null || rank(ref) < rank(current)) out[member] = ref
            }
        }
        return out
    }

    /** 档位排名：序数越小越早可用；清单未登记档位排末位，避免未知片抢先裁决。 */
    private fun rank(ref: PackRef): Int {
        val tier = ref.tier ?: return Int.MAX_VALUE
        return PackTier.entries.indexOf(tier)
    }

    private companion object {
        /** 降级记录在日志缓冲里的归一路径：索引件本身不属任何业务成员路径。 */
        const val INDEX_PATH: String = "pack/installed-index"
    }
}
