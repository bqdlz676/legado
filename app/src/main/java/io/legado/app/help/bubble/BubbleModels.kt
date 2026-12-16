package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action

/**
 * 落文 · 气泡协议数据模型（规格切片-02 §1「统一内容协议」，字段名与顺序不可变）。
 *
 * ⚠️ 待退役（S-02 双轨收口）：本文件是旧套内容模型；冻结单轨为
 * [io.legado.app.help.bubble.contract.BubbleContent]。当前 Provider 链、阅读壳与既有测试
 * 仍消费本套，本单未做半切，故暂不删除（新逻辑先接好再删旧，不留兼容层）；新代码不得再向
 * 本套补字段。收口切换的消费者清单、未闭合项与理由见本单交付报告 wip-BUBBLE1-交付.md。
 *
 * 本目录只负责「点中一处文本 → 产出一张气泡的内容与动作」，不触碰 Compose / 自绘渲染层；
 * 渲染由阅读页壳按设计系统契约自绘。所有词典都实现 [BubbleProvider]，各自产出同一种
 * [BubbleContent]；气泡 UI 只认这一种结构，新增类型（职官 / 避讳 / 异体字）只需加 Provider，
 * UI 零改动。
 *
 * 数据可信 = 命：每条字词 / 人物 / 事件必须标来源与版本（CBDB 标 Harvard CBDB 与收录号；
 * 典籍用公版影印 / 公版校本并写明）；宁可少量有出处，不要大量没来路。
 */
object BubbleKind {
    /** 单字：字义 + 说文 + 古籍用例 */
    const val CHAR = "字"

    /** 多字词：词表命中的 2~5 字 */
    const val WORD = "词"

    /** 典故：词表命中的 2~4 字，已下划线的优先 */
    const val ALLUSION = "典故"

    /** 人名：本名 + 身份 + 生卒 + 别名 + 谱系 */
    const val PERSON = "人名"

    /** 地名：古名今址 + 沿革，按锚点年代选层 */
    const val PLACE = "地名"

    /** 年号 / 王公纪年：公元年 + 干支 + 同期对照 */
    const val ERA = "年号"

    /** 干支纪年 / 纪日 */
    const val GANZHI = "干支"

    /** 朔 / 望 / 晦 纪日 */
    const val PHASE = "朔望"

    /** 全空兜底：本地未收录，允许联网检索 / 加入生字本 */
    const val MISSING = "未识"
}

/**
 * 一张气泡的完整内容（字段顺序对齐冻结协议，不可调序）。
 *
 * @param kind       [BubbleKind] 之一
 * @param token      原文片段（字 / 词 / 称谓 / 纪年串），如「鲁隐公元年」
 * @param phonetic   注音 / 拼音，可空；无字库读音时为 null，不猜
 * @param headline   一行摘要，如「郑庄公 · 春秋初霸」
 * @param body       气泡内 2~3 行解释
 * @param detail     进半屏 sheet 的完整内容（全义项 / 生卒 / 今地 / 出处 / 对照年等，可多行）
 * @param actions    可执行动作（冻结五子类，见 [contract.Action]），顺序即按钮顺序
 * @param candidates 同名 / 多义候选；[BubbleCandidate.query] 为可查裸 token/id（重查用），
 *                   [BubbleCandidate.display] 为带朝代 / 辖区等括号装饰的展示名；无候选为空列表，绝不塞假数据
 * @param source     出处标注，如「Harvard CBDB #xxx」「《说文解字》」；每条数据必须带来源与版本
 * @param allowWebSearch 兜底标志：本地未收录时是否允许「联网检索」入口；正常命中为 false
 * @param allowNotebook  兜底标志：是否允许「加入生字本」入口；正常命中为 false
 * @param coPresence     D8 附加字段：本章 / 本段共同出场的同场人物名单；无在场名册或未命中为空列表，
 *                       不冒充「同场无人」（名册未注入属数据不足，见 [CoPresenceProvider] 分支口径）
 * @param prefix         D8 附加字段：常见词前缀（指称回指）锁定的历史词条；无前缀回指为 null
 * @param appearance     D8 附加字段：首末次出场位置摘要；出场表未索引 / 位置缺失为 null
 * @param timeline       年号变体附加字段：同年多政权对照时间轴快照（含干支、距今、左右切行）；
 *                       非年号气泡为 null
 */
data class BubbleContent(
    val kind: String,
    val token: String,
    val phonetic: String?,
    val headline: String,
    val body: String,
    val detail: String,
    val actions: List<Action>,
    val candidates: List<BubbleCandidate>,
    val source: String,
    val allowWebSearch: Boolean = false,
    val allowNotebook: Boolean = false,
    val coPresence: List<CoPresentPerson> = emptyList(),
    val prefix: PrefixEntry? = null,
    val appearance: BubbleAppearance? = null,
    val timeline: EraTimelineSnapshot? = null,
) {
    /** 候选「还有 N 种解释」循环 / 列表导航（切片-02 §4）；无候选时导航为空表。 */
    val candidateCycle: BubbleCandidateCycle get() = BubbleCandidateCycle(candidates)
}

/**
 * D8 首末次出场附加字段（中性结构，不反向依赖出场表内部类型）。
 *
 * @param firstLabel 首次出场标签（章名 + 书），如「卷一（w06-ai-book1）」
 * @param lastLabel  末次出场标签
 * @param recordCount 当前作品范围内出场段数
 * @param bookCount   涉及作品数
 */
data class BubbleAppearance(
    val firstLabel: String,
    val lastLabel: String,
    val recordCount: Int,
    val bookCount: Int,
)

/**
 * 气泡候选条目（切片-02 §4 候选切换）。
 *
 * [query] 是回传解析链重查的裸名 / 主键，不带任何括号装饰；
 * [display] 是气泡上展示的名字，可附朝代、辖区、年代等说明。
 * 点选切换时只回传 [query]，避免展示串里的括号装饰把重查词污染成查不到的整串。
 *
 * [personId] 为人物候选携带的档案主键（对齐 [Action.OpenPerson.personId]）；
 * 可空，旧落盘 / 回放与非人物候选按 null 兜底。主键非空时候选切换优先按主键精确定位，
 * 主键空才退回按名检索；查不到档案的条目保留裸称呼，不编身份、不伪造主键。
 */
data class BubbleCandidate(
    val query: String,
    val display: String,
    val personId: String? = null,
)
