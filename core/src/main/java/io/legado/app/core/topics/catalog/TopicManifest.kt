package io.legado.app.core.topics.catalog

/**
 * 专题清单登记件：manifest.json 归一快照。
 *
 * 为什么只存清单口径、不回读业务件：目录层第一职责是「有哪些专题、各自登记了哪些件、
 * 声明规模多大」；条目级节点 / 站点归 [TopicTimeline] / [TopicRoute]，统计对账归
 * [TopicStats]。清单字段缺失一律给保守默认，不填推测值。
 */
data class TopicManifest(
    /** 专题标识：manifest 的 `topic` 字段；缺考时目录层判清单畸形，不落空 id。 */
    val id: String,
    /** 展示标题：清单无独立标题槽时回退用 [id]，上层可再做词典映射。 */
    val title: String,
    /** 清单 schema 版本；缺考记 0，供上层按版本分支解析。 */
    val schemaVersion: Int,
    /** 清单登记的件清单（相对路径 / 行数 / 字节数 / 摘要）。 */
    val files: List<ManifestFile>,
    /** 清单声明的节点规模（counts 下 nodes / events / entries / years 顺序取首个非空）。 */
    val declaredNodes: Int,
    /** 清单登记的未解条数：counts.unresolved 优先，否则汇总 unresolved 件行数。 */
    val unresolvedCount: Int,
    /** 是否含未解：未解条数 > 0。 */
    val hasUnresolved: Boolean,
)

/** 清单 files 段一条登记。 */
data class ManifestFile(
    val relPath: String,
    val rows: Int,
    val bytes: Long,
    val sha256: String?,
)

object TopicManifestResolver {

    /** counts 段里「节点规模」候选键，按业务包实际出现口径依次回退。 */
    private val NODE_COUNT_KEYS = listOf("nodes", "events", "entries", "years")

    /**
     * 从清单根对象归一；`topic` 标识缺失返 null（调用层据此把该专题标降级，不抛）。
     */
    fun from(root: Map<String, Any?>): TopicManifest? {
        val id = TopicJson.str(root["topic"])?.takeIf { it.isNotEmpty() } ?: return null
        val counts = TopicJson.obj(root["counts"])

        val files = TopicJson.arr(root["files"]).mapNotNull { item ->
            val obj = TopicJson.obj(item)
            val path = TopicJson.str(obj["path"]) ?: return@mapNotNull null
            ManifestFile(
                relPath = path,
                rows = TopicJson.num(obj["rows"])?.toInt() ?: 0,
                bytes = TopicJson.num(obj["bytes"])?.toLong() ?: 0L,
                sha256 = TopicJson.str(obj["sha256"]),
            )
        }

        val declaredNodes = NODE_COUNT_KEYS.firstNotNullOfOrNull { key ->
            TopicJson.num(counts[key])?.toInt()
        } ?: 0

        val unresolvedFromCount = TopicJson.num(counts["unresolved"])?.toInt()
        val unresolvedFromFiles = files
            .filter { it.relPath.contains("unresolved", ignoreCase = true) }
            .sumOf { it.rows }
        val unresolved = unresolvedFromCount ?: unresolvedFromFiles

        return TopicManifest(
            id = id,
            title = TopicJson.str(root["title"])?.takeIf { it.isNotEmpty() } ?: id,
            schemaVersion = TopicJson.num(root["schemaVersion"])?.toInt() ?: 0,
            files = files,
            declaredNodes = declaredNodes,
            unresolvedCount = unresolved,
            hasUnresolved = unresolved > 0,
        )
    }
}
