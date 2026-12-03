package io.legado.app.ui.replace

/**
 * 落文 · 替换规则生效范围状态机：范围类型封闭集、范围模型、sealed 状态与事件、集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：一条替换规则除「扫哪一段文本」外，还需声明「对哪些书生效」——全部书 / 指定书单 /
 * 指定分类 / 仅当前书。既有 `ReplaceRule.scope*` 字段描述的是标题 / 正文 / 来源等文本段口径，与
 * 本件的书目生效范围是两个维度；本件把「范围选择 → 成员集校验 → 生效 / 拒绝结论」抽成中立纯模型
 * 与可穷尽状态，拒绝分支一律带原因码与明细，消费方按分支穷尽，禁 `null` 兜底、禁静默丢弃重复成员。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；成员归一、重复检出、上限判定与命中判断归
 * [ReplaceScopeResolver]。规则冲突裁决归 WB35，批量执行规划归 WB74，正文匹配归 core 内核，
 * 本件不引用其符号。
 */

/** 生效范围类型封闭集：四类互不相串，禁止新增字面量绕过穷尽分支。 */
enum class ScopeType {

    /** 全部书：规则对书架内任意书生效，不限成员集。 */
    ALL_BOOKS,

    /** 指定书单：仅命中归属于所选书单之一的书，成员为书单名集合。 */
    BOOK_LIST,

    /** 指定分类：仅命中归属所选分类之一的书，成员为分类名集合。 */
    CATEGORY,

    /** 仅当前书：只对正在阅读的那本书生效，成员口径为当前书 id。 */
    CURRENT_BOOK,
}

/**
 * 一条规则的范围选择输入：类型 + 成员名集合（书单名 / 分类名）；`ALL_BOOKS` 与 `CURRENT_BOOK`
 * 不依赖成员名集合。
 *
 * @property type 范围类型，见 [ScopeType]
 * @property members 书单名 / 分类名候选集合；传入本件的是只读原始文本，归一在解析侧完成
 */
data class ReplaceScopeModel(
    val type: ScopeType,
    val members: List<String> = emptyList(),
)

/**
 * 待判命中的书目侧目标：Resolver 按范围类型取对应字段判命中。
 *
 * @property bookId 当前书身份键；`CURRENT_BOOK` 范围按它判命中
 * @property bookListNames 该书所属书单名集合（归一前原始文本）
 * @property categoryNames 该书所属分类名集合（归一前原始文本）
 */
data class BookScopeTarget(
    val bookId: String,
    val bookListNames: List<String>,
    val categoryNames: List<String>,
)

/** 范围拒绝原因；每个分支对应一类显式边界，禁止静默跳过或回退默认值。 */
enum class ScopeRejectReason {

    /** 成员集为空：书单 / 分类范围剥去空白后没有任何有效成员。 */
    EMPTY_MEMBER_SET,

    /** 成员重复：归一后出现同名成员；重复项原样列出，不静默合并或丢弃。 */
    DUPLICATE_MEMBER,

    /** 成员数超上限：归一去重前的成员条数超过 [ReplaceScopeLimits.MAX_MEMBERS]。 */
    MEMBER_OVER_LIMIT,

    /** 当前书范围缺当前书 id：`CURRENT_BOOK` 未注入当前书身份键，无法判定只对哪本生效。 */
    CURRENT_BOOK_ID_MISSING,
}

/**
 * 生效范围链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceScopeLimits {

    /**
     * 书单 / 分类成员条数上限（含本值）；超过即整批拒绝，不截断后段成员。
     *
     * 兜底说明：规格切片 01–27 与 `docs/落文-原文-04-八项新功能.md` grep 实测均无替换规则书目
     * 范围成员上限条目，此处兜底取 50；成员为用户勾选的书单 / 分类有界集合，超量会把命中判断与
     * 留痕面撑大。取值对齐同域有界队列档位：`app/src/main/java/io/legado/app/ui/replace/
     * ReplaceRuleConflictState.kt:93`（`MAX_RULE_COUNT = 50`）与
     * `app/src/main/java/io/legado/app/ui/replace/ReplaceBatchState.kt:94`（`MAX_CHUNK_COUNT = 50`）。
     */
    const val MAX_MEMBERS: Int = 50
}

/**
 * 生效范围状态机的全部状态；消费方必须穷尽分支，禁止漏分支后回退默认值。
 *
 * 终态三支：[Unrestricted]（全部书，不限即全部）/ [Active]（校验通过、已生效，携带类型与成员数）/
 * [Rejected]（空成员集 / 重复 / 超上限 / 缺当前书 id，带原因码与明细）。
 */
sealed interface ReplaceScopeState {

    /**
     * 不限即全部：`ALL_BOOKS` 范围对任意书目目标生效；不携带成员集，也不校验成员。
     */
    data object Unrestricted : ReplaceScopeState

    /**
     * 已生效：书单 / 分类 / 当前书范围通过校验，规则可对命中书目生效。
     *
     * @property type 生效范围类型；不会是 [ScopeType.ALL_BOOKS]（该类型落 [Unrestricted]）
     * @property memberCount 有效成员计数，与 [members] 长度一致；当前书范围计数为 1
     * @property members 归一后的稳定成员清单（去首尾空白、忽略大小写、按字典序升序）；
     *  当前书范围仅含归一后的当前书 id
     */
    data class Active(
        val type: ScopeType,
        val memberCount: Int,
        val members: List<String>,
    ) : ReplaceScopeState

    /**
     * 拒绝：空成员集 / 成员重复 / 成员数超上限 / 当前书缺 id；带原因码、人读明细、收到数量与上限值，
     * 重复成员逐条列出，不静默降级为空态。
     *
     * @property reason 拒绝归类，见 [ScopeRejectReason]
     * @property message 人读明细，记录拒绝时的具体取值
     * @property receivedCount 实际收到的成员条数（当前书缺 id 时为 0）
     * @property limit 触发拒绝的上限值（取自 [ReplaceScopeLimits.MAX_MEMBERS]；缺 id 分支记 0）
     * @property duplicates 归一后重复的成员名（字典序升序）；非重复分支为空清单
     */
    data class Rejected(
        val reason: ScopeRejectReason,
        val message: String,
        val receivedCount: Int,
        val limit: Int,
        val duplicates: List<String>,
    ) : ReplaceScopeState
}

/**
 * 状态机事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceScopeEvent {

    /**
     * 提交一段待判定的范围选择；归约器当场完成归一、重复检出、上限判定与生效结论。
     *
     * @property model 范围选择模型（只读入参，归约器绝不回写）
     * @property currentBookId 当前书身份键；仅 `CURRENT_BOOK` 范围需要，可空表示未注入
     */
    data class ScopeSubmitted(
        val model: ReplaceScopeModel,
        val currentBookId: String?,
    ) : ReplaceScopeEvent

    /** 退出判定，回到无上下文基线（空成员集拒绝态），不保留上一批范围选择。 */
    data object Reset : ReplaceScopeEvent
}
