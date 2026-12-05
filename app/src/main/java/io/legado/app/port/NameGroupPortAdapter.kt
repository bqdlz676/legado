package io.legado.app.port

import io.legado.app.core.port.NameGroupPort
import io.legado.app.core.port.NameGroupResult

/**
 * [NameGroupPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做同名分组出口的接线，不在本类内重写消歧打分 / 决胜线判定（R3）。
 * 被调既有件锚点（开写前 grep 命中的真实件）：
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/Disambiguator.kt`
 *    `Result.Ambiguous` —— 平手 / 最高分不占优时留全部候选交上层。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/AmbiguityPolicy.kt`
 *    `AmbiguityPolicy.ASK_USER` —— 分差在平手容差内交用户裁定。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/PersonCandidate.kt`
 *    候选 DTO（id / name / 别名 / 朝代 / 生卒 / 身份）。
 *
 * 关键契约：分组不确定时必须返回全部候选并标 `ambiguous=true`；本适配器不允许在出口处
 * 截断候选或静默取首条。打分 / 歧义判定由注入的 [groupProvider] 在接线层接既有消歧件
 * 完成，适配器只透传其 [NameGroupResult]。
 */
class NameGroupPortAdapter(
    private val groupProvider: (String) -> NameGroupResult,
) : NameGroupPort {

    override fun group(name: String): NameGroupResult {
        if (name.isBlank()) return NameGroupResult(emptyList(), ambiguous = false)
        return groupProvider(name)
    }
}
