package io.legado.app.core.quote

/**
 * 引文页码与章节标记格式模型与封闭状态族：承载单条定位标记（页码 / 章节序号 / 章节名）、
 * 格式化后的互斥结论（已格式化 / 拒绝）与输入事件。
 *
 * 为什么存在：WB47 [QuoteCitationMachine] 只做「书名 / 章节 / 进度 / 作者」模板占位符替换，
 * 不产出结构化页码标记；分享卡 / 批注需要把一条定位落成固定前缀短标记（页码 `p.12`、章节
 * `第3章`、章节名原样落串），多段标记按出现序去重，无页码时省略页码段。本件把「单条标记
 * 的身份口径、封闭拒绝分支、确定性结果族」封进纯 JVM 模型层；拼接规则内核归
 * [QuoteCitationFormatter]。本件不持有平台类型、不读时钟与全局状态，core 零
 * `android.*` / `androidx.*` / `io.legado.app.ui.*` import。
 *
 * 〔字段口径〕
 * - 页码 [QuoteCitationMarker.page] 为可缺整数；传入须 ≥ 1，负或零落
 *   [QuoteCitationMarkerRejectReason.PAGE_INVALID]，不按 0 或末页兜底。
 * - 章节序号 [QuoteCitationMarker.chapterNumber] 为展示用 1 起始序号（与
 *   [QuoteSourceInfo.chapterIndex] 的 0 起始偏移口径不同）；传入须 ≥ 1，负或零落
 *   [QuoteCitationMarkerRejectReason.CHAPTER_NUMBER_INVALID]。
 * - 章节名 [QuoteCitationMarker.chapterTitle] 可缺；纯空白视同缺失，省略章节名段并在
 *   成品清单留痕；页码、章节序号、章节名同时缺失落
 *   [QuoteCitationMarkerRejectReason.BOTH_MISSING]。
 * - 判定「有值」以 `isBlank()` 为准；同输入两次格式化逐字段一致，禁 `null` 兜底、禁抛异常、
 *   禁静默降级、禁空白态。
 */

/**
 * 标记条数硬上限：一批标记超过该值整批拒绝为
 * [QuoteCitationMarkerRejectReason.TOO_MANY_MARKERS]，不在内核静默截断。
 *
 * 取值锚点（W21）：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md` 第八 / 十节只给定稿
 * 字号与排版，未给引文定位标记条数；对齐同包 [MAX_MARKER_NUMBER] = 999
 * （`core/src/main/java/io/legado/app/core/quote/QuoteMarkerState.kt:31`）的同域条数
 * 上限先例，跨件口径不另立数字。
 */
const val MAX_CITATION_MARKER_COUNT: Int = MAX_MARKER_NUMBER

/**
 * 单条标记章节名长度上限（去首尾空白后码元数）：超过即整条拒绝为
 * [QuoteCitationMarkerRejectReason.MARKER_TOO_LONG]，不做前缀截断。
 *
 * 取值锚点（W21）：规格未单列定位串字数；对齐同包 [MAX_MARKER_SOURCE_KEY_LENGTH] = 400
 * （`core/src/main/java/io/legado/app/core/quote/QuoteMarkerState.kt:39`）的定位串长度
 * 先例，跨件口径不另立数字。
 */
const val MAX_CITATION_MARKER_TEXT_LENGTH: Int = MAX_MARKER_SOURCE_KEY_LENGTH

/** 页码段前缀：落串形如 `p.12`。前缀为学术出处缩写，规格未给条文，按阅读惯例固定。 */
const val CITATION_MARKER_PAGE_PREFIX: String = "p."

/** 章节序号段前缀：落串形如 `第3章`。 */
const val CITATION_MARKER_CHAPTER_PREFIX: String = "第"

/** 章节序号段后缀：与 [CITATION_MARKER_CHAPTER_PREFIX] 成对，落串形如 `第3章`。 */
const val CITATION_MARKER_CHAPTER_SUFFIX: String = "章"

/** 同一条标记内各分段之间的连接符；分段顺序固定为页码 → 章节序号 → 章节名。 */
const val CITATION_MARKER_SEGMENT_SEPARATOR: String = " · "

/**
 * 标记分段枚举：枚举名即成品回源键，标明一条短标记里实际落了哪几段；顺序固定为
 * 页码 → 章节序号 → 章节名，别处不许另造分段别名。
 */
enum class QuoteCitationSegmentKind {

    /** 页码段；落串为 [CITATION_MARKER_PAGE_PREFIX] + 页码。 */
    PAGE,

