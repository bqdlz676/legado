package io.legado.app.core.a2.bib2

/**
 * 著录串三态标记（包内自声明，不跨包引用）：
 * - PLAIN：规范 GB/T 著录串，主项（责任者、题名、文献类型）齐全，分隔符标准。
 * - ASSUMED：主项齐全但次要项缺（出版地 / 出版者 / 年 / 页任一缺），缺项逐条标注，题名可回源。
 * - CLAMPED：原始分隔符不规范（全角句号 / 全角冒号 / 多空格混排），钳制归一后解析成功。
 * - INVALID：空串或题名缺失；题名是回源锚点，缺题名整串不可著录。
 *
 * 为什么缺次要项不直接判废：著录链路上题名与责任者决定能不能找到书，出版项只影响
 * 版本核对；降精度保留比整串丢弃更可溯，缺项交由上层复核补齐。
 */
enum class BibMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 著录缺项类别；解析回执逐项标注哪一槽位为空。 */
enum class BibMissing2 { AUTHOR, TITLE, DOCTYPE, PLACE, PUBLISHER, YEAR, PAGES }

/**
 * 一次著录串解析回执。
 * @param authors 责任者列表（已去角色后缀、去空白）
 * @param title 题名；null 表示题名缺失（回执必为 INVALID）
 * @param docType 文献类型字母码（已别名归一）；null 表示未标注
 * @param place 出版地；null 表示缺
 * @param publisher 出版者；null 表示缺
 * @param year 出版年（四位数字串）；null 表示缺
 * @param pages 页码段；null 表示缺
 * @param missing 缺项类别清单
 * @param mark 三态标记
 * @param raw 原始串留痕
 */
data class BibRead2(
    val authors: List<String>,
    val title: String?,
    val docType: String?,
    val place: String?,
    val publisher: String?,
    val year: String?,
    val pages: String?,
    val missing: List<BibMissing2>,
    val mark: BibMark2,
    val raw: String,
)
