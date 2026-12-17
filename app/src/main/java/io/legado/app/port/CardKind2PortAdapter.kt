package io.legado.app.port

import io.legado.app.core.port.CardKind2
import io.legado.app.core.port.CardKind2Entry
import io.legado.app.core.port.CardKind2Port
import io.legado.app.core.port.CardKind2State

/**
 * [CardKind2Port] 的 app 侧桥接实现：把业务卡种描述表接到既有十二件视觉卡。
 *
 * 〔既有实现命中行·查重留痕〕十二件业务卡均在 `app/src/main/java/io/legado/app/ui/card/`：
 * `BattleCard.kt:109` `fun BattleCard(`、`BookCard.kt:67` `fun BookCard(`、
 * `CategoryCard.kt:52` `fun CategoryCard(`、`ClassicCard.kt:64` `fun ClassicCard(`、
 * `EmptyStateCard.kt:81` `fun EmptyStateCard(`、`EntityRowCard.kt:45`
 * `fun EntityRowCard(`、`PersonPopCard.kt:37` `fun PersonPopCard(`、
 * `SearchResultCard.kt:69` `fun SearchResultCard(`、`SettingRowCard.kt:62`
 * `fun SettingRowCard(`、`ShareCard.kt:93` `fun ShareCard(`、
 * `TopicCard.kt:67` `fun TopicCard(`、`TopicMarxCard.kt:127` `fun TopicHeroCard(`。
 *
 * 〔边界·R5〕本件只接业务卡种（内容分类）；容器三档质感 ELEVATED / GLASS / OUTLINE
 * 归 `core/.../CardPort.kt:44` `CardKind`，两层不互译，见 [CardKind2Port] KDoc。
 *
 * 〔接线口径〕本 Adapter 只做卡种描述表 ↔ 视觉卡入参的映射；不在回调里装配卡片内容。
 * 既有十二件的外部挂载点尚无统一收口，TODO(R3) 逐点接线；本件不改既有调用行。
 *
 * 〔未命中显式失败〕查询未登记卡种时 [emptyLabelFor] 不抛异常，透出枚举自带文案；
 * 描述表数量恒为 12，与 [CardKind2] 条目数互为旁证。
 */
class CardKind2PortAdapter(initial: CardKind2State) : CardKind2Port {

    private var state: CardKind2State = initial

    override fun snapshot(): CardKind2State = state

    override fun entries(): List<CardKind2Entry> = CardKind2.values()
        .map { CardKind2Entry(kind = it, emptyLabel = it.emptyLabel) }

    /** 映射当前卡种；原样透出。 */
    fun mappedCurrent(): CardKind2 = state.current

    /** 取指定卡种的空态文案；枚举自带，不另造空态串。 */
    fun emptyLabelFor(kind: CardKind2): String = kind.emptyLabel
}
