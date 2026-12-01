package io.legado.app.help.artifact

/**
 * D16 名物库十七类分类表（A 段 W08 补差片；本文件纯新增，既有 [ArtifactCategory] 只读引用不改）。
 *
 * ## 基线口径（为什么取这十七项，回源可查）
 *
 * 十七类基线按 **F-07 定稿** 登记：人物 / 地名 / 草木 / 鸟兽 / 药名 / 名剑 / 名马 /
 * 名寺(古刹) / 名道观 / 名楼(台阁) / 名琴(乐器) / 名鼎(礼器) / 星宿(天文) / 名酒 /
 * 名食 / 名锦(名瓷/服饰) / 山川风物。回源：
 * - `docs/清点-N020-十七与十八类全仓.md:226`（F-07 十七类，不含典故，名酒/名食拆两类）；
 * - `docs/实现-D16-名物库十七类注册.md:31-53`（注册表按 F-07 最新口径登记 17 条，
 *   wine / dish 已拆两条；典故按 F-07 剔出 D16）。
 *
 * 与 09:11 原文的差异（不擅裁，KDoc 写明以备 B 段对照）：
 * - 原文 `docs/落文-原文/落文-原文-09-名物库完整方案.md:11` 十七类**含典故**、且名酒名食**合并**为一项；
 * - F-07 其后定稿：典故属 Allusion Provider 剔出本库，酒/食拆为两类；本枚举跟随 F-07 最新口径。
 *
 * ## 既有十八类如何归并（不许丢弃类目）
 *
 * 既有 [ArtifactCategory] 现为 18 项（09:11 混合口径 + N-020 神仙扩项）。归并规则逐条落在
 * [toTaxonomyAssignment] 的显式 sealed 分支里，任何一项既有类目都有可回读的归属结论：
 * - 15 项一对一映射到本枚举；
 * - [ArtifactCategory.FOOD]（wire「名酒(名食)」）是 09:11 合并口径遗留，F-07 拆为
 *   [WINE] 名酒 / [DISH] 名食两类 → [CategoryAssignment.Split]；
 * - [ArtifactCategory.ALLUSION]（典故）按 F-07 剔出 D16，归独立 Allusion Provider →
 *   [CategoryAssignment.OutOfScope]，类目在既有枚举中保留，不从本层删除；
 * - [ArtifactCategory.DEITY]（神仙）为 N-020 第 18 类扩项，甲案裁决放行，基线十七类不含 →
 *   [CategoryAssignment.Extension]，扩项单列保留，不并入任何基线类。
 *
 * ## 分层边界（为什么本层不复制第二份单源）
 *
 * - 本层只负责**中文类别名 / 别名的检索与消歧**；schema 表名、type 取值、种子资产路径的
 *   唯一单源仍是 [ArtifactSchema] 与 `registry/ArtifactRegistry.kt`，本文件不复制 type 表。
 * - [registryId] 仅为回读注册表登记 id 的只读锚点，便于索引页 / 搜索层双向回链，不反向依赖注册表实现。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造断言。
 */
