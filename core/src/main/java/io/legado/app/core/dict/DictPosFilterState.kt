package io.legado.app.core.dict

/**
 * 词性过滤结论的状态模型与封闭集（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：一条词条的不同义项常分属不同词性（同形词、兼类词），展示层按用户选定的
 * 词性白名单保留对应义项；若白名单一个命中都没有，宁可降级展示全部，也不静默吐空列表；
 * 词性键越界、顺序号重复、白名单为空则整批拒绝，逐条带原因，不猜默认词性。
 *
 * 〔分工边界〕
 * - 本件只承载「词性白名单过滤 / 无命中降级 / 越界拒绝」的模型与留痕；不做义项档位排序、
 *   归一去重、长度 / 条数裁剪（那是 [DictSenseRanker] 职责），不解析字典原文、不查表、
 *   不接查词链路与 ui 展示层。
 * - 上游字典件把原始义项落成 [PosSense] 喂给 [DictPosFilter] 即可；本件不引用其内部符号。
 *
 * 〔封闭集锚点（W21 兜底）〕
 * 现有词库转储格式 `docs/数据-词库格式与索引-20261202.md:25` 记 rest 字段恒为
 * 「释义 / source / confidence」三列，未带词性字段；规格切片与数据源索引均未给词性键表。
 * 故本封闭集为兜底定义：按现代汉语常用词类收口为十二类，英文代码参照通用词性标注惯例
 * （n / v / adj / adv / pron / num / m / prep / conj / part / interj / onoma）；
 * 扩类或改码只改 [PosTag] 枚举与 [PosTag.fromCode]，过滤器与调用方不散落魔法键。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 词性封闭集：十二类常用词类；`code` 为跨词典回包统一认的稳定英文键。
 *
 * 归一口径：入参先去首尾空白、转小写再比对代码；大小写写法差异（`N` / `n`）视为同键，
 * 不做别名折叠、不做中文标签匹配（扩别名属上游标注层职责）。
 */
enum class PosTag(val code: String, val label: String) {

    /** 名词：人 / 事 / 物 / 处所等名称。 */
    NOUN("n", "名词"),

    /** 动词：动作 / 行为 / 存在 / 变化。 */
    VERB("v", "动词"),

    /** 形容词：性质 / 状态描写。 */
    ADJECTIVE("adj", "形容词"),

    /** 副词：修饰动词 / 形容词，表示程度 / 范围 / 时间等。 */
    ADVERB("adv", "副词"),

    /** 代词：代替名词 / 数量词等。 */
    PRONOUN("pron", "代词"),

    /** 数词：数目 / 序数。 */
    NUMERAL("num", "数词"),

    /** 量词：计量单位。 */
    MEASURE("m", "量词"),

    /** 介词：引出时间 / 处所 / 对象等关系成分。 */
    PREPOSITION("prep", "介词"),

    /** 连词：连接词 / 短语 / 分句。 */
    CONJUNCTION("conj", "连词"),

    /** 助词：结构 / 时态 / 语气等附着成分。 */
    PARTICLE("part", "助词"),

    /** 叹词：独立使用的感叹 / 应答。 */
    INTERJECTION("interj", "叹词"),

    /** 拟声词：模拟声音。 */
    ONOMATOPOEIA("onoma", "拟声词");

    public companion object {

        /**
         * 词性键 → 枚举；归一（去空白、转小写）后比对代码。
         * 非法码 / `null` / 空串返回 `null`，由入口落拒绝态，不猜词性。
         */
        fun fromCode(raw: String?): PosTag? {
            val key = raw?.trim()?.lowercase() ?: return null
            if (key.isEmpty()) return null
            return values().firstOrNull { it.code == key }
        }
    }
}

/**
 * 单条待过滤义项：上游字典件把一条词条的每个意思落成一条本记录。
 *
 * @param posKey 词性键原始写法；归一后须落在 [PosTag] 封闭集内，否则整批拒绝并带本键名
 * @param text 释义正文；本件不裁剪、不归一文本（文本归一档位排序在 [DictSenseRanker]）
 * @param order 义项顺序号；同一批内唯一，重复即整批拒绝；输出按它升序稳定排列
 */
data class PosSense(
    val posKey: String,
    val text: String,
    val order: Int,
)

