package io.legado.app.ui.discover

/**
 * FU-250 发现页六类卡（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔六类〕[CardKind] 封闭六类：今日 / 人物 / 地点 / 典故 / 书籍 / 专题。
 * 〔空态口径〕每一类都必须有「空态卡」占位（不是不显示），保证手卷长度稳定；
 * 数据缺失时该卡 [SixCardSlot.interaction] 落 [CardSlotInteraction.EMPTY]，槽位不摘除。
 *
 * 〔依赖〕规格要求依赖 FU-202 卡片容器行为；工作树核查：FU-202 契约
 * `CardHostState(kind, expanded, loading, error)` 尚无交付件（仅丙-3 端口规格在册，
 * 标「需补接缝」），故本件留只读适配壳 [CardContainerBehaviorAdapter]，
 * 默认 [MissingCardContainerAdapter] 标依赖缺失；不造演示数据，待 FU-202 落地后由装配层替换。
 */

/** 六类卡封闭枚举；顺序即手卷排布顺序。 */
enum class CardKind {
    /** 今日推荐。 */
    TODAY,

    /** 人物。 */
    PERSON,

    /** 地点。 */
    PLACE,

    /** 典故。 */
    ALLUSION,

    /** 书籍。 */
    BOOK,

    /** 专题。 */
    TOPIC,
}

/** 单卡交互 / 降级态（对齐卡片契约七态口径的本子集，纯 JVM）。 */
enum class CardSlotInteraction {
    /** 常态可点。 */
    IDLE,

    /** 骨架加载中。 */
    LOADING,

    /** 空态占位卡：槽位保留，文案提示暂无。 */
    EMPTY,

    /** 降级错误卡。 */
    ERROR,

    /** 禁用终态。 */
    DISABLED,
}

/**
 * 单卡槽位快照。
 *
 * @param kind 卡类别。
 * @param title 卡标题；空态卡给空态占位标题。
 * @param subtitle 副标题 / 题注；无内容为空串。
 * @param interaction 当前交互 / 降级态。
 */
data class SixCardSlot(
    val kind: CardKind,
    val title: String,
    val subtitle: String,
    val interaction: CardSlotInteraction,
)

/**
 * 六类卡不可变快照。
 *
 * @param cards 六类槽位；键集恒等于 [CardKind.entries]，缺类以空态卡补齐。
 * @param phase 手卷装载阶段（与 [ScrollHostState.phase] 同口径）。
 * @param error 失败原因；非失败态为 null。
 */
data class SixCardState(
    val cards: Map<CardKind, SixCardSlot>,
    val phase: ScrollPhase,
    val error: String?,
)

/** 六类卡事件封闭集合。 */
sealed interface SixCardAction {

    /** 重新装载六类卡。 */
    data object Reload : SixCardAction

    /** 选中某类卡。 */
    data class Select(val kind: CardKind) : SixCardAction

    /** 装载成功：按类别回填；未覆盖到的类别保留空态卡。 */
    data class Loaded(val cards: List<SixCardSlot>) : SixCardAction

    /** 装载失败：登记原因，落失败态。 */
    data class Failed(val message: String) : SixCardAction
}

/**
 * FU-202 卡片容器行为适配口（依赖缺失壳）。
 *
 * 〔依赖缺失〕FU-202 未交付：工作树 `app/src/main/java` / `core/src/main/java` 查无
 * `CardHostState(kind, expanded, loading, error)` 实现件。本口只声明只读适配面，
 * 不接真实容器行为、不造数据；[available] 恒 false 直至 FU-202 落地替换。
 */
interface CardContainerBehaviorAdapter {

    /** 真实容器行为是否已接入；缺失期恒 false。 */
    val available: Boolean

    /** 适配面描述（含依赖缺失标记），供装配层 / 测试回查。 */
    fun describe(): String
}

/** 缺失期默认壳：只读、无副作用、不持有容器实例。 */
object MissingCardContainerAdapter : CardContainerBehaviorAdapter {
    override val available: Boolean = false

    override fun describe(): String =
        "依赖缺失：FU-202 卡片容器行为未交付，仅留只读适配壳，待接缝落地后替换"
}

/**
 * 六类卡状态持有与副作用登记。
 *
 * 纪律：不持 View、不 startActivity；六类槽位在任何阶段都齐全（空态卡占位），
 * 不允许某一类整卡摘除导致手卷长度抖动。
 */
class SixCardStore(
    private val cardContainer: CardContainerBehaviorAdapter = MissingCardContainerAdapter,
) {
    private val cards: MutableMap<CardKind, SixCardSlot> = CardKind.entries.associateWith { kind ->
        SixCardSlot(
            kind = kind,
            title = kind.defaultEmptyTitle(),
            subtitle = "",
            interaction = CardSlotInteraction.EMPTY,
        )
    }.toMutableMap()
    private var phase: ScrollPhase = ScrollPhase.EMPTY
    private var error: String? = null

    /** 当前不可变快照。 */
    val state: SixCardState
        get() = SixCardState(cards = cards.toMap(), phase = phase, error = error)

    /** 事件收口。 */
    fun dispatch(action: SixCardAction) {
        when (action) {
            SixCardAction.Reload -> {
                phase = ScrollPhase.LOADING
                error = null
            }
            is SixCardAction.Select -> {
                // 选中只记结论；跳转 / 弹层归装配层，Host 不做路由。
            }
            is SixCardAction.Loaded -> {
                action.cards.forEach { slot ->
                    cards[slot.kind] = slot
                }
                phase = ScrollPhase.READY
                error = null
            }
            is SixCardAction.Failed -> {
                phase = ScrollPhase.ERROR
                error = action.message
            }
        }
    }

    /** 取某一类槽位；恒不返回 null（缺类补空态卡）。 */
    fun cardOf(kind: CardKind): SixCardSlot = cards.getValue(kind)

    /** 六类空态卡是否全部在位（占位不摘除）。 */
    fun allEmptySlotsPresent(): Boolean =
        CardKind.entries.all { kind -> cards[kind] != null }

    /** 统计当前处于空态的卡类数。 */
    fun emptySlotCount(): Int =
        cards.values.count { it.interaction == CardSlotInteraction.EMPTY }

    /** FU-202 适配面是否已接真实容器；缺失期 false。 */
    fun containerAvailable(): Boolean = cardContainer.available

    /** 适配面描述回读。 */
    fun containerDescription(): String = cardContainer.describe()

    /** 三态落点：无数据（初始或结果为空）。 */
    fun isEmpty(): Boolean = phase == ScrollPhase.EMPTY

    /** 三态落点：加载中。 */
    fun isLoading(): Boolean = phase == ScrollPhase.LOADING

    /** 三态落点：失败。 */
    fun isFailed(): Boolean = phase == ScrollPhase.ERROR

    /** 最近失败原因。 */
    fun currentError(): String? = error

    private fun CardKind.defaultEmptyTitle(): String = when (this) {
        CardKind.TODAY -> "今日暂无内容"
        CardKind.PERSON -> "暂无人物推荐"
        CardKind.PLACE -> "暂无地点推荐"
        CardKind.ALLUSION -> "暂无典故推荐"
        CardKind.BOOK -> "暂无书籍推荐"
        CardKind.TOPIC -> "暂无专题推荐"
    }
}
