package io.legado.app.ui.config

/**
 * 落文 · 设置项互斥与依赖联动判定 —— 纯 JVM 状态面（无 android / androidx 依赖，可直接跑单测）。
 *
 * 〔职责边界〕本件与 `SettingRuleResolver` 只做「规则判定」：给定规则声明与当前开关状态，
 * 输出接受态或封闭拒绝态。持久化（SharedPreferences 读写）归 `help/config/AppConfig` 与
 * `ConfigViewModel`；开关行渲染、禁用态外观归 `ui/config/settings/SettingList` 等渲染层；
 * 本件不落盘、不写 UI、不改调用方状态。
 *
 * 〔六类边界 · 各走封闭分支，禁 null、禁静默降级〕
 *  1. 规则数为零 → [SettingRuleReject.Empty]；
 *  2. 规则数超上限 → [SettingRuleReject.TooMany]（上限见 [SettingRuleTokens.MAX_RULE_COUNT]）；
 *  3. 键重复（同键跨互斥组 / 同触发器声明两个依赖 / 组内重复成员 / 重复依赖边）→ [SettingRuleReject.DuplicateKey]；
 *  4. 依赖链成环 → [SettingRuleReject.Cycle]（带回环路径）；
 *  5. 互斥组内双方（或多方）同开 → [SettingRuleReject.Conflict]；
 *  6. 依赖目标不存在（目标键未在任何规则中作为成员或触发器声明）→ [SettingRuleReject.MissingTarget]。
 *
 * 〔固定判定序〕解析器按：空集 → 超上限 → 结构畸形 → 键重复 → 目标不存在 → 成环 → 运行期冲突；
 * 前序命中即拒绝，不再后移。拒绝态一律带原因载荷，不给默认开关值、不自动改写选择。
 */

/** 设置规则密封类型：互斥组 / 依赖边，二选一封闭集合。 */
sealed interface SettingRule

/**
 * 互斥组：[keys] 中至多一个处于开启；同开走 [SettingRuleReject.Conflict]。
 *
 * @property keys 互斥成员键；组内成员须 ≥2 且互不重复、非空白，否则走 [SettingRuleReject.Malformed] /
 *   [SettingRuleReject.DuplicateKey]。
 */
data class SettingMutualRule(val keys: List<String>) : SettingRule

/**
 * 依赖边：[trigger] 开启时 [dependsOn] 必须同时开启；方向 trigger → dependsOn，沿边传递闭包。
 *
 * @property trigger 触发器键；同一触发器在多规则中只能指向一个目标，重复指向走
 *   [SettingRuleReject.DuplicateKey]。
 * @property dependsOn 被依赖键；须作为成员或触发器在规则集中出现，否则走 [SettingRuleReject.MissingTarget]。
 */
data class SettingDependencyRule(val trigger: String, val dependsOn: String) : SettingRule

/**
 * 拒绝原因密封面：六类规则边界 + 运行期依赖未满足 + 结构畸形，每个分支带确定性载荷。
 * 不补默认值、不静默截断、不以 null 占位。
 */
sealed interface SettingRuleReject {

    /** 规则数为零：空规则集无可判定实体。 */
    object Empty : SettingRuleReject

    /**
     * 规则数超上限。
     *
     * @property ruleCount 实际规则条数。
     * @property limit 允许上限，取 [SettingRuleTokens.MAX_RULE_COUNT]。
     */
    data class TooMany(val ruleCount: Int, val limit: Int) : SettingRuleReject

    /**
     * 键重复：同键跨互斥组、组内重复成员、同触发器多目标、重复依赖边之一命中。
     *
     * @property key 重复的键名（原始未归一化文本）。
     */
    data class DuplicateKey(val key: String) : SettingRuleReject

    /**
     * 依赖目标不存在：目标键未在任何规则中作为互斥成员或依赖触发器声明。
     *
     * @property trigger 发起依赖边的触发器键。
     * @property target 找不到声明的被依赖键。
     */
    data class MissingTarget(val trigger: String, val target: String) : SettingRuleReject

    /**
     * 依赖链成环：DFS 检出回环，[path] 为环上键序列（含回边两端，闭包首尾相同）。
     *
     * @property path 成环路径，按遍历顺序给出。
     */
    data class Cycle(val path: List<String>) : SettingRuleReject

    /**
     * 互斥组内多方同开：[onKeys] 为该组当前同时处于开启态的成员键。
     *
     * @property onKeys 同开的成员键，至少两个。
     */
    data class Conflict(val onKeys: List<String>) : SettingRuleReject

    /**
     * 运行期依赖未满足：触发器开启而被依赖键关闭（含链上中间节断开）。
     *
     * @property trigger 开启的触发器键。
     * @property target 应开而关闭的被依赖键。
     */
    data class DependencyBroken(val trigger: String, val target: String) : SettingRuleReject

    /**
     * 结构畸形：互斥组成员不足两人、键为空白、触发器与目标自指等无法进入规则图的形态。
     *
     * @property detail 畸形位置说明（规则序号 + 键名），供调用方定位；不静默吞掉。
     */
    data class Malformed(val detail: String) : SettingRuleReject
}

/**
 * 判定结果密封面：接受 / 拒绝二态。接受态给出开启集、依赖传递闭包、关闭集；
 * 拒绝态挂 [SettingRuleReject] 载荷，二者互斥，不存在第三种「部分降级」结果。
 */
sealed interface SettingRuleOutcome {

    /**
     * 接受：规则图合法且当前选择满足全部互斥与依赖约束。
     *
     * @property enabled 当前处于开启态且已在规则集中声明的键。
     * @property requiredOn 由 [enabled] 沿依赖边传递闭包得出的必须开启键集（含直接与间接依赖）。
     * @property disabled 规则集中当前处于关闭态的键。
     */
    data class Accepted(
        val enabled: Set<String>,
        val requiredOn: Set<String>,
        val disabled: Set<String>,
    ) : SettingRuleOutcome

    /**
     * 拒绝：命中某一封闭边界；不返回 null、不给兜底开关值、不自动改写当前选择。
     *
     * @property reject 拒绝原因与载荷。
     */
    data class Rejected(val reject: SettingRuleReject) : SettingRuleOutcome
}

/** 判定常数集中处：上限 / 分组规模阈值，不散落魔法数。 */
object SettingRuleTokens {

    /**
     * 单份设置页规则声明条数上限：32。
     *
     * 兜底理由（既有件无锚点）：`help/config/AppConfig.kt` 与 `ui/config/settings/SettingModels.kt`
     * 均未登记规则条数上限；按单屏设置分组规模兜底——超过 32 条说明规则应拆分到分组，解析器
     * 拒绝整份规则集而非静默截断尾部；后续若规格切片给出上限，以规格为准回填本常量。
     */
    const val MAX_RULE_COUNT: Int = 32
}
