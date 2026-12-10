package io.legado.app.ui.discover.port

/**
 * FU-202 卡片容器端口（乙组第二波：发现页与设置依赖端口 3 件之一）。
 *
 * 〔职责〕把六类卡的容器规格（容器标识 / 最小高度 / 是否空态卡）与装配层解耦：Host 只经
 * [CardContainerPort.containerFor] 取容器口径，卡片高度变化走同一端口，禁各页自算。
 *
 * 〔空态口径〕六类卡（今日 / 人物 / 地点 / 典故 / 书籍 / 专题）各给空态卡占位，槽位不摘除，
 * 保证手卷长度稳定；六类 wire 名与既有 `ui/discover/SixCardHost.kt` 的 `CardKind` 六类同口径。
 *
 * 〔边界〕未知类别不落 `null`、不抛穿透：回落兜底容器，仍保留最小高度与空态占位。
 *
 * 〔接缝〕既有 `SixCardHost` 内 `MissingCardContainerAdapter` 为依赖缺失壳；本端口落地后由装配层
 * 以本件实现替换该壳，Host 状态口径不变。本件纯 JVM：不持 View、不触平台跳转。
 */
interface CardContainerPort {

    /**
     * 按卡类别 wire 名取容器规格。
     *
     * @param kind 卡类别 wire 名，取值见 [CardContainerKinds]；未知类别回落 [StaticCardContainerPort.FALLBACK]。
     * @return 容器规格；恒不返回 `null`、不抛异常。
     */
    fun containerFor(kind: String): CardContainer
}

/**
 * 容器规格纯数据快照。
 *
 * @param id 容器标识（与卡类别 wire 名对应；兜底容器给固定回退 id）。
 * @param minHeightDp 容器最小高度（dp）；空态卡也保留该高度，手卷长度不抖动。
 * @param emptyCard 是否空态占位卡；`true` = 槽位保留、文案占位，不是整卡摘除。
 */
data class CardContainer(
    val id: String,
    val minHeightDp: Int,
    val emptyCard: Boolean,
)

/**
 * 六类卡 wire 名闭集（与既有 `CardKind` 六类一一对应）。
 *
 * 端口接口收 `String` 而不是直绑枚举，使发现页端口不反向依赖 Host 枚举；装配层负责名字互译。
 */
object CardContainerKinds {

    /** 今日推荐。 */
    const val TODAY: String = "TODAY"

    /** 人物。 */
    const val PERSON: String = "PERSON"

    /** 地点。 */
    const val PLACE: String = "PLACE"

    /** 典故。 */
    const val ALLUSION: String = "ALLUSION"

    /** 书籍。 */
    const val BOOK: String = "BOOK"

    /** 专题。 */
    const val TOPIC: String = "TOPIC"

    /** 六类闭集；顺序即手卷排布顺序。 */
    val all: List<String> = listOf(TODAY, PERSON, PLACE, ALLUSION, BOOK, TOPIC)
}

/**
 * 静态 / 内存容器端口实现：注入「类别 → 容器规格」表；缺类回落 [FALLBACK]。
 *
 * @param containers 类别到容器规格的映射；只读持有，不就地改写。
 */
class StaticCardContainerPort(
    private val containers: Map<String, CardContainer>,
) : CardContainerPort {

    override fun containerFor(kind: String): CardContainer =
        containers[kind] ?: FALLBACK

    companion object {

        /** 兜底最小高度（dp）：未知类别也保留占位高度，手卷长度稳定。 */
        const val DEFAULT_MIN_HEIGHT_DP: Int = 96

        /** 未知类别兜底容器：保留高度 + 空态占位，不摘槽位、不抛穿透。 */
        val FALLBACK: CardContainer = CardContainer(
            id = "fallback",
            minHeightDp = DEFAULT_MIN_HEIGHT_DP,
            emptyCard = true,
        )

        /** 六类默认容器表：六类各配空态卡，最小高度按类别给定值。 */
        val defaultContainers: Map<String, CardContainer> = mapOf(
            CardContainerKinds.TODAY to CardContainer("card-today", 96, emptyCard = true),
            CardContainerKinds.PERSON to CardContainer("card-person", 120, emptyCard = true),
            CardContainerKinds.PLACE to CardContainer("card-place", 120, emptyCard = true),
            CardContainerKinds.ALLUSION to CardContainer("card-allusion", 140, emptyCard = true),
            CardContainerKinds.BOOK to CardContainer("card-book", 140, emptyCard = true),
            CardContainerKinds.TOPIC to CardContainer("card-topic", 120, emptyCard = true),
        )
    }
}

/**
 * 六类卡默认端口：出厂即带六类空态卡容器表；装配层可换 [StaticCardContainerPort] 注入自定义表。
 */
object SixCardContainerPort : CardContainerPort by StaticCardContainerPort(StaticCardContainerPort.defaultContainers)
