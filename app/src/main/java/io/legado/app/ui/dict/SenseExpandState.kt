package io.legado.app.ui.dict

/**
 * 释义分块展开的义项块模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰 Compose 与富文本解析）。
 *
 * 为什么存在：一条词条的释义由若干义项块（释义 + 例句 + 出处 + 图块）拼成，展开 / 折叠是
 * 释义内部的分块可见性状态，与 WB03 查词链路（键入 → 取候选 → 命中）正交。若用一个布尔
 * 加可空集合承载，越界、超量、空义项、失败这些边界会藏进可空字段；本件把每个出口钉成
 * sealed 分支，消费方按态穷尽分支，不许读成 `null` 兜底，也不许静默降级。
 *
 * 〔分工〕本件只定义状态、事件与阈值；迁移规则见 [SenseExpandMachine]。富文本块切分与图片
 * 解析归既有 `DictRichContent`，本件不解析、不引用其块类型。
 */

/**
 * 单个义项块的展示事实快照：只携展开态判定所需的纯数据，不挂富文本段、视图对象或词典源引用。
 *
 * @property senseIndex 义项号（0 起，与 [SenseExpandState.blocks] 下标一致）
 * @property exampleCount 该义项例句条数；例句折叠随义项联动，本字段只供展示计数
 * @property sourceCount 该义项出处条数
 * @property hasImage 该义项是否含图块
 */
data class SenseBlock(
    val senseIndex: Int,
    val exampleCount: Int,
    val sourceCount: Int,
    val hasImage: Boolean,
)

/**
 * 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class SenseExpandReasonCode {
    /** 空闲：初始态 / 复位后，无词面、无义项。 */
    IDLE,

    /** 空义项：词面有效但义项清单为空，进空态提示，不伪装成命中。 */
    EMPTY,

    /** 全部折叠：已展开集为空。 */
    ALL_COLLAPSED,

    /** 部分展开：已展开集非空且未覆盖全部义项；[SenseExpandState.PartiallyExpanded.capped] 标截断。 */
    PARTIAL,

    /** 全部展开：已展开集覆盖全部义项。 */
    FULL,

    /** 超量拒绝：义项总数超 [SenseExpandLimits.MAX_SENSE_COUNT]，显式拒绝进入展开态。 */
    REJECTED,

    /** 失败：释义装配 / 回包异常，带细分失败码与说明。 */
    FAILED,
}

/**
 * 失败细分码：释义展开链路中的可归类出口；未归类落 [OTHER] 并在原因说明里交代细节。
 */
enum class SenseExpandFailureCode {
    /** 释义内容不可装配（缺字段 / 结构不符）。 */
    CONTENT_ERROR,

    /** 其余未归类失败。 */
    OTHER,
}

/**
 * 释义展开集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object SenseExpandLimits {

    /**
     * 默认展开义项数：切词条后首义项展开、其余折叠。
     * 锚 `docs/落文-规格切片/切片-02-气泡协议.md:21`：字卡 headline 先出「义项 1」，
     * detail 区才是「全义项 + 说文 + 古籍用例」，即首条先见、其余按需展开。
     */
    const val DEFAULT_EXPANDED_COUNT: Int = 1

    /**
     * 义项总数硬上限：超出落 [SenseExpandState.Rejected] 显式拒绝，不静默截断义项。
     * 兜底取值：规格未给义项条数；半屏 Sheet 最大高度为屏幕 ×60%
     * （`docs/落文-规格切片/切片-11-半屏Sheet.md:18`），一屏可浏览义项块有限，按半屏
     * 可承载量兜底 20；超此数交上层提示拆分查看，不在本状态机内硬塞。
     */
    const val MAX_SENSE_COUNT: Int = 20

    /**
     * 全展开软截断：义项数超此值时全展开只铺开前 N 个并标
     * [SenseExpandState.PartiallyExpanded.capped]，不一次性铺满整屏。
     * 兜底取值：规格未给全展开条数；按半屏同屏舒适阅读密度兜底 5，超出部分保留折叠待逐块展开。
     */
    const val EXPAND_ALL_CAP: Int = 5
}

