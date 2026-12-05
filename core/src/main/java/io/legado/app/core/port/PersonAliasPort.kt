package io.legado.app.core.port

/**
 * FU-118 人物本名 / 别名解析端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：此前本名、字、号、谥号、爵号、邦称、排行等称呼散落在六处直连 API
 * （旧扁平层 [NameResolver]、气泡链 [PersonProvider]、人物目录 [PersonDirectory]、
 * 消歧打分器 [Disambiguator] 等），生产环境出现「六 API 零调用」问题（Q-710）：编排
 * 侧各调各的入口，任一入口未预热 / 未注册就拿不到候选。本端口把「给一个称呼，拿回归
 * 一到的人物引用清单」收敛成唯一入口：生产装配在接线层把既有件接进来，测试装配接内存
 * 假实现；调用方只认 [PersonAliasPort]，不再直连任何具体解析类。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做入口收敛，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/help/NameResolver.kt`
 *    `object NameResolver` —— 旧扁平层人名 / 地名一级匹配（`matchAt` / `personAt`）。
 *  - `app/src/main/java/io/legado/app/help/bubble/PersonProvider.kt`
 *    `fun bindAnchorProvider()` / `anchorCandidates(name)` —— 气泡链人名 Provider，
 *    经 `ContextAnchor.personProvider` 注册的共享消歧入口。
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:72`
 *    `fun candidatesOf(raw: String): List<PersonProfile>` —— 同名档案候选目录。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/Disambiguator.kt`
 *    `Result.Ambiguous` —— 平手 / 不占优时留前两名交上层再判，禁止硬挑一人。
 *
 * 边界：
 *  - 只做称呼 → 人物引用的入口收敛；消歧打分、生卒谱系归 core/person 域与对应既有件，
 *    本层不另立第二套归并 / 打分规则。
 *  - 查不到返回空清单，不抛异常穿透；别名顺序按登记序稳定返回，实现层不得随意重排。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface PersonAliasPort {

    /**
     * 把一个称呼（本名 / 字 / 号 / 谥号 / 爵号 / 排行等）解析为归一人物引用清单。
     *
     * @param name 待解析称呼；空白串按无候选处理，返回空清单。
     * @return 归一后的人物引用；一人多称呼归并到同一 [PersonRef]，同名多人全部保留，
     *   由上层（或 [NameGroupPort]）再做同名分组，本端口不在此静默取首条。
     */
    fun resolve(name: String): List<PersonRef>
}

/**
 * 归一人物引用（纯 DTO，不携带平台句柄）。
 *
 * @param id 稳定人物 id；未登记条目由装配层给占位 id，不得为空串。
 * @param name 本名列（canonical 本名）；别名 / 异称不收进本字段。
 * @param aliases 别名 / 字 / 号 / 谥号 / 爵号等异称清单；顺序按登记序稳定返回，
 *   去空白后无空串条目；无别名给空表。
 */
data class PersonRef(
    val id: String,
    val name: String,
    val aliases: List<String>,
)