    /** 章节序号段；落串为 [CITATION_MARKER_CHAPTER_PREFIX] + 序号 + 后缀。 */
    CHAPTER_NUMBER,

    /** 章节名段；去首尾空白后原样落串，不补前缀。 */
    CHAPTER_TITLE,
}

/**
 * 单条引文定位标记输入：身份字段由调用方给定，本件不补造页码 / 章名；纯空白视同缺失。
 *
 * @property page 页码；可缺，传入须 ≥ 1，负或零落拒绝态
 * @property chapterNumber 展示用章节序号（1 起始）；可缺，传入须 ≥ 1，负或零落拒绝态
 * @property chapterTitle 章节名；可缺，纯空白视同缺失，省略章节名段并留痕
 */
data class QuoteCitationMarker(
    val page: Int? = null,
    val chapterNumber: Int? = null,
    val chapterTitle: String = "",
)

/**
 * 拒绝原因码：封闭枚举，区分页码非法 / 章节序号非法 / 定位双缺失 / 标记数超上限 / 章节名超长，
 * 禁裸字符串兜底、禁把畸形身份与超界条数混进同一分支。
 */
enum class QuoteCitationMarkerRejectReason {

    /** 页码为负或零：定位坐标不合法，不按 0 或末页兜底。 */
    PAGE_INVALID,

    /** 章节序号为负或零：展示序号不合法，不按 0 或末章兜底。 */
    CHAPTER_NUMBER_INVALID,

    /** 定位双缺失：页码与章节（序号 / 名）同时为空，引文无法回源定位。 */
    BOTH_MISSING,

    /** 标记数超上限：条目数超过 [MAX_CITATION_MARKER_COUNT]，整批拒绝不截断。 */
    TOO_MANY_MARKERS,

    /** 章节名超长：归一后长度超过 [MAX_CITATION_MARKER_TEXT_LENGTH]，整条拒绝不截断。 */
    MARKER_TOO_LONG,
}

/**
 * 单条标记成品快照（不可变纯数据；格式化器只产出只读副本，调用方不得就地改动）。
 *
 * @property text 落串短标记；分段按页码 → 章节序号 → 章节名固定序，段间用分隔符连接
 * @property page 回带的原始页码；无页码段为 `null`
 * @property chapterNumber 回带的原始章节序号；无序号段为 `null`
 * @property chapterTitle 归一（去首尾空白）后的章节名；无章节名段为空串
 * @property segments 实际落串的分段清单，按落串顺序排列
 */
data class QuoteCitationMarkerText(
    val text: String,
    val page: Int?,
    val chapterNumber: Int?,
    val chapterTitle: String,
    val segments: List<QuoteCitationSegmentKind>,
)

/**
 * 引文标记格式化封闭结果族：已格式化 / 拒绝两态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次格式化逐字段一致。
 */
sealed interface QuoteCitationMarkerResult {

    /**
     * 已格式化：全部合法标记落了短标记；[markers] 按首现序稳定输出，[duplicateCount]
     * 为被去重的重复标记条数，[omittedTitles] 为章节名空白被省略章节名段的条数。
     *
     * @property markers 成品标记快照清单，按输入首现序排列
     * @property duplicateCount 重复标记条数；无重复为 0
     * @property omittedTitles 章节名段被省略的条数；无省略为 0
     */
    data class Formatted(
        val markers: List<QuoteCitationMarkerText>,
        val duplicateCount: Int,
        val omittedTitles: Int,
    ) : QuoteCitationMarkerResult

    /**
     * 拒绝：页码非法 / 章节序号非法 / 定位双缺失 / 超条数上限 / 章节名超长；[reasonCode]
     * 为封闭原因码，[reason] 为人话留痕，[offendingIndex] 为触发拒绝的标记在输入清单中的
     * 下标（条数类原因留 `null`），待补齐后可重试。
     */
    data class Rejected(
        val reasonCode: QuoteCitationMarkerRejectReason,
        val reason: String,
        val offendingIndex: Int?,
    ) : QuoteCitationMarkerResult
}

/** 标记格式化输入事件：提交一批定位标记供拼接；事件本身不可变、不携带可变状态。 */
sealed interface QuoteCitationMarkerEvent {

    /**
     * 格式化请求：[markers] 顺序任意，格式化器内部按首现序去重稳定输出。
     */
    data class Format(
        val markers: List<QuoteCitationMarker>,
    ) : QuoteCitationMarkerEvent
}
