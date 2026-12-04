package io.legado.app.core.pack.wire

import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.ResolveStatus
import io.legado.app.core.data.source.ResolvedAsset
import io.legado.app.core.pack.PackTier

/**
 * 包内解析结论：四级分级沿用 [ResolvedAsset]，Missing 额外带可补下片与档位。
 *
 * @param delegate 底层解析结论；分级 / 句柄 / 清单条目 / 契约全部由它带出。
 * @param needsPack Missing 时可补下的片标识；非缺失或清单未登记为 null。
 * @param packTier 命中归属档位：在场取已装片档位，缺失取清单登记档位；均无登记为 null。
 */
data class PackResolvedAsset(
    val delegate: ResolvedAsset,
    val needsPack: String?,
    val packTier: PackTier?,
) {
    val path: String get() = delegate.path
    val status: ResolveStatus get() = delegate.status
    val healthy: Boolean get() = delegate.healthy
    val handle get() = delegate.handle
    val manifest get() = delegate.manifest
    val contract get() = delegate.contract
    val degradeReason: String? get() = delegate.degradeReason
}

/**
 * 包内解析器：在 [AssetResolver] 之上加一层「包内归属」标注，输出仍是四级
 * Healthy / Unlisted / Drifted / Missing；Missing 结论额外带 `needsPack` 与 `packTier`，
 * 供上层出「缺这一片 + 一键补下」入口，不空白、不崩溃。
 *
 * 判定次序不动：字节在场 / 清单核对 / 漂移口径全部归底层 Resolver；本件只在结论上补归属标注，
 * 不重复记降级日志（底层 Missing / Drifted 已各记一条）。
 */
class PackAssetResolver(
    private val resolver: AssetResolver,
    private val index: PackPresenceIndex,
) {

    /** 按域 + 资产名解析；底层返 null（路径空白）时同样返 null，不抛穿透。 */
    fun resolve(domain: DataDomain, name: String): PackResolvedAsset? {
        val inner = resolver.resolve(domain, name) ?: return null
        return if (inner.status == ResolveStatus.Missing) {
            val ref = index.catalogOwner(name)
            PackResolvedAsset(inner, needsPack = ref?.packId, packTier = ref?.tier)
        } else {
            val ref = index.presentOwner(name)
            PackResolvedAsset(inner, needsPack = null, packTier = ref?.tier)
        }
    }

    /** 降级记录快照透传：供数据体检页读最近一批降级。 */
    fun degradationSnapshot() = resolver.degradationSnapshot()
}