enum class ArtifactTaxonomy(
    /** 中文类别名，与 F-07 名单逐字对齐；对外展示与检索主名以此为准。 */
    val wire: String,
    /** 类别别名集合：异写 / 俗称 / 简称，仅供按名称检索；别名之间跨类互斥，冲突由 [validateInventory] 检出。 */
    val aliases: List<String>,
    /** 回链 `ArtifactRegistry` 的登记 id（只读锚点；注册表为单源，本字段不参与路由判断）。 */
    val registryId: String,
    /** 一句口径说明：本类归属与回源依据，供接手者不翻上下文即可判断能不能改。 */
    val note: String,
) {

    /** 1 人物；既有 person 表，走 D2 人物原 Provider 路径，本层不双轨（09:24/31）。 */
    PERSON(
        wire = "人物",
        aliases = listOf("人名", "人物传记"),
        registryId = "person",
        note = "既有 D2 人物库；本通用层只回兜底壳，不双轨。",
    ),

    /** 2 地名；既有 place 表，走 D3 地名原 Provider 路径；山川另归 [LANDSCAPE] 不并入本类。 */
    PLACE(
        wire = "地名",
        aliases = listOf("城邑", "城池", "地名条目"),
        registryId = "place",
        note = "既有 D3 地名库；城邑坐标归 PlaceStore，山川坐标归 LandscapeStore 两域不混。",
    ),

    /** 3 草木；plant 表；《毛诗草木鸟兽虫鱼疏》/《尔雅》/ ctext 草木标签，公版辑录（09:29）。 */
    PLANT(
        wire = "草木",
        aliases = listOf("植物", "草本", "木本"),
        registryId = "plant",
        note = "PlantProvider 草木约 800 种；种子公版合成口径，全量许可归数据片登记。",
    ),

    /** 4 鸟兽；animal 表；《毛诗草木鸟兽虫鱼疏》/《山海经》/ ctext 鸟兽标签（09:29）。 */
    ANIMAL(
        wire = "鸟兽",
        aliases = listOf("动物", "禽鸟", "走兽"),
        registryId = "animal",
        note = "AnimalProvider 鸟兽约 600 种。",
    ),

    /** 5 药名；medicine 表；《神农本草经》辑佚 /《本草纲目》(1596)（09:29）。 */
    MEDICINE(
        wire = "药名",
        aliases = listOf("药材", "药物", "本草"),
        registryId = "medicine",
        note = "MedicineProvider 药名约 1800 种。",
    ),

    /** 6 名剑；artifact 表 type=sword；《古今刀剑录》/《越绝书》（09:19/30）。 */
    SWORD(
        wire = "名剑",
        aliases = listOf("宝剑", "古剑"),
        registryId = "sword",
        note = "人造兵器，入 artifact 表；不走独立 Provider。",
    ),

    /** 7 名马；artifact 表 type=horse；《相马经》/《史记》/《三国志》（09:19）。 */
    HORSE(
        wire = "名马",
        aliases = listOf("骏马", "良马"),
        registryId = "horse",
        note = "名马入 artifact 表 type=horse，不另设动物槽。",
    ),

    /** 8 名寺(古刹)；architecture 表 type=temple；《洛阳伽蓝记》/《高僧传》（09:20）。 */
    TEMPLE(
        wire = "名寺(古刹)",
        aliases = listOf("古刹", "寺院", "佛寺"),
        registryId = "temple",
        note = "佛教建筑；与道观 [DAOIST] 分槽，不混 architecture 子类型。",
    ),

    /** 9 名道观；architecture 表 type=daoist；《云笈七签》（09:20）。 */
    DAOIST(
        wire = "名道观",
        aliases = listOf("道观", "道院", "宫观"),
        registryId = "daoist",
        note = "道教建筑；与佛寺 [TEMPLE] 分槽。",
    ),

    /** 10 名楼(台阁)；architecture 表 type=tower / 子类型 pavilion；方志 / 历代题咏（09:20）。 */
    TOWER(
        wire = "名楼(台阁)",
        aliases = listOf("台阁", "楼阁", "亭台"),
        registryId = "tower",
        note = "tower 与 pavilion 并入本类。",
    ),

    /** 11 名琴(乐器)；artifact 表 type=instrument；《琴史》(朱长文)（09:19）。 */
    INSTRUMENT(
        wire = "名琴(乐器)",
        aliases = listOf("古琴", "丝竹", "雅乐"),
        registryId = "instrument",
        note = "乐器人造物入 artifact 表；琴为本类代表，不限于古琴。",
    ),

    /** 12 名鼎(礼器)；artifact 表 type=vessel；《金石录》/《史记》/ 出土器铭（09:19）。 */
    VESSEL(
        wire = "名鼎(礼器)",
        aliases = listOf("礼器", "鼎彝", "青铜鼎"),
        registryId = "vessel",
        note = "青铜礼器；鼎为本类代表，含尊/彝/簋等出土礼器。",
    ),

    /** 13 星宿(天文)；astronomy 表；《史记·天官书》/《步天歌》（09:21）。 */
    ASTRONOMY(
        wire = "星宿(天文)",
        aliases = listOf("星官", "天象", "天文星"),
        registryId = "astronomy",
        note = "star/constellation/planet/asterism/calendar_term 五子类型归本表。",
    ),

    /** 14 名酒；food 表 type=wine；《北山酒经》/《齐民要术》/ 历代诗文（F-07 拆类，09:22）。 */
    WINE(
        wire = "名酒",
        aliases = listOf("曲酿", "佳酿"),
        registryId = "wine",
        note = "F-07 自原合并项「名酒(名食)」拆出；food type=wine。",
    ),

    /** 15 名食；food 表 type=dish；《随园食单》/《齐民要术》/《礼记·内则》（F-07 拆类，09:22）。 */
    DISH(
        wire = "名食",
        aliases = listOf("菜肴", "名菜", "食馔"),
        registryId = "dish",
        note = "F-07 自原合并项「名酒(名食)」拆出；food type=dish。",
    ),

    /** 16 名锦(名瓷/服饰)；artifact 表 type=textile；《蜀锦谱》/《陶说》/《天工开物》（09:19）。 */
    TEXTILE(
        wire = "名锦(名瓷/服饰)",
        aliases = listOf("名瓷", "织物", "衣饰", "瓷器"),
        registryId = "textile",
        note = "F-07 合并项：锦 / 瓷 / 服饰同槽；artifact type=textile。",
    ),

    /** 17 山川风物；独立 landscape 表，不混 artifact；《史记·封禅书》/《水经注》等（09:23/37）。 */
    LANDSCAPE(
        wire = "山川风物",
        aliases = listOf("名山", "大川", "湖海", "风物"),
        registryId = "landscape",
        note = "mountain/river/lake/sea/waterfall/cave/boundary 子类型；坐标归 LandscapeStore。",
    ),
    ;

    companion object {

        /** 十七类逐字 wire 列表，供清点与单测逐字对照；顺序即 F-07 名单顺序。 */
        val WIRES: List<String> = entries.map { it.wire }

        /** 十七类登记 id 列表，回链注册表清点用。 */
        val REGISTRY_IDS: List<String> = entries.map { it.registryId }

        /** 按中文类别主名逐字反查；未登记返回 null（未知类别走检索未命中分支，不抛异常）。 */
        fun byWire(wire: String): ArtifactTaxonomy? =
            entries.firstOrNull { it.wire == wire }

        /**
         * 按名称检索类别：先比主名，再比别名；主名命中优先。
         *
         * 边界全部走显式 sealed 分支：空名 [TaxonomyLookup.EmptyName]、
         * 未登记 [TaxonomyLookup.Unknown]、别名跨类重复 [TaxonomyLookup.Ambiguous]、
         * 唯一命中 [TaxonomyLookup.Hit]。不返回 null、不静默取首条、不做拼音/繁简归一
         * （归一化归后续消歧片，本层只做 trim 与逐字匹配）。
         */
        fun lookup(name: String): TaxonomyLookup {
            val normalized = name.trim()
            if (normalized.isEmpty()) return TaxonomyLookup.EmptyName

            byWire(normalized)?.let { category ->
                return TaxonomyLookup.Hit(category, MatchVia.PRIMARY_NAME, category.wire)
            }

            return resolveByAliasIndex(normalized, buildAliasIndex())
        }

        /**
         * 别名索引解析纯函数：抽出 [lookup] 之外，便于单测用人造索引直接打中
         * [TaxonomyLookup.Ambiguous] / [TaxonomyLookup.Unknown] 分支（真实库存别名互斥，
         * 不喂样例则冲突分支不可达，测试会空转）。
         */
        internal fun resolveByAliasIndex(
            normalized: String,
            aliasIndex: Map<String, List<ArtifactTaxonomy>>,
        ): TaxonomyLookup {
            val matched = aliasIndex[normalized].orEmpty()
            return when (matched.size) {
                0 -> TaxonomyLookup.Unknown(normalized)
                1 -> TaxonomyLookup.Hit(matched.first(), MatchVia.ALIAS, normalized)
                else -> TaxonomyLookup.Ambiguous(matched, normalized)
            }
        }

        /**
         * 别名库存静态校验：跨类别名重复即冲突；类内主名不计入别名表，故无需查重。
         * 纯函数：每次从枚举条目现算，不缓存可变状态。
         */
        fun validateInventory(): InventoryValidation {
            val conflicts = detectConflicts(buildAliasIndex())
            return if (conflicts.isEmpty()) InventoryValidation.Ok
            else InventoryValidation.Conflicts(conflicts)
        }

        /**
         * 从别名索引检出跨类重复；抽出为纯函数以便单测用人造索引验证冲突分支可失败。
         * 为什么不内联进 [validateInventory]：边界分支必须可被独立喂样例打中，否则冲突检测空转也报 Ok。
         */
        fun detectConflicts(
            aliasIndex: Map<String, List<ArtifactTaxonomy>>,
        ): List<AliasConflict> = aliasIndex
            .filterValues { categories -> categories.size > 1 }
            .map { (alias, categories) -> AliasConflict(alias, categories) }

        /** 构建「别名 → 类别列表」索引；主名不进别名索引，避免主名与别名互相遮蔽。 */
        private fun buildAliasIndex(): Map<String, List<ArtifactTaxonomy>> {
            val acc = LinkedHashMap<String, MutableList<ArtifactTaxonomy>>()
            entries.forEach { category ->
                category.aliases.forEach { alias ->
                    acc.getOrPut(alias) { mutableListOf() }.add(category)
                }
            }
            return acc
        }
    }
}

