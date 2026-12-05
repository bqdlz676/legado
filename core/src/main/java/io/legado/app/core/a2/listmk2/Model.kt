package io.legado.app.core.a2.listmk2

/**
 * listmk2 辅助件：三态标记、标记族、松紧度、列表标记、条目、列表块与扫描回执。
 *
 * 本包自声明三态，不跨包引用；与既有 mark2 / hier2 / indent2 下的标记与层级实现
 * 并存作对照，互不挂接。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 有序 / 无序标记、缩进层级、起始序号与松紧度全部按正常口径命中。
 * - [ASSUMED] 推定态：缩进宽度不能被层级单位整除；无序 bullet 族混用；起始序号兜底推定。
 * - [CLAMPED] 钳制态：层级一次跳过多层被收回到上一层 +1。
 * - [INVALID] 非法态：块内无条目、有序序号非正；回执占位不进正式排版口径。
 */
enum class List2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 标记族：无序项目符号 / 有序编号。 */
enum class MarkerKind2 { UNORDERED, ORDERED }

/** 列表松紧度：条目间有空行为松散，连续无空行为紧密。 */
enum class Tightness2 { TIGHT, LOOSE }

/**
 * 单个列表标记回执。
 *
 * @param kind    标记族
 * @param bullet  无序符号 `-` / `*` / `+`；有序分隔符 `.` / `)`
 * @param number  有序序号；无序为 null
 * @param indent  行首空格数
 * @param level   相对基准缩进的层级（0 起；跳变行被收回）
 */
data class ListMarker2(
    val kind: MarkerKind2,
    val bullet: Char,
    val number: Int?,
    val indent: Int,
    val level: Int,
)

/**
 * 一条列表条目回执。
 *
 * @param index 行序号（相对入参行表，0 起）
 * @param marker 标记回执
 * @param text 条目正文（标记后裁剪）
 * @param raw 原始整行文本
 */
data class ListItem2(
    val index: Int,
    val marker: ListMarker2,
    val text: String,
    val raw: String,
)

/**
 * 一个列表块回执。
 *
 * @param items          条目列表（顺序与行表一致）
 * @param startNumber   首个有序条目的起始序号；全无序为 null
 * @param tightness      松紧度
 * @param maxLevel       块内最大层级
 * @param mixedBullets  无序符号是否混用（`-` / `*` / `+` 多于一种）
 * @param consumedLines  块在入参行表中占去的行数（含条目间空行）
 * @param mark           整块三态标记
 * @param issues         口径留痕条目
 */
data class ListBlock2(
    val items: List<ListItem2>,
    val startNumber: Int?,
    val tightness: Tightness2,
    val maxLevel: Int,
    val mixedBullets: Boolean,
    val consumedLines: Int,
    val mark: List2Mark2,
    val issues: List<String>,
)

/**
 * 整份行表扫描回执。
 *
 * @param blocks        识别出的列表块
 * @param scannedLines   扫描入账行数
 * @param nonItemLines  未入账任何列表块的行数
 */
data class ListScan2(
    val blocks: List<ListBlock2>,
    val scannedLines: Int,
    val nonItemLines: Int,
)
