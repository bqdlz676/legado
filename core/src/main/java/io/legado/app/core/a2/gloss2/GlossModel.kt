package io.legado.app.core.a2.gloss2

/**
 * 注释 / 译注解析三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：正文无注记，或注记全部规范配平。
 * - [ASSUMED] 推定：注号靠启发式字形（全角括号 / 圈码 / 上标）归入引用，语境可复核。
 * - [CLAMPED] 钳制：注号格式残缺，已按可识别部分截取，残缺部分丢弃。
 * - [INVALID] 非法：空串或纯空白，解析不可用。
 */
enum class GlossMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 正文内一处注号引用标记。
 *
 * @param id 归一化注号（数字串；圈码 / 上标均归到阿拉伯数字）
 * @param bodyIndex 标记在原文中的起始下标
 * @param raw 标记原字形片段，供回源核对
 */
data class GlossRef2(
    val id: String,
    val bodyIndex: Int,
    val raw: String,
)

/**
 * 一条注文条目。
 *
 * @param id 注号；与 [GlossRef2.id] 回填配对
 * @param text 注文正文
 * @param sourceLine 来源行号；无行号语境时为 null
 */
data class GlossEntry2(
    val id: String,
    val text: String,
    val sourceLine: Int?,
)

/**
 * 一处行内括注。
 *
 * @param keyword 触发括注的注类关键字（注 / 按 / 案 / 译 / 笺 / 疏 / 校 / 评 / 补 / 考）
 * @param text 括注正文（去掉关键字与冒号后的残文）
 * @param start 括注在原文中的起始下标
 * @param end 括注在原文中的结束下标（不含）
 */
data class InlineNote2(
    val keyword: String,
    val text: String,
    val start: Int,
    val end: Int,
)

/**
 * 一段正文的注记解析回执。
 *
 * @param body 剥离括注与注号后的净正文
 * @param inlineNotes 行内括注清单，按出现序保序
 * @param refs 正文注号引用清单，按出现序保序
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串 / 纯空白）
 */
data class GlossReport2(
    val body: String,
    val inlineNotes: List<InlineNote2>,
    val refs: List<GlossRef2>,
    val mark: GlossMark2,
    val invalid: Boolean,
)

/**
 * 注号回填结果。
 *
 * @param matched 注号 → 注文正文，配平成功的条目
 * @param danglingRefs 悬空注号：正文引用了但无对应注文，按引用序保序去重
 * @param orphanEntries 孤儿注文：有条目但正文未引用，按条目序保序去重
 */
data class GlossBind2(
    val matched: Map<String, String>,
    val danglingRefs: List<String>,
    val orphanEntries: List<String>,
)
