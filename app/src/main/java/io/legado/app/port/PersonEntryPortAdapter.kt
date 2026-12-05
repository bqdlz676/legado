package io.legado.app.port

import io.legado.app.core.port.EntryRoute
import io.legado.app.core.port.LifeSpan
import io.legado.app.core.port.NameGroupResult
import io.legado.app.core.port.PersonEntryDecision
import io.legado.app.core.port.PersonEntryPort
import io.legado.app.core.port.PersonEntryRules

/**
 * [PersonEntryPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「称呼 → 入口分支」的出口收敛，不在本类内重写消歧打分 / 生卒归并（R3）。
 * 被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:129`
 *    `is InkRoute.Person -> Intent(context, PersonDetailActivity::class.java)` ——
 *    现状人物动作直拉详情；同名列表分支在此层无槽位。
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:72`
 *    `fun candidatesOf(raw: String): List<PersonProfile>` —— 同名候选目录。
 *  - `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:602`
 *    同 Activity 列表行进详情的既有 `Intent` 通道。
 *
 * 消费既有端口：分组结论来自注入的 [groupProvider]（桥 [io.legado.app.core.port.NameGroupPort]
 * 既有接线）；唯一归属后生卒来自注入的 [lifeProvider]（桥
 * [io.legado.app.core.port.PersonLifePort] 既有接线）。适配器只透传其结论，不直连档案目录。
 *
 * 关键契约：`ambiguous=true` 或候选多于一人必须落 LIST 分支并全量保留候选；本适配器不允许
 * 在出口截断候选或静默取首条。生卒只在 DETAIL 分支查询；LIST 分支恒不带 [LifeSpan]。
 *
 * 〔未命中显式失败〕既有动作分发层只有「直拉 PersonDetailActivity」一条通道，同名候选列表页
 * 无先例入口：列表分支 UI 接线留 TODO(R3)。槽位接通前 [listBranchWired] 显式为 `false`，
 * 不冒充列表页已挂接；本类不自造列表 Activity / Intent 约定。
 */
class PersonEntryPortAdapter(
    private val groupProvider: (String) -> NameGroupResult,
    private val lifeProvider: (String) -> LifeSpan?,
) : PersonEntryPort {

    /** 同名候选列表分支是否已接通既有列表页；未接通显式为 `false`（TODO(R3)）。 */
    val listBranchWired: Boolean = false

    override fun enter(name: String): PersonEntryDecision =
        PersonEntryRules.decide(name, groupProvider(name), lifeProvider)

    /** 决策是否应先进列表；供 Host 判定，适配器不自行拉起页面。 */
    fun needsList(decision: PersonEntryDecision): Boolean =
        decision.route == EntryRoute.LIST
}