/**
 * 既有 [ArtifactCategory] → 十七类基线的归属结论。既有枚举只读引用，本层不改它。
 *
 * 分支语义：
 * - [CategoryAssignment.Mapped]：一对一归入某个基线类；
 * - [CategoryAssignment.Split]：既有合并类目拆分到多个基线类（09:11 合并口径遗留）；
 * - [CategoryAssignment.OutOfScope]：按 F-07 剔出 D16，归独立 Provider，不入基线；
 * - [CategoryAssignment.Extension]：基线之外的裁决扩项，单列保留，不并入基线类；
 * - [CategoryAssignment.Unmapped]：既有枚举新增项而本映射尚未补分支时的穷尽兜底，
 *   防止静默降级——接线层见到本分支必须先回填映射，不允许默认归到某一类。
 */
sealed interface CategoryAssignment {
    val source: ArtifactCategory

    /** 一对一映射：[taxonomy] 为既有类目在十七类基线中的归属；[note] 记口径依据。 */
    data class Mapped(
        override val source: ArtifactCategory,
        val taxonomy: ArtifactTaxonomy,
        val note: String,
    ) : CategoryAssignment

    /** 一对多拆分：既有合并类目按 F-07 拆入 [targets] 多个基线类。 */
    data class Split(
        override val source: ArtifactCategory,
        val targets: List<ArtifactTaxonomy>,
        val note: String,
    ) : CategoryAssignment

