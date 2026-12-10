package io.legado.app.ui.card

/**
 * WB143 · 卡片底部元信息行状态机模型（ui/card 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「来源 / 字数 / 时间三字段按可用宽度取舍显示顺序、超宽整体省略最低优先级
 * 字段、单字段仍超宽按字符截断并回报省略 / 截断数量」的快照与事件；不挂 Compose、不读字体度量、
 * 不画分隔符与省略号（归宿主接线层）。正文折叠归 [CardFoldMachine]，分享图水印避让归
 * [ShareWatermarkPlacer]，点击 / 长按交互归 [CardPressMachine]，本件不重叠。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*（同包类型可引用），
 * 普通 JVM 单测可直接构造与断言。
 */

/** 元信息行阈值常量集中处；上层只引用本对象，不在实现里散落魔法数。 */
object CardMetaBudget {

    /**
     * 单个字符所占宽度单位。
     *
     * 锚规格：`docs/落文-规格切片/切片-25-卡片设计规格.md:48`「出处 10sp 石青横排」、
     * 同文件 :30「预览 10sp 石青」——元信息行字段对齐 10sp 次级标注口径；规格未给元信息行
     * 像素宽度与逐字符度量。兜底取值：纯 JVM 状态机不持有 Paint / 字形表，无法逐字形测宽，
     * 按等宽字符槽估算，一字符 = 1 单位；B 段接线层可把单位换算成真实 10sp 字形宽。
     */
    const val UNIT_PER_CHAR: Int = 1

    /**
     * 相邻两字段之间分隔符所占宽度单位。
     *
     * 锚规格：`docs/落文-规格切片/切片-25-卡片设计规格.md:36` 搜索结果卡「作者·年份 10sp 石青」，
     * 字段间用间隔号「·」；规格未给该间隔号宽度。兜底取值：按一个字符槽计 = 1 单位，
     * 渲染层画「·」时按实际字形宽换算。
     */
    const val SEPARATOR_UNITS: Int = 1

    /**
     * 单条元信息行允许上屏的字段数上限。
     *
     * 取值依据：字段类型为封闭集三档——来源 [MetaFieldType.SOURCE]、字数 [MetaFieldType.WORD_COUNT]、
     * 时间 [MetaFieldType.TIME]，上限即类型集大小 3；超出类型集的字段不进入本状态机。
     */
    const val MAX_FIELDS: Int = 3

    /**
     * 截断时追加在保留文本后的省略标记。
     *
     * 兜底取值：规格切片-25 未给元信息行省略号字形；沿用仓内既有截断口径
     * （`app/src/main/java/io/legado/app/ui/card/TopicMarxCard.kt:358`「超过 6 字截断前五字加省略号」），
     * 用单字符「…」；标记本身的宽度未计入字符预算，由接线层按字形补足。
     */
    const val ELLIPSIS: String = "…"
}

/**
 * 元信息行字段类型封闭集；顺序即同优先级下的固定显示次序（来源 → 字数 → 时间）。
 *
 * @property typeOrder 类型次序，越小越靠前；仅在优先级相同时参与排序，保证结果确定、不依赖 hash 序。
 */
enum class MetaFieldType(val typeOrder: Int) {

    /** 来源字段：书源 / 章节出处 / 作者归属等来源标注。 */
    SOURCE(0),

    /** 字数字段：章节字数 / 全书字数等数量标注。 */
    WORD_COUNT(1),

    /** 时间字段：发布时间 / 更新时间 / 年份等时间标注。 */
    TIME(2),
}

/**
 * 元信息行候选字段（不可变纯数据；排布器只读它，不回写）。
 *
 * @property type 字段类型，封闭集三档之一；同类型重复进入集合落 [MetaRejectReason.DUPLICATE_TYPE]。
 * @property text 字段文案；空串或纯空白落 [MetaRejectReason.BLANK_TEXT]。
 * @property priority 排布优先级，越大越优先保留；同优先级按 [MetaFieldType.typeOrder] 定序。
 */
data class MetaField(
    val type: MetaFieldType,
    val text: String,
    val priority: Int,
)

/** 拒绝原因码；四类非法输入各占一档，不共用一条笼统失败，边界 sealed 带原因不静默。 */
enum class MetaRejectReason {

    /** 候选字段集为空；没有任何可上屏字段，不允许出空占位行。 */
    EMPTY_FIELD_SET,

    /** 字段类型重复；封闭集每档至多一个字段，重复无法稳定定序。 */
    DUPLICATE_TYPE,

    /** 可用宽度非正（≤0）；宽度必须为正整数，否则无从取舍与截断。 */
    NON_POSITIVE_WIDTH,

    /** 字段文本为空（空串或纯空白）；空白文案不允许占位上屏。 */
    BLANK_TEXT,
}

/**
 * 元信息行排布结论（sealed 三分支；拒绝态带原因码与非空定位说明，禁 null 兜底）。
 *
 * 上层 `when(state)` 须穷尽三分支，不允许把任一结论读成默认全显或空占位。
 */
sealed class CardMetaState {

    /**
     * 已排布：字段在可用宽度内完整上屏，未发生单字段截断。
     *
     * @property displayed 实际显示字段清单，已按优先级降序、同优先级按类型序排定。
     * @property omittedCount 因整体超宽被省略的最低优先级字段数；未省略为 0，禁静默缺省。
     */
    data class Arranged(
        val displayed: List<MetaField>,
        val omittedCount: Int,
    ) : CardMetaState()

    /**
     * 已截断：最高优先级字段单独仍超宽，按字符截断后上屏；其余字段整体省略。
     *
     * @property field 被截断字段（保留原始完整文案，截断结果见 [truncatedText]）。
     * @property retainedChars 保留字符数（截断后、追加省略标记前的前缀长度）。
     * @property droppedChars 被截掉的字符数 = 原文长度 − [retainedChars]，显式回报不静默。
     * @property omittedCount 与该截断字段同批被整体省略的字段数。
     * @property truncatedText 保留前缀 + [CardMetaBudget.ELLIPSIS] 的最终上屏文案。
     */
    data class Truncated(
        val field: MetaField,
        val retainedChars: Int,
        val droppedChars: Int,
        val omittedCount: Int,
        val truncatedText: String,
    ) : CardMetaState()

    /**
     * 拒绝：输入未通过校验，未产出显示清单；改输入后可直接重试，不抛裸异常、不补默认值。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     */
    data class Rejected(
        val reason: MetaRejectReason,
        val detail: String,
    ) : CardMetaState()
}

/**
 * 元信息行事件：状态机唯一入口；宿主只发事件、不直接改 [CardMetaState]。
 * 归约规则见 [CardMetaPlanner]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface CardMetaEvent {

    /**
     * 布局请求：携带候选字段集与本行可用宽度；先校验合法性，再按优先级与类型序取舍排布。
     *
     * @param fields 候选字段；空集、类型重复、文本空白各落对应拒绝态。
     * @param availableWidth 本行可用宽度（字符宽度单位）；≤0 落 [MetaRejectReason.NON_POSITIVE_WIDTH]。
     */
    data class Layout(
        val fields: List<MetaField>,
        val availableWidth: Int,
    ) : CardMetaEvent
}
