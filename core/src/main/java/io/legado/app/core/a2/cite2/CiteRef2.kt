package io.legado.app.core.a2.cite2

/**
 * 引文出处解析内核辅助件：出处回执模型与质量标记枚举。
 *
 * 为什么模型与解析器分件：回执为不可变数据，解析算法为纯函数入口；分件后统计画像件
 * 只依赖回执模型，不绑定书名号 / 括注的扫描规则。
 */

/** 解析质量四态：正常 / 推定 / 钳制 / 非法。 */
enum class CiteMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单条出处回执。
 *
 * @param title 书名（书名号内正文）
 * @param bracket 书名号体例：《》/ 「」/ 『』/ 无
 * @param chapter 卷次；缺省为 null
 * @param page 页码；缺省为 null
 * @param anchor 规范化锚点：书名|卷次|页码
 * @param ambiguous 出处有歧义：多书名、无定位项或括号不配对
 * @param invalid 书名缺失，出处不可用
 */
data class CiteRef2(
    val title: String,
    val bracket: String,
    val chapter: String?,
    val page: String?,
    val anchor: String,
    val ambiguous: Boolean,
    val invalid: Boolean,
) {
    /** 缺卷次；定位不到卷，但书名主体仍成立。 */
    val noChapter: Boolean get() = chapter == null

    /** 缺页码；定位不到具体页，但书名主体仍成立。 */
    val noPage: Boolean get() = page == null
}

/**
 * 解析总回执。
 *
 * @param ref 出处回执；书名缺失时为 null
 * @param bracketNotes 括注内容序列（保序）
 * @param titleCount 书名号命中个数
 * @param mark 质量标记
 */
data class CiteParseResult2(
    val ref: CiteRef2?,
    val bracketNotes: List<String>,
    val titleCount: Int,
    val mark: CiteMark2,
)
