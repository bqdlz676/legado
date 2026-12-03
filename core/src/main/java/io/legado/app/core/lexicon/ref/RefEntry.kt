package io.legado.app.core.lexicon.ref

/**
 * 检索域：典章（六部政书：通典 / 文献通考 / 会要 / 会典 / 开元礼 / 辑稿）与
 * 类书（事类汇编：太平御览 / 艺文类聚 / 北堂书钞 / 初学记）。两域分账入账，互不串桶。
 */
enum class RefDomain { DIANZHANG, LEISHU }

/**
 * 典章 / 类书条目：分类浏览、按书翻页与锚定位的最小载体。
 *
 * 锚口径只认 `book + line`：[book] 为底本书名、[line] 为底本 1-based 物理行号，
 * 与 skeleton / allusion 两层的锚契约一致；本层不依赖那两层，也不回贴正文偏移。
 * [charOffset] 源表无字符偏移列，本层恒 null，待正文回源层按 book+line 定位后回填，
 * 索引层不补造偏移事实（对齐「不补释义、不造出处」纪律）。
 *
 * @property domain 条目归属域；入账时由解析器盖章，查询侧不得跨域取条。
 * @property id 稳定主键：`域:书:行:题`；同书同行可挂多小题，题名参与消歧。
 * @property title 条目小题；源表 title 列，非空才准入账。
 * @property category 门类 / 部类；源表分类列空时回落细目 / 卷次列，再空为 null。
 * @property quote 条目首句片段（源表 head 列）；空串落 null。
 * @property book 底本书名；锚第一分量。
 * @property line 底本 1-based 物理行号；锚第二分量。
 * @property charOffset 行内字符偏移；本层恒 null，预留回填槽位。
 */
data class RefEntry(
    val domain: RefDomain,
    val id: String,
    val title: String,
    val category: String?,
    val quote: String?,
    val book: String,
    val line: Int,
    val charOffset: Int? = null,
)
