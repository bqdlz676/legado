package io.legado.app.ui.map.port

/**
 * FU-237 宇宙观登记端口（乙-3 宇宙观双向闭环 D17 接缝，纯 JVM、零平台依赖）。
 *
 * 为什么需要它：`ui/map/host/CosmosLinkHost`（FU-240）要在历法盘与天球之间双向定位宇宙观
 * 条目，但登记来源（内置名录 / 后续数据包）不可在宿主层写死。本端口把「按 id 查登记条目」
 * 抽象出去：生产实现接真实名录索引，测试接内存表；宿主只认本接口。
 *
 * 边界口径：
 * - 未知 id 返回 `null`，**不抛异常**、不造占位条目；调用方按 null 走未命中分支。
 * - 空串 / 纯空白 id 视为未命中，返回 `null`。
 * - 匹配为精确相等（区分大小写、不做去空白归一）；同名重复条目保留首条。
 */
interface CosmosRegistryPort {

    /**
     * 按 id 取宇宙观登记条目。
     *
     * @param id 登记主键；未知 / 空白返回 `null`
     * @return 命中条目；未命中为 `null`，调用方不得把 null 解释为「条目为空」
     */
    fun byId(id: String): CosmosEntry?
}

/**
 * 宇宙观登记条目（纯数据快照）。
 *
 * @param id 登记主键，端口内唯一
 * @param title 宇宙观名目（如 盖天说 / 浑天说 / 宣夜说）
 * @param era 所属时代 / 出处短句
 * @param summary 条目摘要，可直接上屏
 */
data class CosmosEntry(
    val id: String,
    val title: String,
    val era: String,
    val summary: String,
)

/**
 * 内存确定性假实现：条目清单建主键索引，重复 id 保留首条。
 *
 * 精确匹配：区分大小写；入参不去空白。未命中一律 `null`，不抛穿透。
 */
class InMemoryCosmosRegistryPort(
    entries: List<CosmosEntry> = emptyList(),
) : CosmosRegistryPort {

    private val index: Map<String, CosmosEntry> = buildMap {
        entries.forEach { entry ->
            if (!containsKey(entry.id)) put(entry.id, entry)
        }
    }

    override fun byId(id: String): CosmosEntry? {
        if (id.isBlank()) return null
        return index[id]
    }
}
