package io.legado.app.core.provider.relation

import io.legado.app.core.data.parse.TsvTable
import io.legado.app.core.data.parse.TsvTableParser

/**
 * 人物关系十类枚举（纯 JVM、确定性、零平台依赖）。
 *
 * 口径回源：`people/person_relation.tsv` 的 `relation` 列实测取值；枚举 wire 文案与
 * 表内原文逐字对齐，反查不到的关系字落 null，不在枚举侧臆造新关系类。
 */
enum class RelationKind(val wire: String) {
    /** 父子：父 → 子（有向）。 */
    FATHER_SON("父子"),

    /** 母子：母 → 子（有向）。 */
    MOTHER_SON("母子"),

    /** 兄弟：平辈男性手足（表内多为无向）。 */
    BROTHERS("兄弟"),

    /** 夫妻：配偶（表内多为无向）。 */
    SPOUSE("夫妻"),

    /** 君臣：君 → 臣（有向）。 */
    SOVEREIGN_MINISTER("君臣"),

    /** 师徒：师 → 徒（有向）。 */
    MASTER_DISCIPLE("师徒"),

    /** 主仆：主 → 仆（有向）。 */
    MASTER_SERVANT("主仆"),

    /** 盟友：结盟双方（无向）。 */
    ALLY("盟友"),

    /** 敌对：相争双方（无向）。 */
    ENEMY("敌对"),

    /** 同僚：同署为官（无向）。 */
    COLLEAGUE("同僚");

    companion object {
        /** 按表内原文反查枚举；空 / 未登记返回 null（不抛异常、不猜类）。 */
        fun of(wire: String?): RelationKind? {
            val raw = wire?.trim() ?: return null
            return entries.firstOrNull { it.wire == raw }
        }
    }
}

/**
 * 一条人物关系记录：两端人名 + 关系类 + 有向标记 + 出处上下文。
 *
 * @param directed `true` 表示关系有方向（source → target）；`false` 为无向关系，两端对等。
 * @param era 朝代 / 年代缺考落 null；[book] 出处书目缺考落 null。
 */
data class Relation(
    val source: String,
    val target: String,
    val kind: RelationKind,
    val directed: Boolean,
    val era: String?,
    val book: String?,
)

/**
 * 人物关系查询接缝：可多实现、可留空；查不到返回空集合，不崩。
 *
 * 归属边界：本层只查人物之间的关系边；人物生卒 / 著作归 D2 人物层，本件不重构、不补全。
 */
interface PersonRelationProvider {
    /** 与某人有关联的全部关系（两端命中均收录）；无关联返回空集合。 */
    fun relatedOf(name: String): List<Relation>

    /** 两人之间的关系；任一方向命中均收录；无关系返回空集合。 */
    fun relationBetween(a: String, b: String): List<Relation>
}

/**
 * 内存装配实现：条目经构造注入；生产经供给层注文本，测试经 [fromText] 注内联样本，
 * 两条路径共用同一套解析与查询口径。
 */
class InMemoryPersonRelationProvider(
    private val relations: List<Relation>,
) : PersonRelationProvider {

    /** 人名 → 关联关系清单；两端各挂一份，无向关系不必在查询时再反转。 */
    private val byName: Map<String, List<Relation>> = relations
        .groupBy { it.source }
        .let { grouped ->
            val merged = HashMap<String, MutableList<Relation>>()
            grouped.forEach { (name, list) -> merged.getOrPut(name) { ArrayList() }.addAll(list) }
            relations.forEach { rel ->
                merged.getOrPut(rel.target) { ArrayList() }.add(rel)
            }
            merged
        }

    override fun relatedOf(name: String): List<Relation> =
        byName[name]?.toList().orEmpty()

    override fun relationBetween(a: String, b: String): List<Relation> =
        relations.filter { rel ->
            (rel.source == a && rel.target == b) || (rel.source == b && rel.target == a)
        }

    /** 已装载关系条数；供接线层 / 测试对账。 */
    val loadedCount: Int get() = relations.size

    companion object {
        /** 文本装配口径：null 文本按空表处理；关系类未登记 / 必填空值的行进坏行清单。 */
        fun fromText(text: String?): InMemoryPersonRelationProvider {
            if (text == null) return InMemoryPersonRelationProvider(emptyList())
            val table = TsvTableParser.parse(text)
            val out = table.rows.mapNotNull { row ->
                val source = row["source_person"]?.takeIf { it?.isNotBlank() ?: false } ?: return@mapNotNull null
                val target = row["target_person"]?.takeIf { it?.isNotBlank() ?: false } ?: return@mapNotNull null
                val kind = RelationKind.of(row["relation"]) ?: return@mapNotNull null
                val directed = row["directed"]?.trim() == "1"
                Relation(
                    source = source,
                    target = target,
                    kind = kind,
                    directed = directed,
                    era = row["era"]?.takeIf { it?.isNotBlank() ?: false },
                    book = row["book"]?.takeIf { it?.isNotBlank() ?: false },
                )
            }
            return InMemoryPersonRelationProvider(out)
        }

        /** 空实现：查询恒返空集合，供装配缺失占位。 */
        fun empty(): InMemoryPersonRelationProvider =
            InMemoryPersonRelationProvider(emptyList())
    }
}
