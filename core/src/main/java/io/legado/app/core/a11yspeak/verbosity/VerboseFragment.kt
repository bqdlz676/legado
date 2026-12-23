package io.legado.app.core.a11yspeak.verbosity

/**
 * 待编排片段（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么独立成件：详略编排只按 [role] 做过滤、规范序重排与上限截尾，文案原样透传；
 * 角色分类与文案承载分离，编排内核不改写文本，同输入两次编排逐字段一致。
 *
 * @param role 片段角色，决定本档是否保留、重排归位与截尾优先级。
 * @param text 原文切片；编排层不做数字转写 / 标点口头化，也不裁剪文案内容。
 */
data class VerboseFragment(
    val role: VerboseRole,
    val text: String,
)
