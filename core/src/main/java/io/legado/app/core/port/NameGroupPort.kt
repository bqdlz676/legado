package io.legado.app.core.port

/**
 * FU-121 同名分组端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：同一个名字在书中可能对应多名人物（跨朝同名、同姓同字等）。分组结论
 * 不确定时，旧路径容易默认取头名直接进详情，误判一人会顺着关系图污染连线与出场统计。
 * 本端口把「按名字给出同名候选分组」抽象出去：确定唯一给单候选；不确定时**必须返回
 * 全部候选并把 [NameGroupResult.ambiguous] 标为 `true`**，交上层先列表再进详情，
 * 禁止在端口内静默取第一个。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做分组出口，禁重写被调实现，R3）：
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/Disambiguator.kt`
 *    `Result.Ambiguous` —— 平手 / 最高分不占优时留前两名交上层，不硬挑。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/AmbiguityPolicy.kt`
 *    `AmbiguityPolicy.ASK_USER` —— 分差在平手容差内时交用户裁定。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/PersonCandidate.kt`
 *    候选 DTO（id / name / 别名 / 朝代 / 生卒 / 身份）。
 *
 * 口径说明：派单草图签名记为 `group(name): List<PersonRef>`；候选清单落在
 * [NameGroupResult.candidates]，顶层另带 [NameGroupResult.ambiguous] 歧义标记，
 * 使「不确定但全量保留」这条契约可被单测直接断言。
 *
 * 边界：
 *  - 只做同名分组出口；候选打分 / 消歧判据归 core/person 域既有件，本层不补第二套规则。
 *  - 查不到给空候选 + `ambiguous=false`；不抛异常穿透。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface NameGroupPort {

    /**
     * 按名字做同名分组。
     *
     * @param name 待分组名字；空白串返回空候选。
     * @return 分组结果：[NameGroupResult.candidates] 为全部同名候选（顺序稳定）；
     *   [NameGroupResult.ambiguous] 为 `true` 表示分组不确定，调用方必须先展示候选
     *   列表，不得默认进入首条详情。
     */
    fun group(name: String): NameGroupResult
}

/**
 * 同名分组结果（纯 DTO）。
 *
 * @param candidates 全部同名候选；不确定时也必须全量保留，不得截断为头名。
 * @param ambiguous `true` 表示线索不足以定唯一归属；`false` 表示唯一归属或无候选。
 */
data class NameGroupResult(
    val candidates: List<PersonRef>,
    val ambiguous: Boolean,
)
