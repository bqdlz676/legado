package io.legado.app.core.provider.entity

/**
 * 名物类别枚举（纯 JVM、确定性、零平台依赖）。
 *
 * 归属理由：本枚举只收口「名物」切卡所需的类别元数据（资产路径 / 展示名 / 懒加载标记）；
 * 字典归 D1、人物归 D2、地名归 D3，山川坐标归 D16 LandscapeStore、城邑归 PlaceStore，
 * 这些边界在 [EntityTableReader] 取数口径上不越界——本层不读坐标、不读人物生卒。
 *
 * 口径回源：仓内 `app/src/main/assets/entity/\*.tsv` 实测表头与行数；本轮新增七类
 * 剑 / 马 / 寺 / 道观 / 楼 / 琴 / 鼎（[SWORD] / [HORSE] / [TEMPLE] /
 * [TAOIST_TEMPLE] / [TOWER] / [ZITHER] / [CAULDRON]）。
 *
 * 边界：枚举只声明类别，不内置任何条目；资产缺文件时由读取层落空集合 + `available=false`，
 * 不在枚举侧臆造类别或条目。
 */
enum class EntityCategory(
    /** 资产相对 assets 根的路径；读取层按此路径向 [EntityTextSource] 取文本。 */
    val assetPath: String,
    /** 对外展示名（切卡 / 首屏类别名）；不参与匹配判定。 */
    val displayName: String,
    /**
     * 是否按需懒加载（P-16：名物索引按类别懒加载，首屏只出类别名与条目数）。
     *
     * 为什么分两档：千行级重表首屏全量解析会抬高内核驻留与首帧耗时，标 `true` 延迟到
     * 首次查询才解析；百行内轻表标 `false`，允许装配层随首屏轻量预载。懒 / 预载只是
     * 装载时机差异，两条路径解析与降级口径完全一致。
     */
    val lazy: Boolean,
) {
    // ---- 既有数据类别（P-05 十七类中仓内已有表的部分） ----

    /** 动物：鸟兽虫鱼；表头 name / alias / kind / gloss / book / line / confidence。 */
    ANIMAL("entity/animal.tsv", "动物", lazy = true),

    /** 建筑：宫室亭台等构筑物；表头同动物表。 */
    ARCHITECTURE("entity/architecture.tsv", "建筑", lazy = false),

    /** 天象器物：星象 / 天文器物名物；表头同动物表。 */
    ASTRO_OBJECT("entity/astro_object.tsv", "天象器物", lazy = false),

    /** 服饰：衣冠配饰；表头同动物表。 */
    COSTUME("entity/costume.tsv", "服饰", lazy = true),

    /** 饮食：肴馔酒食；表头同动物表。 */
    FOOD("entity/food.tsv", "饮食", lazy = false),

    /** 器物：日用 / 工用器具；表头同动物表。 */
    IMPLEMENT("entity/implement.tsv", "器物", lazy = false),

    /** 山川风物：F-08 第十七类独立 landscape 表；本层只取名与释义，不读坐标（坐标归 D16）。 */
    LANDSCAPE("entity/landscape.tsv", "山川风物", lazy = false),

    /** 医药：药材；表头同动物表。 */
    MEDICINE("entity/medicine.tsv", "医药", lazy = true),

    /** 军制：军备 / 编制名物；表头同动物表。 */
    MILITARY_SYSTEM("entity/military_system.tsv", "军制", lazy = true),

    /** 职官：官职名物；制度实体不归人物层，本层只出条目检索。 */
    OFFICE("entity/office.tsv", "职官", lazy = true),

    /** 方剂：药方条目；表头 name / indication / composition / usage / book / line / excerpt / confidence。 */
    PRESCRIPTION("entity/prescription.tsv", "方剂", lazy = false),

    /** 礼制：礼仪 / 礼品名物；表头同动物表。 */
    RITES("entity/rites.tsv", "礼制", lazy = true),

    /** 选本：文集 / 类目条目；表头同动物表。 */
    SELECTION("entity/selection.tsv", "选本", lazy = false),

    /** 律制：律条 / 法令名物；表头同动物表。 */
    STATUTE("entity/statute.tsv", "律制", lazy = true),

    /** 草木：草木名物；表头 name / alias / category / source / confidence / note（释义落 note）。 */
    TREES("entity/trees.tsv", "草木", lazy = true),

    // ---- 本轮新增七类（新表头 id / name / alias / kind / gloss / place / era / book / line / confidence / source / verify） ----

    /** 剑：名剑 / 兵器剑。 */
    SWORD("entity/sword.tsv", "剑", lazy = false),

    /** 马：名马 / 坐骑。 */
    HORSE("entity/horse.tsv", "马", lazy = false),

    /** 寺：佛寺 / 寺院。 */
    TEMPLE("entity/temple.tsv", "寺", lazy = true),

    /** 道观：道教宫观。 */
    TAOIST_TEMPLE("entity/taoist_temple.tsv", "道观", lazy = true),

    /** 楼：楼阁 / 城楼。 */
    TOWER("entity/tower.tsv", "楼", lazy = true),

    /** 琴：琴瑟等丝弦乐器。 */
    ZITHER("entity/zither.tsv", "琴", lazy = false),

    /** 鼎：礼器 / 重器。 */
    CAULDRON("entity/cauldron.tsv", "鼎", lazy = false);

    companion object {
        /** 按资产路径反查类别；未登记路径返回 null（不抛异常）。 */
        fun byAssetPath(path: String): EntityCategory? =
            entries.firstOrNull { it.assetPath == path }
    }
}
