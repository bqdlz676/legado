package io.legado.app.port

import io.legado.app.core.port.EntityEntryDecision
import io.legado.app.core.port.EntityEntryPort
import io.legado.app.core.port.EntityEntryRules
import io.legado.app.core.port.EntitySummary
import io.legado.app.core.provider.EntityProvider

/**
 * [EntityEntryPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「名物称呼 → 入口决策」的出口收敛，不在本类内重写名物消歧 / 入库逻辑
 * （R3）。被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `core/src/main/java/io/legado/app/core/provider/EntityProvider.kt:12`
 *    `fun query(name: String): EntityContent?` —— FU-127 名物按名查询缝，查不到返回 null。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:79`
 *    `is Action.OpenArtifact -> null` —— 现状名物动作无消费方路由，chip 置灰不兜底跳转。
 *  - `app/src/main/java/io/legado/app/ui/card/EntityRowCard.kt:50`
 *    `onClick: () -> Unit,` —— 名物行卡点击回调由宿主拉起半屏 Sheet，卡片不导航。
 *
 * 关键契约：名物查无释义时入口仍可点——决策 [EntityEntryDecision.clickable] 恒为 `true`，
 * 缺释义只置 [EntityEntryDecision.missingDefinition]，详情侧显示「释义缺失」占位；
 * 适配器不允许在缺释义时把入口改写为禁用态。
 *
 * 〔未命中显式失败〕名物详情 Sheet 消费方尚无先例槽位：本适配器不自造详情 Activity /
 * Intent 约定，只把查询结论交回调用侧；Provider 未注入时按留空态出缺释义决策，不崩。
 */
class EntityEntryPortAdapter(
    private val entityProvider: EntityProvider? = null,
) : EntityEntryPort {

    override fun enter(name: String): EntityEntryDecision {
        val content = entityProvider?.query(name)
        val summary = content?.let { EntitySummary(name = it.name, summary = it.summary) }
        return EntityEntryRules.decide(name, summary)
    }
}
