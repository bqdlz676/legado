package io.legado.app.core.port

/**
 * FU-266 书详情页名物入口端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：书详情 / 名物行卡里点一个名物称呼，落点是名物详情 Sheet。旧路径容易在
 * 查不到释义时直接把入口置灰禁用，用户连「这是什么、为何没解释」都看不到。本端口把
 * 「名物称呼 → 入口决策」抽象出去：查无释义时入口仍保持可点，进详情显式显示「释义缺失」
 * 占位，禁止在端口层禁用入口。
 *
 * 依赖既有端口（不改其签名，R3）：
 *  - FU-127 名物查询 Provider：按名取名物条目，查不到返回 `null`（留空态）；锚点
 *    `core/src/main/java/io/legado/app/core/provider/EntityProvider.kt:12`
 *    `fun query(name: String): EntityContent?`。适配器桥该 Provider，本端口不直连其类型。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做入口决策出口，禁重写被调查询实现）：
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:79`
 *    `is Action.OpenArtifact -> null` —— 现状名物动作无消费方路由，chip 置灰，不兜底跳转。
 *  - `app/src/main/java/io/legado/app/ui/card/EntityRowCard.kt:50`
 *    `onClick: () -> Unit,` —— 名物行卡点击回调由宿主拉起半屏 Sheet，卡片本身不导航。
 *
 * 分工边界（R5 查重留痕）：[PersonEntryPort]（FU-264）是人物称呼入口、[NoteEntryPort]
 * （FU-216）是批注入口、[SearchEntryPort]（FU-224）是检索入口，域不同；本端口只做名物
 * 称呼的书详情入口决策。名物消歧 / 入库归 core/provider 域既有件，本层不补第二套规则。
 *
 * 口径：
 *  - 查无释义 / Provider 留空：[EntityEntryDecision.missingDefinition] 为 `true`，
 *    [EntityEntryDecision.clickable] 恒 `true`——入口不禁用，详情页出「释义缺失」占位。
 *  - 称呼原样回传，不截断 / 不归一化；归一化归查询侧。
 *  - 空白称呼按无释义处理，仍不抛异常穿透。
 *
 * 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface EntityEntryPort {

    /**
     * 按名物称呼给出书详情页入口决策。
     *
     * @param name 名物称呼；空白串按无释义处理，入口仍不禁用。
     * @return 入口决策；释义缺失时 [EntityEntryDecision.definition] 为 `null`，
     *   详情侧据此显示「释义缺失」，不得回退为禁用入口。
     */
    fun enter(name: String): EntityEntryDecision
}

/**
 * 名物条目纯摘要（端口内自洽 DTO，不携平台类型；与 provider 层 `EntityContent`
 * 在适配器处映射，core 端口不反向依赖 provider 包类型）。
 *
 * @param name 名物名称。
 * @param summary 释义摘要；留空态由适配器以 `null` 摘要条目表达。
 */
data class EntitySummary(
    val name: String,
    val summary: String,
)

/**
 * 名物入口决策（不可变纯数据，不携平台句柄）。
 *
 * @param name 原样回传的入参称呼。
 * @param definition 名物摘要；查无 / 留空为 `null`。
 * @param missingDefinition 是否缺释义；`true` = 详情页须显示「释义缺失」占位文案。
 * @param clickable 入口是否可点；契约恒为 `true`——无释义也不禁用入口，实现层不得
 *   在缺释义时改写为 `false`。
 */
data class EntityEntryDecision(
    val name: String,
    val definition: EntitySummary?,
    val missingDefinition: Boolean,
    val clickable: Boolean,
)

/**
 * 入口分支纯规则（core 纯 JVM，无 IO / 无平台句柄）。供端口假件与适配器共用同一套口径。
 */
object EntityEntryRules {

    /**
     * 按查询摘要推演入口决策。
     *
     * @param name 入参称呼；空白 / 无摘要均落缺释义态。
     * @param summary 查询命中摘要；`null` 表示查无释义。
     * @return 入口决策；缺释义时 [EntityEntryDecision.clickable] 仍为 `true`。
     */
    fun decide(name: String, summary: EntitySummary?): EntityEntryDecision {
        val missing = summary == null || name.isBlank()
        return EntityEntryDecision(
            name = name,
            definition = summary,
            missingDefinition = missing,
            clickable = true,
        )
    }
}
