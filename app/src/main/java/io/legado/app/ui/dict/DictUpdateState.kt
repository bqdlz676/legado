package io.legado.app.ui.dict

/**
 * 词典包新旧版本比对的版本段模型、词条差异模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台与视图类型）。
 *
 * 为什么存在：阅读侧拿到一份新装词典包时，上层要回答「要不要提示更新、是不是版本倒退、差异多少条、
 * 输入版本串是否合法」。若用一个可空版本号加裸计数承载，空白串、段数超限、段值非数字、版本更低这些
 * 边界会藏进可空字段；本件把每个出口钉成 sealed 分支，消费方按态穷尽分支，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；段式解析、逐段数值比较与阈值闸的迁移规则见 [DictVersionComparator]。
 * 包启用集合与包间顺序归 [DictPackState] / [DictPackSwitcher]，查询结果缓存归 core 侧 `DictCachePolicy`，
 * 词库索引构建归 core 侧 `core/index`，本件不介入启用配置层与查询结果层。
 */

/**
 * 解析后的词典包版本：不可变段集，段按从高到低顺序排列，比较时缺段按 0 补齐，不保留原始展示串。
 *
 * @property segments 数值段序列，如 `1.10.3` 落成 `[1, 10, 3]`；为空即非法，非法版本不进本模型
 */
data class DictVersion(
    val segments: List<Long>,
) {
    /** 段数；供降级留痕判断「新版本段数少」。 */
    val segmentCount: Int get() = segments.size

    override fun toString(): String = segments.joinToString(".")
}

/**
 * 新旧词典包的词条差异计数：新增、下架、变更三类条数分开记，合计供提示阈值闸使用，计数不允许静默为 0 绕过。
 *
 * @property added 新版本相对旧版本新增的词条数
 * @property removed 新版本相对旧版本下架（旧有新无）的词条数
 * @property changed 新旧两侧都有但释义 / 词性等内容发生变更的词条数
 */
data class DictDiff(
    val added: Int,
    val removed: Int,
    val changed: Int,
) {
    /** 三类差异合计；提示阈值闸只看合计，单类条数仍由字段分别留痕。 */
    val total: Int get() = added + removed + changed
}

/**
 * 版本比对拒绝原因码：与 [DictUpdateState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class DictRejectReason {
    /** 版本串空白：去首尾空白后长度为 0（当前侧或新版本侧任一命中）。 */
    EMPTY_VERSION,

    /** 段数超上限：切分后的段数超过 [DictUpdateLimits.MAX_SEGMENT_COUNT]。 */
    SEGMENT_OVER_CAP,

    /** 段值非数字：某一段不是纯非负数字，或数值超出整数范围。 */
    SEGMENT_NOT_NUMERIC,
}

/**
 * 需提示降级的留痕原因码：数值更低与段数偏少分别记码，上层可按码决定提示口径。
 */
enum class DictDowngradeReason {
    /** 逐段数值比较后，新版本整体数值低于当前版本。 */
    LOWER_NUMERIC,

    /** 新版本段数少于当前版本；可能是版本串简写，也可能是导出裁剪，留痕交上层核对。 */
    FEWER_SEGMENTS,
}

/**
 * 版本比对状态机的全部出口；消费方按态穷尽分支，禁止把拒绝或降级读成 `null` 或静默兜底。
 */
sealed class DictUpdateState {

    /**
     * 有更新：新版本解析合法且逐段数值高于当前版本；差异计数全量回带，[prompt] 标识合计是否达到提示阈值。
     *
     * @property current 当前已装包版本
     * @property newer 待比对的新版本
     * @property diff 新增 / 下架 / 变更计数；低于阈值时 [prompt] 为 false 但计数仍原样回带，不静默
     * @property prompt 差异合计达到 [DictUpdateLimits.PROMPT_DIFF_THRESHOLD] 为 true，否则 false
     */
    data class UpdateAvailable(
        val current: DictVersion,
        val newer: DictVersion,
        val diff: DictDiff,
        val prompt: Boolean,
    ) : DictUpdateState()

    /**
     * 已最新：两侧版本逐段补齐后完全相同；差异计数不参与本态判定，版本相同即同包重出。
     *
     * @property version 两侧解析后一致的版本
     */
    data class UpToDate(val version: DictVersion) : DictUpdateState()

    /**
     * 需提示降级：新版本解析合法，但数值更低或段数偏少；不直接判拒绝，留痕原因交上层核对后再决定是否回退。
     *
     * @property current 当前已装包版本
     * @property newer 待比对的新版本
     * @property reasons 命中的降级原因清单；至少一条，不空表
     */
    data class DowngradeSuspect(
        val current: DictVersion,
        val newer: DictVersion,
        val reasons: List<DictDowngradeReason>,
    ) : DictUpdateState()

    /**
     * 拒绝：输入校验未过，不进入任何比对态；携带原因、人读说明与两侧原始版本串以便上层修正。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中的是当前侧还是新版本侧、哪一段
     * @property currentRaw 当前侧原始版本串（原样回带，未解析）
     * @property newerRaw 新版本侧原始版本串（原样回带，未解析）
     */
    data class Rejected(
        val reason: DictRejectReason,
        val message: String,
        val currentRaw: String,
        val newerRaw: String,
    ) : DictUpdateState()
}

/**
 * 状态机事件：发起一轮新旧版本比对，或复位回待比对态。
 */
sealed class DictUpdateEvent {

    /**
     * 用两侧原始版本串与词条差异计数发起一轮比对。
     *
     * @property currentRaw 当前已装包版本串
     * @property newerRaw 待比对新版本串
     * @property diff 词条差异计数，由上游词条集合扫描得到，本事件不重算
     */
    data class Compare(
        val currentRaw: String,
        val newerRaw: String,
        val diff: DictDiff,
    ) : DictUpdateEvent()

    /** 复位回待比对态；本件状态迁移无内部可变状态，复位由上层持有。 */
    object Reset : DictUpdateEvent()
}

/**
 * 阈值集中处：版本段数上限与提示差异阈值只在此处出现一次，改口径只改本对象，不在比较器与调用方散落魔法数。
 */
object DictUpdateLimits {

    /**
     * 单份版本串允许的最大段数。
     *
     * 兜底口径：`docs/落文-规格切片/` 各切片与 `docs/数据-词库格式与索引-20261202.md`（仅记 CompactDict
     * 运行时不变量与词条计数）均无版本段数上限条目；取 4——沿用主.次.修订.构建四段式量级，超出四段视为
     * 非规范版本串进拒绝态；规格补条目后回填此处并改单测夹具。
     */
    const val MAX_SEGMENT_COUNT: Int = 4

    /**
     * 触发更新提示所需的最小差异合计（新增 + 下架 + 变更）。
     *
     * 兜底口径：规格切片与词库格式件均无提示阈值条目；取 30——合计低于 30 条属小修订，首屏不打扰用户，
     * 但计数仍回带供详情页查看；达到及以上才弹更新提示。规格补条目后回填此处并改单测夹具。
     */
    const val PROMPT_DIFF_THRESHOLD: Int = 30
}
