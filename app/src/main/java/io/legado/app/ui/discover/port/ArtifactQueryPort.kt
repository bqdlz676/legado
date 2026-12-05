package io.legado.app.ui.discover.port

/**
 * FU-129 器物（名物）注册查询端口。
 *
 * 〔职责〕发现页 / 设置入口按 id 或正名回查已登记器物条目；端口把查询编排与注册库解耦，
 * 生产实现接真实注册表，测试实现接内存快照，两者可在不改编排逻辑的前提下互换。
 *
 * 〔边界口径〕未登记 id → [byId] 返回 `null`；未命中正名 → [byName] 返回空表；
 * 不抛异常穿透、不造占位条目、不拿近似名 / 别名冒充命中。
 *
 * 〔分工〕本件为发现页挂接用轻量查询口，字段收敛 id / 正名 / 类别三元组；条目详情五块装配归
 * `help/artifact` 既有件，本件不复述其字段，也不回查详情载体。
 */
interface ArtifactQueryPort {

    /**
     * 按条目主键回查。
     *
     * @param id 注册主键；未登记返回 `null`，不抛。
     */
    fun byId(id: String): ArtifactEntry?

    /**
     * 按正名精确回查同名条目。
     *
     * @param name 正名 / 本名；未命中返回空表（表内不含 `null` 元素），不抛。
     */
    fun byName(name: String): List<ArtifactEntry>
}

/**
 * 器物条目最小载体（发现页 / 设置入口回链用）。
 *
 * @param id 注册主键；稳定不随展示序变化。
 * @param name 正名 / 本名；别名不在此字段。
 * @param kind 器物类别 wire 名（人物 / 草木 / 鸟兽 / 器物 / 星宿 …）。
 */
data class ArtifactEntry(
    val id: String,
    val name: String,
    val kind: String,
)

/**
 * 内存注册查询实现：注入条目快照，按 id 主键 / 正名精确匹配。
 *
 * 匹配口径：id 全等；正名全等（区分大小写，不做子串 / 繁简 / 拼音放宽，归一与扩词归检索内核片）。
 * 同名多条全部回传，次序按注入顺序（确定性）；快照只读持有，查询不写回、不改写入库清单。
 *
 * @param entries 条目原料快照；同 id 重复时索引保留末条，登记方需保证主键唯一。
 */
class InMemoryArtifactQueryPort(
    entries: List<ArtifactEntry>,
) : ArtifactQueryPort {

    private val byIdIndex: Map<String, ArtifactEntry> = entries.associateBy { it.id }

    private val byNameIndex: Map<String, List<ArtifactEntry>> =
        entries.groupBy { it.name }

    override fun byId(id: String): ArtifactEntry? = byIdIndex[id]

    override fun byName(name: String): List<ArtifactEntry> =
        byNameIndex[name].orEmpty()
}
