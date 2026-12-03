package io.legado.app.core.search.suggest

/**
 * 跨域建议条目：字 / 词 / 人物 / 地名 / 典故 / 专题六类候选的统一载体。
 *
 * 为什么需要：各路检索域（字典字、词典词、人物消歧、地名、典故、专题）各自能查，但输出
 * 结构各异；合并层只认这一件 DTO，不反向依赖 dict / person / map / lexicon 内部类型，
 * 域内换实现不碰本层。本件是纯数据，不持有时钟、不联网、不读资产。
 *
 * @param kind 候选类别；枚举声明顺序即同分时的固定排序优先级，见 [SuggestKind]
 * @param id 类别内唯一标识，由各域给定，合并层不生成
 * @param label 展示词，直接上屏；跨域同 label 不参与去重
 * @param score 相对相关分，闭区间 0..1000，只用于排序，不映射展示分；越界由合并层夹回区间
 * @param anchor 定位锚点（如篇目 / 坐标 / 义项位置），缺考为 null
 * @param source 来源域名，去重留痕与 explain 使用；provider 注入前可留空，合并层回填胜出方
 */
data class Suggestion(
    val kind: SuggestKind,
    val id: String,
    val label: String,
    val score: Int,
    val anchor: String?,
    val source: String = "",
)

/**
 * 候选类别封闭枚举。
 *
 * 为什么顺序即优先级：同分情况下用户最常先落到一个字的释义，再到词，依次向外铺；枚举
 * 声明顺序被 [SuggestionMerger] 直接用作 tie-breaker（ordinal 升序）。新增类别必须同步
 * 排进这条优先级链，并在排序口径注释里登记。
 */
enum class SuggestKind {
    /** 单字：字形 / 字音 / 字义条目。 */
    Char,

    /** 词语：词典词条。 */
    Ci,

    /** 人物：消歧后的人物条目。 */
    Person,

    /** 地名：现实地名与古地名。 */
    Place,

    /** 典故：典故 / 成语出处条目。 */
    Allusion,

    /** 专题：主题聚合与专题条目。 */
    Topic,
}
