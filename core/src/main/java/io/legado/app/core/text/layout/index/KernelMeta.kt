package io.legado.app.core.text.layout.index

/**
 * 一个排版内核的元数据。
 *
 * 为什么这层用代码而不是手写文档登记：三十来个排版包各自演进，手写清单会滞后；
 * 元数据跟代码同包声明，登记表、自检、渲染、统计都从同一批结构读出，避免给新工程师
 * 读到与代码脱节的假信息。
 *
 * @property pkg 内核包名短名（与 `core/text/layout/` 下的代码目录名一致，供目录自检比对）。
 * @property purpose 一句话用途；空白视为非法，[invalid] 为 true。
 * @property inputs 上游输入的兄弟内核包名列表；[siblingFree] 为 true 时必须为空。
 * @property outputs 下游产出的包名列表（可为空：纯中间件或直出型内核）。
 * @property degrades 降级 flag 名列表：运行到降级路径时置位的标记名。
 * @property siblingFree 是否零兄弟依赖；为 true 表示本内核不串联任何同层兄弟包。
 * @property invalid 用途空白即非法；登记表留存与自检都按此口径，不在构造后改写。
 * @property duplicated 重复登记标记；表内留存条目恒为 false，重复件由登记表回传副本置 true，
 *   避免把首次留存条目污染成重复件（口径同 noteref/NoteEntry）。
 */
data class KernelMeta(
    val pkg: String,
    val purpose: String,
    val inputs: List<String>,
    val outputs: List<String>,
    val degrades: List<String>,
    val siblingFree: Boolean,
    val invalid: Boolean = purpose.isBlank(),
    val duplicated: Boolean = false,
)