    /** 剔出本库范围：[reason] 记归向（如独立 Allusion Provider）；类目在既有枚举保留不删。 */
    data class OutOfScope(
        override val source: ArtifactCategory,
        val reason: String,
    ) : CategoryAssignment

    /** 基线外扩项：[reason] 记裁决出处；扩项单列，待后续片决定是否升格为基线类。 */
    data class Extension(
        override val source: ArtifactCategory,
        val reason: String,
    ) : CategoryAssignment

    /** 穷尽兜底：映射表未覆盖的既有类目；新增既有枚举值时必须先补本分支，不许静默归类。 */
    data class Unmapped(
        override val source: ArtifactCategory,
        val reason: String,
    ) : CategoryAssignment
}

/**
 * 既有类目到十七类基线的纯映射函数；[ArtifactCategory] 只读引用，不反向写回。
 *
 * [when] 对既有枚举逐条穷尽；遗漏新枚举值时编译期报错，强制补分支而非落到默认值。
 */
fun ArtifactCategory.toTaxonomyAssignment(): CategoryAssignment = when (this) {
    ArtifactCategory.PERSON -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.PERSON,
        note = "一对一；既有 D2 人物库路径不变。",
    )

    ArtifactCategory.PLACE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.PLACE,
        note = "一对一；既有 D3 地名库路径不变。",
    )

    ArtifactCategory.PLANT -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.PLANT,
        note = "一对一；草木 800 种口径。",
    )

    ArtifactCategory.ANIMAL -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.ANIMAL,
        note = "一对一；鸟兽 600 种口径。",
    )

    ArtifactCategory.MEDICINE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.MEDICINE,
        note = "一对一；药名 1800 种口径。",
    )

    ArtifactCategory.SWORD -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.SWORD,
        note = "一对一；artifact type=sword。",
    )

    ArtifactCategory.HORSE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.HORSE,
        note = "一对一；artifact type=horse。",
    )

    ArtifactCategory.TEMPLE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.TEMPLE,
        note = "一对一；architecture type=temple。",
    )

    ArtifactCategory.DAOIST -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.DAOIST,
        note = "一对一；architecture type=daoist。",
    )

    ArtifactCategory.TOWER -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.TOWER,
        note = "一对一；architecture type=tower/pavilion。",
    )

    ArtifactCategory.INSTRUMENT -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.INSTRUMENT,
        note = "一对一；artifact type=instrument。",
    )

    ArtifactCategory.VESSEL -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.VESSEL,
        note = "一对一；artifact type=vessel。",
    )

    ArtifactCategory.ASTRONOMY -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.ASTRONOMY,
        note = "一对一；astronomy 五子类型。",
    )

    ArtifactCategory.FOOD -> CategoryAssignment.Split(
        source = this,
        targets = listOf(ArtifactTaxonomy.WINE, ArtifactTaxonomy.DISH),
        note = "09:11 合并口径遗留「名酒(名食)」；F-07 拆为名酒 / 名食两类，food type=wine/dish。",
    )

    ArtifactCategory.TEXTILE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.TEXTILE,
        note = "一对一；artifact type=textile，锦/瓷/服饰同槽。",
    )

    ArtifactCategory.ALLUSION -> CategoryAssignment.OutOfScope(
        source = this,
        reason = "F-07 剔出 D16：典故属独立 Allusion Provider，不入名物十七类基线；既有枚举项保留不删。",
    )

    ArtifactCategory.LANDSCAPE -> CategoryAssignment.Mapped(
        source = this,
        taxonomy = ArtifactTaxonomy.LANDSCAPE,
        note = "一对一；独立 landscape 表，不入 artifact。",
    )

    ArtifactCategory.DEITY -> CategoryAssignment.Extension(
        source = this,
        reason = "N-020 第 18 类扩项，甲案裁决放行；基线十七类不含，deity 表单列保留，待后续片裁决是否升格。",
    )
}

