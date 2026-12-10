package io.legado.app.core.port

/**
 * 十七类数据装载端口（FU-128：按类别出条目行序列）。
 *
 * 为什么需要它：名物 / 人物 / 地名 / 天文 / 历法等表数据此前散在各帮助件里直调平台
 * assets 开门读行；功能编排一旦持有平台文件句柄，纯 JVM 单测就要起 Android 环境才能
 * 断言「某类别出了几行、字段是否齐」。本端口把「按类别取条目行序列」抽象出去：生产
 * 实现桥到既有资产供给 / 解析件，测试实现落内存假表，调用方只认本接口。
 *
 * 分工冻结（与仓内既有数据件并存，互不吞并）：
 *  - `DataAssetRegistry` 是契约登记 + 准入判定（必填列 / 格式 / 版本 / 行下限），
 *    不产出行序列；
 *  - [AssetSource][io.legado.app.core.data.AssetSource] 按域 + 资产名供原文文本；
 *    本端口出解析后的行序列，文本解码 / 表解析归上游解析件；
 *  - 图片 / 字体 / 书籍正文 / 规则配置等非行资源不走本端口，归 [Resource2Port]。
 *
 * 参数顺序与单位（接缝类最常见缺陷，钉死在契约里）：
 *  - [load] 入参只有一个 [kind]，必须是 [DataRowKind] 枚举常量，**禁字符串裸传**；
 *  - 返回 [Sequence] 行序列；行内字段键值均为字符串，数值换算 / 归一归上游内核；
 *  - 类别无行 / 装载失败返回空序列，不返回 `null`、不抛异常穿透。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface DataLoadPort {

    /**
     * 按装载类别取出条目行序列；类别未登记 / 无行 / 装载失败返回空序列。
     *
     * @param kind 装载类别，见 [DataRowKind]；不许传字符串类别名。
     */
    fun load(kind: DataRowKind): Sequence<DataRow>
}

/**
 * 装载类别枚举（钉死 17 类；新增类别必须改本枚举，禁调用方拼字符串类别）。
 *
 * 资产名回源 `core/src/main/java/io/legado/app/core/data/DataAssetRegistry.kt` 契约表。
 */
enum class DataRowKind {

    /** 地名 / 实体地名条目：`place.txt` / `place_entity.txt` / `place_name.txt` / `place_geo.json`。 */
    GEO_PLACE,

    /** 行军路线：`map/routes/routes.json`。 */
    GEO_ROUTE,

    /** 战役点位：`map/campaigns/` 下逐战役 json 文件。 */
    GEO_CAMPAIGN,

    /** 势力多边形 / 断代疆域面：`map/powers_poly.js` / `map/geojson/<era>.geojson`。 */
    GEO_POLY,

    /** 人物主表：`person_core.txt` / `person.txt`。 */
    PERSON,

    /** 人物别名归并：`person_alias.txt`。 */
    PERSON_ALIAS,

    /** 人物置信度 / 同名归并组：`person_confidence.tsv` / `person_dup_groups.tsv`。 */
    PERSON_CONFIDENCE,

    /** 单字典义 / 字形：`char_dict.txt`。 */
    DICT_CHAR,

    /** 单字拼音：`char_pinyin.txt`。 */
    DICT_PINYIN,

    /** 单字用例：`char_usage.txt`。 */
    DICT_USAGE,

    /** 典故整词：`allusion.txt`。 */
    ALLUSION,

    /** 星表 / 星名：`astro/stars.csv` / `astro/star_names.csv`。 */
    STAR,

    /** 星官目录 / 成员归属：`astro/asterisms.csv` / `astro/asterism_members.csv`。 */
    ASTERISM,

    /** 年号年代锚：`era.json`。 */
    ERA,

    /** 历法五表：`calendar/ganzhi_days.tsv` / `ganzhi_years.tsv` / `solar_terms.tsv` / `new_moons.tsv` / `shushu_tables.tsv`。 */
    CALENDAR,

    /** 度量衡条目：`entity/measure.tsv`。 */
    MEASURE,

    /** 历代钱币：`entity/currency.tsv`。 */
    CURRENCY,
}

/**
 * 一条数据行（纯 DTO；字段键值均为字符串，不携带平台句柄 / 文件路径）。
 *
 * @param fields 字段表：键为契约登记的列名，值为该列原文；缺列键不存在，不补空串占位。
 */
data class DataRow(
    val fields: Map<String, String>,
) {

    /** 取指定列原文；缺列返回 `null`（不补空串）。 */
    fun field(name: String): String? = fields[name]

    /** 本行字段数。 */
    val size: Int get() = fields.size
}
