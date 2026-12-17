package io.legado.app.help.place

import io.legado.app.help.artifact.store.PlaceEntry
import io.legado.app.help.artifact.store.PlaceStore
import io.legado.app.help.data.DataAssets
import io.legado.app.help.data.OfflinePlaceholder
import io.legado.app.help.data.OnDemandResources

/**
 * 世界地名批量入库装配口（审计缺口 18-5）。
 *
 * 分层：纯函数解析/索引在 [WorldPlacesTsv] / [WorldPlacesIndex]；本件是资产读取薄壳 + 灌入缝。
 * 经 [DataAssets]（包优先 → 内置回落）读 TSV，缺件 / 解析异常 runCatching 兜住落空索引，不阻启动；
 * 解析结果经 [PlaceDict.register] 进 D3 两表，下游 ChronoPlaces → PlaceProvider 气泡链首查即可命中。
 *
 * 今址参考层口径：[PlaceEntity.refLayer] = true，渠道 REFERENCE，三源闸强制 LOW，永不进默认命中、
 * 只进候选列表；TSV 自带 confidence 仅记在 [WorldPlace] 上，不覆盖参考层隔离闸。
 * 年代：epoch 空 → 1912..2026；可解析单年（阿拉伯数字或「前+数字」）落同年区间；失败回落现代区间。
 */
object WorldPlacesLoader {

    @Volatile
    private var index: WorldPlacesIndex? = null

    @Volatile
    private var loaded = false

    /** 最近一次装载命中的离线占位口径；null = 数据就位或清单未登记。供数据馆 / 提示层判降级。 */
    @Volatile
    private var lastPlaceholder: OfflinePlaceholder? = null

    /** 启动预载入口（BubbleResolver.preload 调用）；幂等，缺件/异常落空索引不崩。 */
    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                val text = DataAssets.readText(WorldPlacesTsv.ASSET_PATH)
                // 21-7 接线：缺件先查按需大资源清单，记下离线占位口径；旧兜底（空序列 → 空索引）保留不删。
                lastPlaceholder = if (text == null) {
                    OnDemandResources.placeholderForEntry(WorldPlacesTsv.ASSET_PATH)
                } else {
                    null
                }
                registerPlaces(WorldPlacesTsv.parse(text?.lineSequence() ?: emptySequence()).places)
            }
            loaded = true
        }
    }

    /** 最近一次装载命中的离线占位口径；未命中清单或数据就位返 null。只读口，不外写。 */
    fun placeholder(): OfflinePlaceholder? = lastPlaceholder

    /** 纯 JVM 灌入缝（单测/后台回填直喂解析结果）：建索引并注册进 D3 目录。 */
    fun registerPlaces(places: List<WorldPlace>): WorldPlacesIndex {
        val idx = WorldPlacesIndex(places)
        index = idx
        if (places.isNotEmpty()) PlaceDict.register(toEntities(places), emptyList())
        return idx
    }

    /** 当前内存索引；未载入或空表返回 null。 */
    fun index(): WorldPlacesIndex? = index

    /**
     * D16 城池标签分域读取口：世界地名索引的 [PlaceStore] 单例（21-3）。
     * 阅读/地图双引擎拿到的是同一个实例（`===` 恒等），不各 new、不各存一份 place 缓存；未载入返空列表，不抛。
     */
    fun store(): PlaceStore = sharedStore

    // ---- WorldPlace → D3 PlaceEntity ----

    private fun toEntities(places: List<WorldPlace>): List<PlaceEntity> =
        places.mapIndexed { i, p ->
            val canonical = p.nameZh.ifBlank { p.name }
            val alias = if (p.nameZh.isNotBlank() && p.nameZh != p.name) p.name else null
            val (fromYear, toYear) = epochSpan(p.epoch)
            PlaceEntity(
                placeId = "WP%06d".format(i + 1),
                kind = PlaceKind.POINT,
                canonicalName = canonical,
                fromYear = fromYear,
                toYear = toYear,
                tier = PlaceTier.T2_ATLAS,
                channels = setOf(PlaceChannel.REFERENCE),
                source = PlaceSource.ModernReference(p.source.ifBlank { WorldPlacesTsv.ASSET_PATH }),
                adminLevel = p.kind.ifBlank { "现代城邑" },
                lng = p.lon,
                lat = p.lat,
                note = "世界地名批量入库（${p.source.ifBlank { "未标来源" }}）",
                aliases = listOfNotNull(alias),
                refLayer = true,
            )
        }

    private fun epochSpan(epoch: String): Pair<Int, Int> {
        val year = epochYear(epoch) ?: return 1912 to 2026
        return year to year
    }

    private fun epochYear(epoch: String): Int? {
        val trimmed = epoch.trim()
        if (trimmed.isEmpty()) return null
        val negative = trimmed.startsWith("前")
        val digits = if (negative) trimmed.substring(1) else trimmed
        val value = digits.toIntOrNull() ?: return null
        return if (negative) -value else value
    }

    /**
     * [PlaceStore] 唯一实例（21-3）：转发到世界地名索引，字段对齐 D16 条目契约。
     * 查询时读当前 [index]（不在构造时抓快照）——早于 [ensureLoaded] 取到的手柄，预载后同样能查到。
     */
    private val sharedStore: PlaceStore = object : PlaceStore {
        override fun queryByName(name: String): List<PlaceEntry> {
            val hits = index?.find(name).orEmpty()
            return hits.map { p ->
                PlaceEntry(
                    id = "WP:${p.name}|${p.lon}|${p.lat}",
                    name = p.nameZh.ifBlank { p.name },
                    longitude = p.lon,
                    latitude = p.lat,
                    source = p.source.ifBlank { WorldPlacesTsv.ASSET_PATH },
                )
            }
        }
    }
}
