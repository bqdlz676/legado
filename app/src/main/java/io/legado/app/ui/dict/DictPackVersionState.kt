package io.legado.app.ui.dict

/**
 * 词典包安装裁决的版本段模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台与视图类型）。
 *
 * 为什么存在：上层拿到一份待安装词典包时，要回答「能不能装、是不是版本倒退、是否同包重出、
 * 预发 / 正式标记怎么算」。若用可空版本号加布尔承载，段数不足、段值非数字、段值超限、空段、
 * 主段为负、版本串超长这些边界会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态
 * 穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；解析、逐段数值比较与裁决规则见 [DictPackVersionDecider]。
 * 包启用集合与包间优先级归 [DictPackSwitcher] / [DictPackState]，查询结果缓存归 core 侧
 * `DictCachePolicy`，词库索引构建归 core 侧 `core/index`；本件不介入启用配置层与查询结果层。
 */

/**
 * 候选包相对已装包的概念序：只描述主序（主 / 次 / 修订三段数值）高低，不携带安装去向。
 */
enum class DictPackVersionOrder {
    /** 候选主序高于已装包。 */
    NEWER,

    /** 候选与已装包主序一致（构建标记存在性另裁）。 */
    SAME,

    /** 候选主序低于已装包。 */
    OLDER,
}

/**
 * 安装裁决出口类别：可安装 / 降级拒绝 / 同版本跳过 / 概念序分支；只描述去向，不携词典源句柄。
 */
enum class DictPackVersionVerdict {
    /** 可安装：候选主序严格高于已装包，允许作为升级安装。 */
    INSTALLABLE,

    /** 降级拒绝：候选主序低于已装包，拒绝回退安装；两端规范化版本串随状态回带留痕。 */
    DOWNGRADE_REJECTED,

    /** 同版本跳过：主 / 次 / 修订一致且构建标记存在性一致，跳过重复安装。 */
    SAME_VERSION_SKIP,

    /**
     * 概念序分支：主 / 次 / 修订一致，仅构建标记存在性不同；按「无标记正式版高于带标记预发版」
     * 的概念序裁决，方向由 [DictPackVersionState.Adjudicated.order] 回带，交上层决定是否安装。
     */
    CONCEPTUAL_ASCENDING,
}

/**
 * 版本串拒绝原因码：与 [DictPackVersionState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜原因。
 */
enum class DictPackVersionRejectReason {
    /** 段数不足：版本串去空白后为空，连主版本段都没有。 */
    FEWER_SEGMENTS,

    /** 段数超上限：核心段数超过 [DictPackVersionLimits.MAX_SEGMENT_COUNT]。 */
    SEGMENT_COUNT_OVER_CAP,

    /** 段含非数字：某一段出现负号以外的字母 / 符号，或非主段出现负号。 */
    SEGMENT_NOT_NUMERIC,

    /** 段超上限数值：某一段数值超过 [DictPackVersionLimits.MAX_SEGMENT_VALUE]。 */
    SEGMENT_OVER_CAP,

    /** 段为空：连续点号、首尾点号导致某一段是空串。 */
    EMPTY_SEGMENT,

    /** 主段为负：主版本号带负号，版本域约定段值非负。 */
    NEGATIVE_MAJOR,

    /** 版本串超长：原始版本串长度超过 [DictPackVersionLimits.MAX_VERSION_LENGTH]。 */
    VERSION_TOO_LONG,
}

/**
 * 解析后的词典包版本：主 / 次 / 修订三段数值 + 可选构建标记；不可变，比较时缺段按 0 补齐。
 *
 * @property major 主版本号；首段数值，不可为负
 * @property minor 次版本号；缺段补 0
 * @property patch 修订号；缺段补 0
 * @property marker 构建标记文本（不含前导 `-` / `+`）；`null` 表示正式版无标记，标记内容不参与主序
 * @property normalized 规范化版本串，如 `1.10.3` 或 `1.10.3-beta`，供留痕与复算
 */
data class DictPackVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val marker: String?,
    val normalized: String,
)

/**
 * 版本裁决集中阈值：段数上限、段内数值上限、版本串长度上限只在此处出现一次，
 * 改口径只改本对象，不在解析器与调用方散落魔法数。
 */
object DictPackVersionLimits {

    /**
     * 核心段数上限。
     *
     * 兜底口径：`docs/数据-词库格式与索引-20261202.md` 仅记 CompactDict 运行时不变量与词条计数，
     * `docs/落文-规格切片/` 各切片无词典包版本段数条目；取 4——沿用主.次.修订.附加段四段式量级，
     * 超出四段视为非规范版本串进拒绝态；规格补条目后回填此处并改单测夹具。
     */
    const val MAX_SEGMENT_COUNT: Int = 4

    /**
     * 单段数值上限。
     *
     * 兜底口径：规格切片与词库格式件均无段值上限条目；取 1_000_000——常规语义版本段值在个位至
     * 千位量级，超百万多为导出串异常或串位错位，按非法拒绝；B 段按真实词典包版本样本复核后回改。
     */
    const val MAX_SEGMENT_VALUE: Long = 1_000_000L

    /**
     * 版本串长度上限（字符）。
     *
     * 兜底口径：规格无版本串长度条文；取 64——常规 `主.次.修订[-标记]` 形态远短于此，超 64 字符
     * 多为串被拼入相邻元数据，按非法拒绝；规格补条目后回填此处并改单测夹具。
     */
    const val MAX_VERSION_LENGTH: Int = 64
}

/**
 * 版本裁决状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface DictPackVersionState {

    /**
     * 待裁决：复位后的初始态，不携带任何版本串；裁决发起前的空出口，不伪装成已裁决或拒绝。
     */
    object Idle : DictPackVersionState

    /**
     * 已裁决：两侧版本串均合法，给出裁决去向、概念序与两端规范化版本串。
     *
     * @property installed 已装包解析版本
     * @property candidate 待安装包解析版本
     * @property verdict 裁决去向
     * @property order 候选相对已装的概念序
     * @property installedNormalized 已装端规范化版本串（原样回带）
     * @property candidateNormalized 候选端规范化版本串（原样回带）
     */
    data class Adjudicated(
        val installed: DictPackVersion,
        val candidate: DictPackVersion,
        val verdict: DictPackVersionVerdict,
        val order: DictPackVersionOrder,
        val installedNormalized: String,
        val candidateNormalized: String,
    ) : DictPackVersionState

    /**
     * 拒绝：输入校验未过，不进入任何裁决态；携带原因码、人读说明与两侧原始版本串以便上层修正。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一侧、哪一段与阈值口径
     * @property installedRaw 已装端原始版本串（原样回带，未解析）
     * @property candidateRaw 候选端原始版本串（原样回带，未解析）
     */
    data class Rejected(
        val reason: DictPackVersionRejectReason,
        val message: String,
        val installedRaw: String,
        val candidateRaw: String,
    ) : DictPackVersionState
}

/**
 * 状态机事件：发起一轮安装裁决，或复位回待裁决态。
 */
sealed interface DictPackVersionEvent {

    /**
     * 用两侧原始版本串发起一轮安装裁决。
     *
     * @property installedRaw 已装包版本串
     * @property candidateRaw 待安装包版本串
     */
    data class Adjudicate(
        val installedRaw: String,
        val candidateRaw: String,
    ) : DictPackVersionEvent

    /** 复位回待裁决态；本件状态迁移无内部可变状态，复位由上层持有。 */
    object Reset : DictPackVersionEvent
}
