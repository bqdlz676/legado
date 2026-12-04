package io.legado.app.core.topics.catalog

/**
 * 专题数据源抽象：读文本与列举专题目录都由上层注入，内核不碰 AssetManager / 磁盘 / 网络。
 *
 * 为什么两个口子分开：读件按相对路径取文本（测试用内存 Map 顶替），列举目录给专题
 * 子目录名清单；注入后同一份目录内核既能跑在 assets 上，也能跑在临时语料包上。
 */
interface TopicSource {

    /** 按相对路径读文本；缺件返 null（区别于「文件存在但内容畸形」，后者由解析层标降级）。 */
    fun readText(relPath: String): String?

    /** 列举 topics 根下的专题子目录名（仅目录名，不含 manifest 文件名）。 */
    fun listTopicDirs(): List<String>
}

/** 目录里的一个专题条目：清单解析成功带 [manifest]；坏件只在本条标 [degraded]。 */
data class TopicCatalogEntry(
    /** 专题子目录名；与清单 id 可能不同名，查询两路都留。 */
    val dir: String,
    val manifest: TopicManifest?,
    /** 清单缺失 / 畸形 / 缺标识时为 true；不影响兄弟专题装配。 */
    val degraded: Boolean,
    /** 降级原因，供体检页回源；正常条目为 null。 */
    val reason: String?,
) {
    /** 专题标识：清单在取清单 id，否则回退目录名。 */
    val id: String get() = manifest?.id ?: dir
}

/**
 * 专题目录：扫 `topics/` 下各专题 manifest 汇总成表。
 *
 * 降级口径：单个专题清单缺件 / 畸形 / 缺标识，只把该条目标 [TopicCatalogEntry.degraded]
 * 并记 [TopicCatalogEntry.reason]；其余专题照常入表。目录层不回读业务内容件，业务件
 * 好坏由 [TopicTimeline] / [TopicRoute] 装载时各自留痕。
 */
class TopicCatalog private constructor(
    val entries: List<TopicCatalogEntry>,
) {
    private val byId: Map<String, TopicCatalogEntry> = entries.associateBy { it.id }

    /** 按专题标识取条目；未登记返 null。 */
    fun topic(id: String): TopicCatalogEntry? = byId[id]

    /** 降级条目快照；清单在登的正常条目不混入。 */
    fun degraded(): List<TopicCatalogEntry> = entries.filter { it.degraded }

    /** 目录专题总数。 */
    fun size(): Int = entries.size

    companion object {

        /** 清单文件名口径：`topic_<dir>_manifest.json`，与数据脚本生成约定一致。 */
        fun manifestRelPath(dir: String): String = "$dir/topic_${dir}_manifest.json"

        /**
         * 装配入口：逐目录读清单并归一；列举为空返空目录，不抛穿透。
         *
         * @param source 注入的读件 / 列举接口
         */
        fun load(source: TopicSource): TopicCatalog {
            val entries = source.listTopicDirs()
                .distinct()
                .sorted()
                .map { dir -> loadDir(dir, source) }
            return TopicCatalog(entries)
        }

        /** 装配单个目录：缺件 / 畸形 / 缺标识三路降级，原因分别可回源。 */
        private fun loadDir(dir: String, source: TopicSource): TopicCatalogEntry {
            val rel = manifestRelPath(dir)
            val text = runCatching { source.readText(rel) }.getOrNull()
                ?: return TopicCatalogEntry(dir, null, degraded = true, reason = "清单缺件：$rel")

            when (val outcome = TopicJson.parse(text)) {
                is JsonOutcome.Malformed ->
                    return TopicCatalogEntry(
                        dir, null, degraded = true,
                        reason = "清单 JSON 畸形 @${outcome.offset}：${outcome.reason}",
                    )
                is JsonOutcome.Ok -> {
                    val root = TopicJson.obj(outcome.value)
                    val manifest = TopicManifestResolver.from(root)
                        ?: return TopicCatalogEntry(
                            dir, null, degraded = true,
                            reason = "清单缺 topic 标识：$rel",
                        )
                    return TopicCatalogEntry(dir, manifest, degraded = false, reason = null)
                }
            }
        }
    }
}
