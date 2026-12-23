package io.legado.app.help.bubble.contract

/**
 * S-02 气泡协议 · 冻结契约骨架（`docs/落文-规格切片/切片-02-气泡协议.md:1-18`；
 * `docs/落文-模块契约索引.md:134-136` 气泡 FROZEN 段）。
 *
 * 为什么独立 `contract` 子包：`Action` 冻结动作层级的唯一声明在本包（Q-584 收束后旧
 * `help/bubble/BubbleModels.kt` 不再复制第二套 sealed class）；旧 C2 壳层仍按旧
 * `BubbleContent` 字段接线，内容模型整体切壳归后续接线单（新逻辑先接好再删旧，不留兼容层）。
 *
 * 本文件纯 JVM：不 import 任何 Android / Compose 类型，保证普通 JVM 单测可直接实例化断言。
 */

/**
 * 气泡类型八值（切片-02:2 注释「字 | 词 | 典故 | 人名 | 地名 | 年号 | 干支 | 朔望」）。
 * [wire] 为落库 / 回传时的中文原文字面值，与冻结注释逐字对齐，不另造英文枚举名对外暴露。
 */
enum class Kind(val wire: String) {
    CHAR("字"),
    WORD("词"),
    ALLUSION("典故"),
    PERSON("人名"),
    PLACE("地名"),
    ERA("年号"),
    GANZHI("干支"),
    PHASE("朔望"),
}

/**
 * 气泡可执行动作 · 冻结五子类（索引:135：OpenMap / OpenPerson / OpenTimeline /
 * OpenRelation / OpenArtifact）。新增跳转意图必须先改冻结契约，本 sealed 此后不再增删；
 * UI 层 `when(action)` 按五子类穷尽分支，新增 / 删除子类必须让编译期报错，不许用
 * `else -> {}` 吞掉未显式处理的子类。
 *
 * 「联网检索 / 加入生字本」不是导航动作，属于 Missing 兜底入口，改由
 * [BubbleContent.allowWebSearch] / [BubbleContent.allowNotebook] 两个标志位告知 UI 出按钮，
 * 不进本 sealed 层级。
 *
 * 冻结口径（自旧 `help/bubble/BubbleModels.kt` 迁入，未随删除丢失）：各子类构造器末尾的
 * 可空字段是路由附加信息（地名展示名 / 人物主键 / 时间轴标题），不是新增动作类型；冻结主键参
 * [placeId] / [name] / [year] / [artifactId] / [type] 不可改，序列化字段名一个不改；
 * 旧落盘 / 回放数据缺可选字段时按 null 读取兜底，不抛缺字段异常。
 */
sealed class Action {

    /** 打开古今地图；[placeId] 对齐时空本体 place 主键；[placeName] 供无主键时按名检索，可空。 */
    data class OpenMap(
        val placeId: String,
        val placeName: String? = null,
    ) : Action()

    /** 打开人物档案页；[name] 为本名；[personId] 对齐 CBDB / 人物库主键，可空（仅按名检索时）。 */
    data class OpenPerson(
        val name: String,
        val personId: String? = null,
    ) : Action()

    /** 打开纪年时间轴（同年各政权横向对照 + 干支 + 距今）；[year] 为公元年，负数为公元前；[label] 供轴标题，可空。 */
    data class OpenTimeline(
        val year: Int,
        val label: String? = null,
    ) : Action()

    /** 打开人物关系图；[name] 为本名。 */
    data class OpenRelation(val name: String) : Action()

    /** 打开名物详情（F-07 拍板新增）；[artifactId] 名物主键，[type] 名物类别。 */
    data class OpenArtifact(val artifactId: String, val type: String) : Action()
}

