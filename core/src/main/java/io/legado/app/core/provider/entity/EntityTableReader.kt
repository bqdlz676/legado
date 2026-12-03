package io.legado.app.core.provider.entity

import io.legado.app.core.data.parse.TsvTable
import io.legado.app.core.data.parse.TsvTableParser
import java.util.concurrent.ConcurrentHashMap

/**
 * 名物文本供给接缝：按类别取 UTF-8 解码后文本；缺件返回 `null`，不抛异常穿透。
 *
 * 为什么单独成缝：core 读取层不直接读盘 / 不联网；生产装配接数据包供给，测试装配
 * 接内联样本，两条路径共用同一套解析与降级口径。
 */
fun interface EntityTextSource {
    /** 取某类别的表文本；文件缺失 / 未注入返回 null。 */
    fun load(category: EntityCategory): String?
}

/**
 * 名物条目 DTO：纯数据，不携带平台类型；[alias] 缺考为 null，[gloss] 缺考为 null。
 */
data class EntityEntry(
    /** 所属类别；重名跨类时由本字段消歧。 */
    val category: EntityCategory,
    /** 正名（必填列；空名行进坏行清单，不进条目表）。 */
    val name: String,
    /** 别名 / 异写；空单元格落 null。 */
    val alias: String?,
    /** 释义；旧表落 `gloss` 列，草木表落 `note` 列，两列皆空为 null。 */
    val gloss: String?,
)

/**
 * 名物表按类别懒加载读取器（纯 JVM、确定性、零平台依赖）。
 *
 * 职责边界：
 *  - 只解析 `name / alias / gloss(note)` 三列；坐标 / 年代 / 出处等列归对应归属层，
 *    本层不抽取、不外溢（F-09 边界：山川坐标归 D16，城邑归 PlaceStore）。
 *  - 按类别缓存：首次访问某类别才解析其文本，之后命中缓存；重表不必首屏全量入内存（P-16）。
 *
 * 降级口径（C3：缺数据不许空白态或崩溃）：
 *  - 供给返回 null（缺文件）→ [available] 为 false、[entries] 为空集合、[count] 为 0；
 *  - 空文件 / 只有表头 → 空集合，`available=true`（件在场但无数据行）；
 *  - 列数不符行进 [TsvTable] 坏行清单，不影响其余行；空单元格落 null，不返空串冒充。
 */
class EntityTableReader(
    private val source: EntityTextSource,
) {
    /** 类别 → 已解析快照；并发首次访问由 ConcurrentHashMap 收口，重复解析结果等价覆盖。 */
    private val cache = ConcurrentHashMap<EntityCategory, Cached>()

    /** 一份已解析快照：件是否在场 + 有效条目清单。 */
    private data class Cached(val present: Boolean, val entries: List<EntityEntry>)

    /** 类别清单（枚举全量；与是否在场无关）。 */
    fun categories(): List<EntityCategory> = EntityCategory.entries

    /** 该类别资产是否在场：供给取到非空文本即在场；缺件返回 false，不抛异常。 */
    fun available(category: EntityCategory): Boolean = ensure(category).present

    /** 该类别条目清单；缺件 / 空表返回不可变空集合。 */
    fun entries(category: EntityCategory): List<EntityEntry> = ensure(category).entries

    /** 该类别条目数；供首屏只出类别名与条目数（P-16）。 */
    fun count(category: EntityCategory): Int = entries(category).size

    /** 取缓存快照；未解析则当场解析并落缓存。 */
    private fun ensure(category: EntityCategory): Cached =
        cache.getOrPut(category) { parse(category) }

    /** 解析单件表：文本缺失落空快照；其余交 [TsvTable] 按表头名取值。 */
    private fun parse(category: EntityCategory): Cached {
        val text = source.load(category) ?: return Cached(present = false, entries = emptyList())
        val table = TsvTableParser.parse(text)
        val out = table.rows.mapNotNull { row ->
            val name = row["name"]?.takeIf { it?.isNotBlank() ?: false } ?: return@mapNotNull null
            val alias = row["alias"]?.takeIf { it?.isNotBlank() ?: false }
            val gloss = row["gloss"]?.takeIf { it?.isNotBlank() ?: false }
                ?: row["note"]?.takeIf { it?.isNotBlank() ?: false }
            EntityEntry(category = category, name = name, alias = alias, gloss = gloss)
        }
        return Cached(present = true, entries = out)
    }

    companion object {
        /** 文本装配口径：按类别给文本映射；缺键视为缺件。测试 / 轻量装配用。 */
        fun fromMap(byCategory: Map<EntityCategory, String?>): EntityTableReader =
            EntityTableReader(EntityTextSource { byCategory[it] })

        /** 空供给口径：所有类别缺件，查询全部落空集合，不崩（装配缺失占位）。 */
        fun empty(): EntityTableReader =
            EntityTableReader(EntityTextSource { null })
    }
}