/**
 * 释义展开状态（sealed 七态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface SenseExpandState {

    /** 当前词面；空闲 / 未带词面的态为空串。 */
    val headword: String

    /** 义项块清单；拒绝态 / 空闲态为空列表。 */
    val blocks: List<SenseBlock>

    /** 已展开义项号集（下标口径）；折叠态为空集。 */
    val expanded: Set<Int>

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: SenseExpandReasonCode

    /**
     * 某义项的例句是否可见：例句折叠随义项联动——义项展开则例句可见，义项折叠则例句一并折叠，
     * 不存独立的例句折叠态，避免例句与义项可见性错位。
     *
     * @param senseIndex 义项号
     * @return `true` 表示该义项例句随块展开可见
     */
    fun examplesVisible(senseIndex: Int): Boolean = senseIndex in expanded

    /** 空闲：初始态 / 复位后，无词面、无义项、无在途装配。 */
    data object Idle : SenseExpandState {
        override val headword: String = ""
        override val blocks: List<SenseBlock> = emptyList()
        override val expanded: Set<Int> = emptySet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.IDLE
    }

    /**
     * 空义项：词面有效但义项清单为空；进空态提示，不伪装成命中，也不回退到模糊义项。
     *
     * @property headword 归一后的词面
     * @property reason 空态原因说明，供上层提示该词条无可用释义
     */
    data class Empty(
        override val headword: String,
        val reason: String,
    ) : SenseExpandState {
        override val blocks: List<SenseBlock> = emptyList()
        override val expanded: Set<Int> = emptySet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.EMPTY
    }

    /**
     * 全部折叠：已展开集清空，义项块只留标题可见。
     *
     * @property headword 当前词面
     * @property blocks 义项块清单（未展开不代表已丢弃）
     */
    data class AllCollapsed(
        override val headword: String,
        override val blocks: List<SenseBlock>,
    ) : SenseExpandState {
        override val expanded: Set<Int> = emptySet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.ALL_COLLAPSED
    }

    /**
     * 部分展开：已展开集非空且未覆盖全部义项。
     *
     * @property headword 当前词面
     * @property blocks 义项块清单
     * @property expanded 已展开义项号集
     * @property capped `true` 表示全展开受 [SenseExpandLimits.EXPAND_ALL_CAP] 软截断，
     * 只铺开前 N 个；截断已显式标记，不静默丢义项
     */
    data class PartiallyExpanded(
        override val headword: String,
        override val blocks: List<SenseBlock>,
        override val expanded: Set<Int>,
        val capped: Boolean,
    ) : SenseExpandState {
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.PARTIAL
    }

    /**
     * 全部展开：已展开集覆盖全部义项块。
     *
     * @property headword 当前词面
     * @property blocks 义项块清单
     */
    data class FullyExpanded(
        override val headword: String,
        override val blocks: List<SenseBlock>,
    ) : SenseExpandState {
        override val expanded: Set<Int> = blocks.map { it.senseIndex }.toSet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.FULL
    }

    /**
     * 超量拒绝：义项总数超 [SenseExpandLimits.MAX_SENSE_COUNT]；记录总数，不进入展开态，
     * 也不静默保留前若干义项冒充正常词条。
     *
     * @property headword 当前词面
     * @property totalCount 触发拒绝的义项总数
     * @property reason 超量原因说明，带上限数值
     */
    data class Rejected(
        override val headword: String,
        val totalCount: Int,
        val reason: String,
    ) : SenseExpandState {
        override val blocks: List<SenseBlock> = emptyList()
        override val expanded: Set<Int> = emptySet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.REJECTED
    }

    /**
     * 失败：释义装配 / 回包异常。
     *
     * @property headword 当前词面；无在途词面时为空串
     * @property blocks 失败前已携义项块；无则空列表
     * @property failureCode 细分失败类别
     * @property reason 可展示的失败说明；不把异常上抛给状态机调用方
     */
    data class Failed(
        override val headword: String,
        override val blocks: List<SenseBlock>,
        val failureCode: SenseExpandFailureCode,
        val reason: String,
    ) : SenseExpandState {
        override val expanded: Set<Int> = emptySet()
        override val reasonCode: SenseExpandReasonCode = SenseExpandReasonCode.FAILED
    }
}

/**
 * 释义展开事件（sealed 八类：加载词条、展开、折叠、切换、全展开、全折叠、复位、失败回包）。
 */
sealed interface SenseExpandEvent {

    /**
     * 加载 / 切换词条：携带词面与义项块清单；进入默认策略（首义项展开、其余折叠）。
     *
     * @property headword 词面
     * @property blocks 义项块清单；空清单落空义项态
     */
    data class LoadWord(val headword: String, val blocks: List<SenseBlock>) : SenseExpandEvent

    /** 展开指定义项；已展开则幂等无操作，不重复入集。 */
    data class ExpandSense(val senseIndex: Int) : SenseExpandEvent

    /** 折叠指定义项；已折叠则幂等无操作。 */
    data class CollapseSense(val senseIndex: Int) : SenseExpandEvent

    /** 切换指定义项展开态：已展开则折叠，未展开则展开。 */
    data class ToggleSense(val senseIndex: Int) : SenseExpandEvent

    /** 全展开：义项数超软截断只铺开前 N 个并标截断。 */
    data object ExpandAll : SenseExpandEvent

    /** 全折叠：清空已展开集，回到全部折叠态。 */
    data object CollapseAll : SenseExpandEvent

    /** 复位：回到空闲态，清空词面与义项清单。 */
    data object Reset : SenseExpandEvent

    /**
     * 释义装配失败回包：落失败态，保留当前词面与已携义项块。
     *
     * @property failureCode 细分失败类别
     * @property reason 失败说明
     */
    data class LoadFailed(val failureCode: SenseExpandFailureCode, val reason: String) : SenseExpandEvent
}
