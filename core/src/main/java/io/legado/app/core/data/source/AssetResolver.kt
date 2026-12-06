package io.legado.app.core.data.source

import io.legado.app.core.data.AssetContract
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * 解析结论分级：正常 / 清单未登记（降级可读）/ 字节漂移（降级记 issue）/ 文件缺失。
 *
 * 分级次序与 [AssetResolver.resolve] 判定顺序一一对应；新增分级必须同步补消费方降级口径。
 */
sealed interface ResolveStatus {

    /** 清单登记且字节数相符：可读且口径对版。 */
    object Healthy : ResolveStatus

    /** 清单无登记（或契约也未登记）：文件在场，降级但可读。 */
    object Unlisted : ResolveStatus

    /** 清单在登但字节数不符：可读，降级并向降级缓冲写一条 issue。 */
    object Drifted : ResolveStatus

    /** 文件不在场：无句柄，按契约 fallback 落空表 / 留空态。 */
    object Missing : ResolveStatus
}

/**
 * 一件已定位资产的读取句柄：包源 + 路径；流按需打开，不缓存全表。
 *
 * 大表调用方应走 [open] 流式读，不调 [text] 把整表拉进内存（P-16 / 2 核 3G 口径）。
 */
class AssetHandle internal constructor(
    private val source: AssetSource,
    val path: String,
) {
    /** 打开字节流；缺件返回 null。调用方负责关闭。 */
    fun open(): InputStream? = source.open(path)

    /** 在场字节数；缺件返回 -1。 */
    fun bytes(): Long = source.bytes(path)

    /** UTF-8 全文；缺件返回 null。仅小表 / 校验场景使用，大表禁调。 */
    val text: String?
        get() = runCatching {
            open()?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        }.getOrNull()
}

/**
 * 解析结果：句柄可空（Missing），降级原因与清单条目 / 契约一并带出，供「数据体检」页读。
 *
 * @param status 分级结论；[healthy] 仅 Healthy 为 true。
 * @param handle 读取句柄；Missing 为 null，其余分级在场可读。
 * @param manifest 清单条目；Unlisted 为 null。
 * @param contract 注册表契约；契约未登记为 null，不阻断读取，交上层准入闸复核。
 * @param degradeReason 降级原因文案；Healthy 为 null。
 */
data class ResolvedAsset(
    val path: String,
    val domain: DataDomain,
    val status: ResolveStatus,
    val handle: AssetHandle?,
    val manifest: ManifestEntry?,
    val contract: AssetContract?,
    val degradeReason: String?,
) {
    /** 仅清单登记且字节数相符才标 healthy；其余分级均为降级态。 */
    val healthy: Boolean get() = status == ResolveStatus.Healthy
}

/**
 * 资产解析入口：按域 + 资产名定位文件，过契约登记与清单核对，失败分级降级。
 *
 * 判定次序：路径空 → 返 null；文件不在场 → [ResolveStatus.Missing]（句柄 null）；
 * 清单无登记 → [ResolveStatus.Unlisted]（降级可读）；清单在登但字节数不符 →
 * [ResolveStatus.Drifted]（降级并写一条 issue 进 [DegradationLog]）；其余 → Healthy。
 * 契约未登记不阻断读取，只在结果里标 [ResolvedAsset.contract]=null。
 */
class AssetResolver(
    private val source: AssetSource,
    private val catalog: ManifestCatalog,
    private val degradationLog: DegradationLog = DegradationLog(),
) {

    /**
     * 按域 + 资产名解析一件资产；路径空白返回 null（不抛穿透）。
     * 三种降级（Unlisted / Drifted）均带可读句柄，Missing 句柄为 null。
     */
    fun resolve(domain: DataDomain, name: String): ResolvedAsset? {
        if (name.isBlank()) return null
        val contract = DataAssetRegistry.contractOf(domain, name)
        val entry = catalog.entryOf(name)

        if (!source.exists(name)) {
            val reason = "Missing: 文件不存在"
            degradationLog.record(name, reason)
            return ResolvedAsset(
                path = name,
                domain = domain,
                status = ResolveStatus.Missing,
                handle = null,
                manifest = entry,
                contract = contract,
                degradeReason = reason,
            )
        }

        val handle = AssetHandle(source, name)
        if (entry == null) {
            val reason = if (contract == null) {
                "契约与清单均未登记：降级但可读"
            } else {
                "清单无登记：降级但可读"
            }
            return ResolvedAsset(
                path = name,
                domain = domain,
                status = ResolveStatus.Unlisted,
                handle = handle,
                manifest = null,
                contract = contract,
                degradeReason = reason,
            )
        }

        val actual = source.bytes(name)
        if (actual != entry.bytes) {
            val reason = "字节数漂移：清单 ${entry.bytes} 字节，实测 $actual 字节"
            degradationLog.record(name, reason)
            return ResolvedAsset(
                path = name,
                domain = domain,
                status = ResolveStatus.Drifted,
                handle = handle,
                manifest = entry,
                contract = contract,
                degradeReason = reason,
            )
        }

        return ResolvedAsset(
            path = name,
            domain = domain,
            status = ResolveStatus.Healthy,
            handle = handle,
            manifest = entry,
            contract = contract,
            degradeReason = null,
        )
    }

    /** 降级记录快照：供「数据体检」页读最近 N 次降级；不写磁盘、不依赖日志框架。 */
    fun degradationSnapshot(): List<DegradationRecord> = degradationLog.snapshot()
}
