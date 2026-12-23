package io.legado.app.core.settings.items.rule

import io.legado.app.core.settings.items.model.SettingItem
import io.legado.app.core.settings.items.model.SettingValue

/**
 * 依赖关闭策略：开关关闭时，子项只读还是重置回默认（纯 JVM）。
 *
 * 为什么两策略分开：「只读」保留用户先前填的值，重新打开后还在；「重置」把失效配置清回
 * 默认，避免关闭态下残留一份不再生效的旧值。策略随依赖声明写死，不在求值时临时挑。
 */
enum class OffPolicy {
    /** 子项保持现值，界面置灰不可写。 */
    READ_ONLY,

    /** 子项重置回默认值，清除关闭态下的残留配置。 */
    RESET_TO_DEFAULT,
}

/**
 * 项间启用依赖：某开关关闭时，子项按 [offPolicy] 进入只读 / 重置态。
 *
 * @param switchKey 开关键的全限定名（`group.name`）；必须是布尔型。
 * @param childKeys 子项键全限定名清单；顺序即展示顺序。
 * @param offPolicy 关闭态策略。
 */
data class SettingDepend(
    val switchKey: String,
    val childKeys: List<String>,
    val offPolicy: OffPolicy,
) {
    /** 求值结果封闭族；开关非布尔、子项缺键均走明确分支，不静默剔除。 */
    sealed interface DependOutcome {
        /** 开关开启：子项可写；[children] 为受管辖子项清单。 */
        data class Active(val children: List<String>) : DependOutcome

        /** 开关关闭 + 只读策略：子项保持现值，界面置灰。 */
        data class ReadOnly(val children: List<String>) : DependOutcome

        /** 开关关闭 + 重置策略：[resetItems] 为已重置回默认的子项（缺键不捏造）。 */
        data class Reset(val children: List<String>, val resetItems: List<SettingItem>) : DependOutcome

        /** 开关值不是布尔型；依赖无法裁决，带回原因。 */
        data class InvalidSwitch(val reason: String) : DependOutcome
    }

    /**
     * 按开关当前值裁决子项状态。
     *
     * @param switchValue 开关值；非布尔走 [DependOutcome.InvalidSwitch]。
     * @param items 全量项表；键为 [io.legado.app.core.settings.items.model.SettingKey.path]。
     */
    fun evaluate(switchValue: SettingValue, items: Map<String, SettingItem>): DependOutcome {
        val bool = (switchValue as? SettingValue.BoolValue)?.value
            ?: return DependOutcome.InvalidSwitch("开关 $switchKey 不是布尔型: $switchValue")

        if (bool) return DependOutcome.Active(childKeys)

        return when (offPolicy) {
            OffPolicy.READ_ONLY -> DependOutcome.ReadOnly(childKeys)
            OffPolicy.RESET_TO_DEFAULT -> {
                // 缺键跳过：依赖声明了但项表中不存在，不补默认项，留待接线层核对清单。
                val resetItems = childKeys.mapNotNull { key ->
                    items[key]?.reset()
                }
                DependOutcome.Reset(childKeys, resetItems)
            }
        }
    }

    /** 开关开启态下可写的子项清单；供 UI 计算置灰集合时复用。 */
    fun enabledChildren(switchOn: Boolean): List<String> =
        if (switchOn) childKeys else emptyList()
}