/**
 * 检索命中口径：[MatchVia.PRIMARY_NAME] 走类别主名逐字命中；[MatchVia.ALIAS] 走别名命中。
 * 为什么区分命中途径：接线层可按途径决定是否展示「别名命中」标记，不把异写冒充正式类名。
 */
enum class MatchVia { PRIMARY_NAME, ALIAS }

/** 按名称检索的显式结果壳；不返回 null，四类边界各占一个分支。 */
sealed interface TaxonomyLookup {

    /** 唯一命中：[taxonomy] 为归属类，[via] 记命中途径，[matchedName] 为实际匹配到的串。 */
    data class Hit(
        val taxonomy: ArtifactTaxonomy,
        val via: MatchVia,
        val matchedName: String,
    ) : TaxonomyLookup

    /** 别名跨类冲突：[candidates] 为全部候选类，不静默取首条；由上层 anchor 消歧或交用户点选。 */
    data class Ambiguous(
        val candidates: List<ArtifactTaxonomy>,
        val matchedName: String,
    ) : TaxonomyLookup

    /** 未命中：[raw] 为 trim 后的原始检索串；不猜近义、不降级到默认类。 */
    data class Unknown(val raw: String) : TaxonomyLookup

    /** 空名边界：trim 后为空串直接入此分支，不猜名、不查索引。 */
    data object EmptyName : TaxonomyLookup
}

/** 别名跨类冲突记录：[alias] 为重复别名，[categories] 为该别名涉及的全部基线类。 */
data class AliasConflict(
    val alias: String,
    val categories: List<ArtifactTaxonomy>,
)

/** 别名库存校验结果：[InventoryValidation.Ok] 无跨类重复；[InventoryValidation.Conflicts] 列出全部冲突。 */
sealed interface InventoryValidation {

    /** 库存别名互斥，检索层不会在类别间误消歧。 */
    data object Ok : InventoryValidation

    /** 存在跨类别名重复；[conflicts] 按别名列出涉及类，接线层入库前必须先消解。 */
    data class Conflicts(val conflicts: List<AliasConflict>) : InventoryValidation
}
