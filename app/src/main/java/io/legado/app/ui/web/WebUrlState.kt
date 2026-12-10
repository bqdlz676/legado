package io.legado.app.ui.web

/**
 * 网页书源分页链接归一化的模型、sealed 出口与集中常量（纯 Kotlin，不碰平台、视图类型、
 * 网络与时钟）。
 *
 * 为什么存在：网页书源翻页时，上一页 / 下一页链接常以相对路径、协议相对路径、根路径、
 * 带重复查询参数或站内锚点的形态出现；若用可空串加布尔兜底，空基址、`..` 越出根、
 * `javascript:` 等越面协议、夹空白、同名参数值冲突这些边界会藏进默认值。本件把每个出口
 * 钉成 sealed 分支，消费方按态穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态与常量；相对路径补全、查询参数去重、锚点剥离与协议白名单
 * 裁决规则见 [WebUrlNormalizer]。本件不联网、不做可达性探测、不打开目标页。
 */

/**
 * 归一化拒绝原因码：与 [WebUrlState.Rejected] 分支一一对应，供上层按码分流提示，
 * 不靠匹配人读字符串猜原因。
 */
enum class WebUrlRejectReason {

    /** 基址为空串或纯空白：没有可补全的上下文地址。 */
    EMPTY_BASE,

    /** 相对引用为空串或纯空白：没有可归一的目标链接。 */
    EMPTY_REFERENCE,

    /** 基址非 http/https 合法地址：缺主机、协议越面或形态畸形。 */
    INVALID_BASE,

    /** 基址或相对引用内含空白字符（空格 / 制表 / 换行等）：判畸形拒绝。 */
    CONTAINS_WHITESPACE,

    /** 引用协议不在封闭白名单内（含 javascript / data / file / vbscript 等）。 */
    SCHEME_NOT_ALLOWED,

    /** 相对路径以 `..` 向上越出站点根：拒绝拼址，不静默截到根。 */
    ESCAPES_ROOT,

    /** 同名查询参数出现但取值不同：分页目标歧义，拒绝由上层裁决。 */
    CONFLICTING_QUERY_PARAM,

    /** 引用形态畸形：协议相对 / 绝对引用缺主机段或无法拆出路径与查询。 */
    MALFORMED_TARGET,
}

/**
 * 查询参数键值对（不可变纯数据；键与值均为归一化后原文，不做 URL 解码）。
 *
 * @property name 查询参数名（小写前不改动，保留书源原始大小写）。
 * @property value 查询参数值；无值时为空串。
 */
data class WebUrlQueryPair(
    val name: String,
    val value: String,
)

/**
 * 归一化集中常量：协议白名单与分隔符前缀只在此处出现一次，改口径只改本对象，
 * 不在裁决器与调用方散落魔法串。
 */
object WebUrlBudget {

    /**
     * 放行协议封闭集（全小写、无通配）：仅 http / https。
     *
     * 兜底理由：规格切片与既有书源件均未列网页分页链接协议面；分页链接面向站点页面，
     * mailto / tel 等跳转协议与本域无关，javascript / data / file / vbscript 等可执行或
     * 本地面协议不在集内即拒绝。规格补协议面后只改本集一处。
     */
    val ALLOWED_SCHEMES: Set<String> = setOf("http", "https")

    /** 协议与主机段分隔前缀。 */
    const val SCHEME_SEPARATOR: String = "://"

    /** 协议相对路径前缀（继承基址协议）。 */
    const val PROTOCOL_RELATIVE_PREFIX: String = "//"

    /** 站内锚点前缀；锚点不参与分页目标判定，归一化时整体剥离。 */
    const val ANCHOR_PREFIX: String = "#"

    /** 查询串起始前缀。 */
    const val QUERY_PREFIX: String = "?"

    /** 查询参数对之间的分隔符。 */
    const val QUERY_PAIR_SEPARATOR: String = "&"

    /** 查询参数名与值之间的分隔符。 */
    const val QUERY_VALUE_SEPARATOR: String = "="

    /** 路径段之间的分隔符。 */
    const val PATH_SEPARATOR: String = "/"

    /** 父目录路径段。 */
    const val PARENT_SEGMENT: String = ".."

    /** 当前目录路径段。 */
    const val CURRENT_SEGMENT: String = "."
}

/**
 * 分页链接归一化全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface WebUrlState {

    /**
     * 已归一：给出归一化后的绝对地址；锚点已剥离，查询参数已去重。
     *
     * @property url 归一化绝对地址（协议 / 主机 / 路径 / 查询，不含锚点）。
     * @property samePage 引用是否为仅锚点变化（`#...` 形式）：是则视为同页，地址沿用基址。
     */
    data class Normalized(
        val url: String,
        val samePage: Boolean,
    ) : WebUrlState

    /**
     * 拒绝：空基址 / 空引用 / 基址非法 / 含空白 / 协议越面 / 越出根 / 参数冲突 / 形态畸形；
     * 不补默认目标、不静默降级。
     *
     * @property reason 拒绝原因码。
     * @property message 人读说明留痕；非空。
     * @property base 被拒基址原文（原样回带，未加工）。
     * @property reference 被拒相对引用原文（原样回带，未加工）。
     */
    data class Rejected(
        val reason: WebUrlRejectReason,
        val message: String,
        val base: String,
        val reference: String,
    ) : WebUrlState
}
