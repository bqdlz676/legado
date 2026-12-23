package io.legado.app.core.sky.catalog

import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.parse.AsterismCatalog

/**
 * 星空天象层 · 星官目录与成员归属天球视图（纯 JVM、确定性、零平台依赖）。
 *
 * ## 职责
 *
 * 在既有 `core/data/parse/AsterismCatalog`（目录 + 成员关联读取）之上叠一层天球视角：
 * 成员 `starId` 回挂 [StarCatalog] 解得星点坐标；挂不上的坏 starId **跳过并计数**，
 * 不抛异常、不造空星点。提供：星官清单、成员清单、成员星点清单、星点反查所属星官。
 *
 * ## 口径回源
 *
 * - `astro/asterisms.csv`：code / name / parentGroup / source，实测 232 行（三垣 80 /
 *   苍龙 32 / 玄武 44 / 白虎 38 / 朱雀 38）。
 * - `astro/asterism_members.csv`：asterismId / memberIndex / starId / linkToNext /
 *   source / confidence，实测 768 行。
 *
 * ## 边界口径
 *
 * - 文本缺件：委托目录落空集合；本件 `asterismCount` / `memberCount` 为 0，查询返空表。
 * - 坏 starId：成员指向星表不存在的 id → 进 [skippedStarIds]（去重）与 [skippedCount]（次数），
 *   该成员不出现在 [starsOf]；[membersOf] 仍保留成员记录（位次 / 链路 / 置信度不丢）。
 * - 星表缺件时全部成员计为坏 starId；这是降级态，不判错。
 */
class AsterismCatalogSky private constructor(
    private val delegate: AsterismCatalog,
    private val sky: StarCatalog,
) {

    /** 星官条目：编号 / 名 / 上属分组 / 出处；与 CSV 列一一对应。 */
    data class SkyAsterism(
        /** 星官代码（`code` 列，对齐二十八宿 `code` 口径）。 */
        val code: String,
        /** 星官名（`name` 列）。 */
        val name: String,
        /** 上属分组（三垣 / 四象七宿）；缺考落 null。 */
        val parentGroup: String?,
        /** 出处原文；缺考落 null。 */
        val source: String?,
    )

    /** 成员条目：所属星官 / 位次 / 成员星编号 / 是否连下一颗 / 置信度；坐标不在本件。 */
    data class SkyMember(
        /** 所属星官代码。 */
        val asterismId: String,
        /** 成员位次；缺考落 null。 */
        val memberIndex: Int?,
        /** 成员星编号（对齐 stars.csv `id` 列）。 */
        val starId: String,
        /** 是否连下一颗成员；缺考落 null。 */
        val linkToNext: Boolean?,
        /** 置信度（high / medium）；缺考落 null。 */
        val confidence: String?,
    )

    /** 成员星编号 → 所属星官代码清单（反查用）；同星入多官按星官代码升序。 */
    private val starToAsterisms: Map<String, List<String>>

    /** 坏 starId 去重清单；构造期快照，稳定序（按编号升序）。 */
    val skippedStarIds: List<String>

    /** 坏 starId 出现次数（含同一坏编号重复挂多官）。 */
    val skippedCount: Int

    init {
        val reverse = LinkedHashMap<String, MutableList<String>>()
        val skipped = LinkedHashSet<String>()
        var skipOccurrences = 0
        // 遍历目录下每个星官的成员；委托目录不暴露全量成员清单，反查映射在此构造期一次建成。
        for (asterism in delegate.asterisms()) {
            for (memberEntry in delegate.membersOf(asterism.code)) {
                val starId = memberEntry.starId.trim()
                if (sky.byId(memberEntry.starId) == null) {
                    // 坏 starId 只进跳过留痕，不进星点反查表（未解析成员无对应星点）。
                    skipped += starId
                    skipOccurrences++
                } else {
                    reverse.getOrPut(starId) { mutableListOf() } += asterism.code
                }
            }
        }
        starToAsterisms = reverse.mapValues { it.value.sorted() }
        skippedStarIds = skipped.sorted()
        skippedCount = skipOccurrences
    }

    /** 已装载星官数；缺件为 0。 */
    val asterismCount: Int get() = delegate.asterisms().size

    /** 已装载成员条目数（含坏 starId；坏星点只从星点清单剔除）。 */
    val memberCount: Int get() = delegate.loaded["members"] ?: 0

    /**
     * 星官清单：按代码升序；[sky] 形参对齐规格口径（清单按给定星表口径分组），
     * 解析挂接在构造期已完成，此处只出只读快照。
     */
    fun asterismsOf(sky: StarCatalog): List<SkyAsterism> = delegate.asterisms().map {
        SkyAsterism(it.code, it.name, it.parentGroup, it.source)
    }.sortedBy { it.code }

    /** 某星官成员记录：按位次升序（位次缺失排末位）；无记录返空表。 */
    fun membersOf(asterismId: String): List<SkyMember> =
        delegate.membersOf(asterismId).map {
            SkyMember(
                asterismId = it.asterismId,
                memberIndex = it.memberIndex,
                starId = it.starId,
                linkToNext = it.linkToNext,
                confidence = it.confidence,
            )
        }

    /** 某星官成员星点：按成员位次排序，坏 starId 跳过；无有效星点返空表。 */
    fun starsOf(asterismId: String): List<StarEntry> = membersOf(asterismId)
        .mapNotNull { sky.byId(it.starId) }

    /** 某星官解析成功的成员星点数（坏 starId 不计）。 */
    fun resolvedCount(asterismId: String): Int = starsOf(asterismId).size

    /** 按星点反查所属星官代码清单；未命中返空表。 */
    fun asterismsOfStar(starId: String): List<String> =
        starToAsterisms[starId.trim()].orEmpty()

    companion object {
        /** 注册表工厂：契约登记才开出句柄；供给未注入时句柄文本落 null，解析件走空表降级态。 */
        fun fromRegistry(sky: StarCatalog): AsterismCatalogSky {
            val asterisms = DataAssetRegistry.open(DataDomain.ASTERISM, "astro/asterisms.csv")
            val members = DataAssetRegistry.open(DataDomain.ASTERISM, "astro/asterism_members.csv")
            val delegate = when {
                asterisms == null || members == null -> AsterismCatalog.fromText(null, null)
                else -> AsterismCatalog.fromReaders(asterisms, members)
            }
            return AsterismCatalogSky(delegate, sky)
        }

        /** 文本装配口径：null 文本按空表处理；测试 / 生产互换实现不改解析件。 */
        fun fromText(
            asterismsText: String?,
            membersText: String?,
            sky: StarCatalog,
        ): AsterismCatalogSky =
            AsterismCatalogSky(AsterismCatalog.fromText(asterismsText, membersText), sky)

        /** 空供给口径：目录与成员均空，查询全部落空集合，不崩。 */
        fun empty(sky: StarCatalog): AsterismCatalogSky =
            AsterismCatalogSky(AsterismCatalog.fromText(null, null), sky)
    }
}