/**
 * 过滤过程事件留痕：提交 / 保留 / 剔除 / 降级逐条记录，成功态与降级态都带事件清单；
 * 字段为空列表表示该类未发生。
 */
sealed interface PosFilterEvent {

    /** 输入批次已进入过滤器；记录原始义项条数与白名单词性条数。 */
    data class Submitted(
        val inputCount: Int,
        val whitelistCount: Int,
    ) : PosFilterEvent

    /** 一条义项按白名单保留；记下顺序号与归一前词性键，供回源比对。 */
    data class Kept(
        val order: Int,
        val posKey: String,
    ) : PosFilterEvent

    /** 一条义项不在白名单内被剔除；记下顺序号、词性键与释义原文，不静默丢弃。 */
    data class Dropped(
        val order: Int,
        val posKey: String,
        val text: String,
    ) : PosFilterEvent

    /** 白名单无命中、整批降级展示全部；记下降级原因与展示条数。 */
    data class DowngradeApplied(
        val reason: String,
        val shownCount: Int,
    ) : PosFilterEvent
}

/**
 * 拒绝逐条记录：定位到出问题的顺序号 / 词性键，供上游核对脏数据；不猜意图、不降级成默认词性。
 */
data class PosFilterOffense(

    /** 非法类别：越界词性键 / 顺序号重复 / 白名单为空 / 输入为空，见 [Kind]。 */
    val kind: Kind,

    /** 出问题的顺序号；类别与顺序号无关时为 `null`。 */
    val order: Int?,

    /** 出问题的词性键原始写法；类别与词性键无关时为 `null`。 */
    val offendingKey: String?,

    /** 具体原因一句话，可直接回源核对。 */
    val reason: String,
) {

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    enum class Kind {

        /** 词性键归一后不在 [PosTag] 封闭集内。 */
        ILLEGAL_POS_KEY,

        /** 同一批内出现重复顺序号。 */
        DUPLICATE_ORDER,

        /** 白名单为空：未指定任何词性。 */
        EMPTY_WHITELIST,

        /** 输入义项列表为空：无释义可过滤。 */
        EMPTY_SENSES,
    }
}

/**
 * 词性过滤结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 三态互斥：
 * - [Filtered]：白名单至少命中一条，保留命中义项、剔除其余，带保留 / 剔除条数；
 * - [Downgraded]：白名单零命中，降级展示全部义项（非空），带降级原因；
 * - [Rejected]：白名单为空 / 输入为空 / 词性键越界 / 顺序号重复，整批拒绝，逐条带原因。
 */
sealed interface PosFilterResult {

    /**
     * 已过滤态：白名单至少命中一条；输出按顺序号升序稳定排列，不依赖 hash 序。
     *
     * @param senses 保留的义项清单；顺序即展示顺序
     * @param keptCount 保留条数，与 [senses] 长度一致
     * @param droppedCount 被剔除条数（白名单外义项）
     * @param whitelist 本次生效的白名单（重复条目已去重）
     * @param events 全过程留痕事件清单
     */
    data class Filtered(
        val senses: List<PosSense>,
        val keptCount: Int,
        val droppedCount: Int,
        val whitelist: List<PosTag>,
        val events: List<PosFilterEvent>,
    ) : PosFilterResult

    /**
     * 已降级态：白名单零命中，按口径展示全部义项，不返回空列表。
     *
     * @param senses 展示的全部义项；按顺序号升序稳定排列，必非空（空输入走 [Rejected]）
     * @param reason 降级原因：白名单无命中，展示全部
     * @param whitelist 本次未命中的白名单原文（重复条目已去重）
     * @param events 全过程留痕事件清单（含 [PosFilterEvent.DowngradeApplied]）
     */
    data class Downgraded(
        val senses: List<PosSense>,
        val reason: String,
        val whitelist: List<PosTag>,
        val events: List<PosFilterEvent>,
    ) : PosFilterResult

    /**
     * 拒绝态：输入不合法，整批不做过滤；逐条记下非法记录，交上游修正数据源。
     *
     * @param reason 整批拒绝原因概述
     * @param offenses 逐条非法记录清单（类别 / 顺序号 / 键名 / 原因）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<PosFilterOffense>,
    ) : PosFilterResult
}
