package io.legado.app.core.data.source

import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import java.nio.charset.StandardCharsets

/**
 * 只读适配器：把清单条目按域枚举摊平，供数据体检层逐件核对。
 *
 * 为什么同包加适配器：[ManifestCatalog] 只暴露路径反查、字节核对与域汇总，不暴露条目
 * 列表；体检要逐件走 resolver，必须先拿到「域 → 路径」候选。本件只读清单 JSON，不改既有
 * 目录件，也不复制解析器（复用同包 internal [ManifestJson]，口径与清单载入一致）。
 * 清单缺失 / 畸形 JSON 一律返空表，不抛异常穿透（C3 缺数据不崩口径）。
 */
object ManifestIndex {

    /**
     * 清单条目按归一化后的域枚举分组。
     *
     * 清单域原文经 [DataAssetRegistry.knownDomain] 归一化；归不进枚举的清单域
     * （如 legacy 平摊域）不在本件臆造归属，跳过即可，交契约层后续补登记。
     */
    fun entriesByDomain(source: AssetSource): Map<DataDomain, List<ManifestEntry>> {
        val text = runCatching {
            source.open(ManifestCatalog.MANIFEST_PATH)?.use {
                it.readBytes().toString(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return emptyMap()
        val root = ManifestJson.obj(ManifestJson.parse(text))
        if (root.isEmpty()) return emptyMap()

        val out = LinkedHashMap<DataDomain, MutableList<ManifestEntry>>()
        for (raw in ManifestJson.arr(root["entries"])) {
            val obj = ManifestJson.obj(raw)
            val path = ManifestJson.str(obj["path"]) ?: continue
            val domainRaw = ManifestJson.str(obj["domain"]) ?: continue
            val domain = DataAssetRegistry.knownDomain(domainRaw) ?: continue
            val entry = ManifestEntry(
                path = path,
                domain = domainRaw,
                rows = ManifestJson.num(obj["rows"])?.toInt() ?: 0,
                bytes = ManifestJson.num(obj["bytes"])?.toLong() ?: 0L,
                sha256 = ManifestJson.str(obj["sha256"]),
                generator = ManifestJson.str(obj["generator"]),
                snapshot = ManifestJson.str(obj["snapshot"]),
            )
            out.getOrPut(domain) { mutableListOf() }.add(entry)
        }
        return out
    }
}
