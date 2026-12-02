package io.legado.app.ui.dict

/**
 * 词典按来源（内置 / 外置）分组展示的条目模型、分组模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台与视图类型）。
 *
 * 为什么存在：阅读侧可挂多个词典，上层需要回答「哪些随包自带、哪些是外置下载 / 导入、两组各有几本、
 * 哪些名称在两侧重名需要提示」。若用一个可空分组表加布尔承载，空组、跨源重名、id 空白、重复 id、
 * 条目数为负、条数失控这些边界会藏进可空字段；本件把每个出口钉成 sealed 分支，消费方按态穷尽分支，
 * 不读成 `null` 兜底，也不静默降级或静默丢条目。
 *
 * 〔分工〕本件只定义条目、分组、状态、事件与阈值；按来源分组、跨源同名冲突留痕、组内稳定排序与
 * 校验拒绝的纯规则见 [DictGroupMachine]。包间启用与优先级排序归 [DictPackSwitcher]，版本比较归
 * [DictVersionComparator]，释义内命中定位归 [DictHitLocator]，本件不介入启用顺序、版本链与查询结果层。
 */

/**
 * 词典来源封闭集：内置与外置两类，穷尽不可外扩；决定一条词典落进哪一组。
 */
enum class DictSource {

    /** 内置词典：随安装包自带（assets / 种子数据），不依赖按需下载。 */
    BUILTIN,

    /** 外置词典：按需下载或由用户导入，不在包体内。 */
    EXTERNAL,
}

/**
 * 一条词典在分组花名册里的事实快照：只携分组、排序与计数所需纯数据，不挂词库句柄、视图对象或查询结果。
 *
 * @property id 稳定标识；同一轮花名册内不可重复，不可为空白
 * @property name 展示名；去空白后不可为空，长度不超 [DictGroupLimits.MAX_NAME_LENGTH]
 * @property source 归属来源（内置 / 外置），决定落组
 * @property entryCount 词条条目数；不可为负
 */
data class DictGroupEntry(
    val id: String,
    val name: String,
    val source: DictSource,
    val entryCount: Int,
)

/**
 * 一个来源分组：成员已按组内排序口径排定；组键即 [source]，展示标签不参与定序。
 *
 * @property source 本组归属来源
 * @property members 本组词典成员，按归一名称字典序、平局按 id 字典序排列
 */
data class DictGroup(
    val source: DictSource,
    val members: List<DictGroupEntry>,
)

/**
 * 一对跨源同名冲突：归一名称同时出现在内置与外置两侧，逐对列出；冲突留痕但不阻断分组。
 *
 * @property normalizedName 归一后名称（去空白、小写）；两侧归一后全等
 * @property builtinId 内置侧冲突词典 id
 * @property externalId 外置侧冲突词典 id
 */
data class DictNameConflict(
    val normalizedName: String,
    val builtinId: String,
    val externalId: String,
)

/**
 * 拒绝原因码：与 [DictGroupState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class DictGroupRejectReason {

    /** 空输入：待分组条目清单本身为空。 */
    EMPTY_INPUT,

    /** id 空白：去空白后 id 长度为 0。 */
    BLANK_ID,

    /** id 重复：同一轮花名册出现两个及以上相同 id。 */
    DUPLICATE_ID,

    /** 名称为空：去空白后名称长度为 0。 */
    EMPTY_NAME,

    /** 名称超上限：去空白后名称长度超 [DictGroupLimits.MAX_NAME_LENGTH]。 */
    NAME_TOO_LONG,

    /** 条目数为负：entryCount 小于 0。 */
    NEGATIVE_ENTRY_COUNT,

    /** 词典数超上限：花名册条数超 [DictGroupLimits.MAX_DICT_COUNT]。 */
    OVER_CAP,
}

/**
 * 分组状态机的全部出口；消费方按态穷尽分支，禁止把空集读成 `null` 或静默兜底。
 */
sealed class DictGroupState {

    /** 初始 / 复位态：尚无任何词典花名册。 */
    object Idle : DictGroupState()