/**
 * 一张气泡的完整内容。字段名、类型、顺序逐字对齐切片-02:2-10，不可调序、不可改名：
 * 末尾两个布尔标志位是切片-02 §2「全空走 Missing 兜底（允许查网络 / 加入生字本）」的
 * 入口开关，不属于 §1 内容模型主体；正常命中恒为 false，仅 Missing 兜底气泡置 true。
 *
 * @param kind       气泡类型，[Kind] 八值之一
 * @param token      原文片段，如「鲁隐公元年」
 * @param phonetic   注音 / 拼音，可空；无字库读音时为 null，不猜
 * @param headline   一行摘要，如「郑庄公 · 春秋初霸」
 * @param body       气泡内 2~3 行解释
 * @param detail     进半屏 sheet 的完整内容
 * @param actions    可执行动作，顺序即按钮顺序
 * @param candidates 同名 / 多义候选裸串列表；无候选为空列表，绝不塞假数据
 * @param source     出处标注，如「Harvard CBDB #xxx」「《说文解字》」
 * @param allowWebSearch 兜底标志：本地未收录时是否出「联网检索」入口；正常命中为 false
 * @param allowNotebook  兜底标志：是否出「加入生字本」入口；正常命中为 false
 */
data class BubbleContent(
    val kind: Kind,
    val token: String,
    val phonetic: String?,
    val headline: String,
    val body: String,
    val detail: String,
    val actions: List<Action>,
    val candidates: List<String>,
    val source: String,
    // §2 Missing 兜底入口开关：紧随主体字段之后，带缺省值，不破坏既有九字段构造口径。
    val allowWebSearch: Boolean = false,
    val allowNotebook: Boolean = false,
)

/**
 * 消歧候选类型四值（`docs/立项草案-批次D.md:9`：place | person | era | allusion）。
 */
enum class CandidateType(val wire: String) {
    PLACE("place"),
    PERSON("person"),
    ERA("era"),
    ALLUSION("allusion"),
}

/**
 * 置信度三值常量（草案D:9：high | medium | low）。
 * 为什么收成常量对象而非裸字符串：消歧链与数据脚本共用同一组字面值，避免散落拼写漂移。
 */
object Confidence {
    const val HIGH: String = "high"
    const val MEDIUM: String = "medium"
    const val LOW: String = "low"
}

/**
 * 同名 / 多义消歧候选（Q-01 core 契约 `resolve(name, year?) → List<Candidate>` 的元素）。
 * 字段按草案D:9 十字段预置，供 S-05 纪年联动与 S-11 半屏 Sheet 直接消费。
 *
 * @param id        候选主键（人物 / 地名 / 名物库收录号；兜底条为空串）
 * @param name      本名 / 正名
 * @param type      候选类型，[CandidateType] 四值之一
 * @param tier      来源分层（L1 手校核心 / L2 多源核验 / L3 孤证存疑），与人物分层口径一致
 * @param start     起始公元年，负数为公元前；年代不可考为 null
 * @param end       讫止公元年；年代不可考为 null
 * @param aliases   别名 / 别称 / 异称列表
 * @param confidence 置信度，[Confidence] 三值之一
 * @param source    来源与版本标注；未命中固定为 [MISSING_SOURCE]
 * @param isDefault 是否可进默认命中；low 置信兜底条恒为 false
 */
data class Candidate(
    val id: String,
    val name: String,
    val type: CandidateType,
    val tier: String,
    val start: Int?,
    val end: Int?,
    val aliases: List<String>,
    val confidence: String,
    val source: String,
    val isDefault: Boolean,
)

/** 未命中条目的固定 source 取值；三兜底态（空输入 / 未命中 / 年份缺失无回）同值。 */
const val MISSING_SOURCE: String = "未命中"

/**
 * 人物主键链接载荷前缀：行级跳转 query 编码为 `person:<personId>`，覆盖层凭此前缀本地分派
 * 人物详情通道，不外抛为普通重查词。纯 JVM 常量，气泡层与阅读壳两层共用，禁止各写一遍字面量。
 */
const val PERSON_LINK_PREFIX: String = "person:"
