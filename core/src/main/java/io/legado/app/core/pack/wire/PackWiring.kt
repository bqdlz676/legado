package io.legado.app.core.pack.wire

import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.pack.PackDiskPort
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackStore

/**
 * 装配产物：解析器 + 在场索引 + 卸载钩子，三处共享同一套索引与日志。
 *
 * 为什么一并带出：卸载链路必须拿到索引引用才能在摘片后清在场归属；只返解析器会让钩子无处挂载。
 *
 * 委托关系（两套解析不双记日志）：[resolver]（[PackAssetResolver]）是对外主解析器，
 * 包优先 / 内置回落，Missing 额外带 needsPack 与档位标注；[coreResolver]（core
 * [AssetResolver]）是被委托的底层解析器，清单对账四级分级，降级 issue 只由它写进
 * 那一套共享日志，外层包装件不重复记日志。体检层直接取 [coreResolver] 做全域探测，
 * 与读取链同源、同目录、同日志。
 */
data class PackWired(
    val resolver: PackAssetResolver,
    val index: PackPresenceIndex,
    val hooks: PackRemovalHooks,
    /** 底层 core 解析器：清单对账分级入口；被 [resolver] 委托，不另起源 / 日志。 */
    val coreResolver: AssetResolver,
    /** `data_manifest.json` 载入的清单目录；体检 / 数据馆对账读它，缺清单落空目录。 */
    val catalog: ManifestCatalog,
)

/**
 * 装配入口：把已装片索引 / 清单 / 内置源 / 降级日志接成一个 [PackAssetResolver]。
 *
 * 依赖缺失口径：任一依赖为 null 时给可用的最小实现（只读内置，其余全落缺失），而不是抛异常；
 * 磁盘口缺省时包内层读不到正式目录，等同未装片，内置源照常回落。清单 / 日志缺省各用空占位，
 * 保证启动链不因注入不全而崩在装配段。
 */
object PackWiring {

    /** 主入口：只取解析器；需要挂卸载钩子时走 [buildWired]。 */
    fun build(
        store: PackStore?,
        manifest: PackManifest?,
        builtinSource: AssetSource?,
        log: DegradationLog?,
        disk: PackDiskPort? = null,
    ): PackAssetResolver = buildWired(store, manifest, builtinSource, log, disk).resolver

    /** 全量装配：返解析器 / 索引 / 钩子 / 底层解析器 / 清单目录，供启动链持有索引与卸载入口。 */
    fun buildWired(
        store: PackStore?,
        manifest: PackManifest?,
        builtinSource: AssetSource?,
        log: DegradationLog?,
        disk: PackDiskPort? = null,
    ): PackWired {
        val safeLog = log ?: DegradationLog()
        val safeManifest = manifest ?: PackManifest.empty("数据包清单未注入")
        val index = PackPresenceIndex(store, safeManifest, safeLog)
        val source = PackAssetSource(disk, index, builtinSource ?: AbsentAssetSource)
        val catalog = ManifestCatalog.load(source)
        val resolver = AssetResolver(source, catalog, safeLog)
        return PackWired(
            resolver = PackAssetResolver(resolver, index),
            index = index,
            hooks = PackRemovalHooks(store, index),
            coreResolver = resolver,
            catalog = catalog,
        )
    }
}

/** 全缺占位源：所有查询落空，供内置源未注入时兜底，不崩装配链。 */
private object AbsentAssetSource : AssetSource {
    override fun open(path: String) = null
    override fun exists(path: String) = false
    override fun bytes(path: String) = -1L
}