    /**
     * 已分组：内置、外置两源均非空且无跨源同名冲突；两组成员均已排定。
     *
     * @property groups 来源分组清单，组间次序固定为内置在前、外置在后
     * @property builtinCount 内置组成员数
     * @property externalCount 外置组成员数
     * @property totalEntryCount 全部成员条目数汇总（两组条目数之和）
     */
    data class Grouped(
        val groups: List<DictGroup>,
        val builtinCount: Int,
        val externalCount: Int,
        val totalEntryCount: Int,
    ) : DictGroupState()

    /**
     * 单组：花名册只含一类来源，另一组为空；不为空组占位出组。
     *
     * @property group 唯一非空分组
     * @property count 组成员数
     * @property totalEntryCount 本组条目数汇总
     */
    data class SingleGroup(
        val group: DictGroup,
        val count: Int,
        val totalEntryCount: Int,
    ) : DictGroupState()

    /**
     * 同名冲突：两源均非空且存在跨源同名词典；冲突逐对列出但不阻断分组，分组结果照常产出。
     *
     * @property groups 来源分组清单，成员已排定
     * @property builtinCount 内置组成员数
     * @property externalCount 外置组成员数
     * @property totalEntryCount 全部成员条目数汇总
     * @property conflicts 跨源同名冲突对清单；按归一名称、内置 id、外置 id 字典序排定
     */
    data class Conflicted(
        val groups: List<DictGroup>,
        val builtinCount: Int,
        val externalCount: Int,
        val totalEntryCount: Int,
        val conflicts: List<DictNameConflict>,
    ) : DictGroupState()

    /**
     * 拒绝：输入校验未过，不进入任何分组态；携带原因码、人读说明与被拒原始清单。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中的是哪个 id / 名称 / 计数
     * @property rejected 被拒原始条目清单，原样回带以便上层修正
     */
    data class Rejected(
        val reason: DictGroupRejectReason,
        val message: String,
        val rejected: List<DictGroupEntry>,
    ) : DictGroupState()
}

/**
 * 分组事件：整轮花名册重建，或复位。事件只携原始条目，归一与分组在机器内完成。
 */
sealed class DictGroupEvent {

    /** 用一批词典条目重建整轮分组。 */
    data class Group(val entries: List<DictGroupEntry>) : DictGroupEvent()

    /** 复位回 [DictGroupState.Idle]。 */
    object Reset : DictGroupEvent()
}

/**
 * 阈值集中处：词典条数上限与名称长度上限只在此处出现一次，改口径只改本对象，不在机器与调用方散落魔法数。
 *
 * 〔规格出处〕`docs/落文-规格切片/` 各切片与 `docs/数据-词库格式与索引-20261202.md` 均无
 * 分组词典条数 / 展示名长度条目；下列数值为边界兜底，取值理由见交付报告 §交付。
 */
object DictGroupLimits {

    /**
     * 一轮分组可受理的词典条数上限；超出落 [DictGroupRejectReason.OVER_CAP]，不静默截断分组。
     *
     * 兜底口径：对齐 ui/dict 侧单轮展示量级（[DictHitLimits.MAX_HIT_COUNT] 与
     * `SenseExpandLimits.MAX_SENSE_COUNT` 同档 20）；花名册失控式灌入交由上层分页收敛，
     * 内核不在分组时静默丢条目；规格补条目后回填此处并改单测夹具。
     */
    const val MAX_DICT_COUNT: Int = 20

    /**
     * 词典展示名允许的最大字符数（UTF-16 码元计）；超出落 [DictGroupRejectReason.NAME_TOO_LONG]。
     *
     * 兜底口径：对齐 core 侧候选名 `core/src/main/java/io/legado/app/core/dict/DictCandidateState.kt:32`
     * `MAX_NAME_LENGTH = 60`；展示名在首屏卡片一行内可读，超长名称不截断、不猜意图。
     */
    const val MAX_NAME_LENGTH: Int = 60
}
