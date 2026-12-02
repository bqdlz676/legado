package io.legado.app.core.bubble

// ---- 阈值锚点（只锚规格行号；无规格口径在此写兜底理由） ----

/**
 * 跳转前链接校验的阈值与封闭白名单集中处；上层只引用本对象，不在实现里散落魔法数与协议清单。
 *
 * 〔回源〕`docs/落文-规格切片/切片-02-气泡协议.md` 全篇只定 Provider 结构、识别优先级与交互铁律，
 * 未给可跳转协议白名单与 URL 长度上限；`docs/落文-规矩总纲.md:88`（B12 历史包袱审计与安全移除）、
 * `docs/落文-规矩总纲.md:114`（C6 落盘逐字符比对）管审计与落盘比对，未定义跳转协议面。
 * 本件两项阈值均为兜底，取值理由见各常量 KDoc；B 段接线若规格补协议面 / 长度口径，只改本对象。
 */
object LinkGuardBudget {

    /**
     * 单条待校验链接的字符长度上限（按字符计，非字节）。
     * 兜底理由：规格切片与总纲安全条目均未给 URL 长度线；取 2048（Web 内联链接常见安全量级，
     * 旧浏览器 / IM 内联跳转多在此长度内），core 内核不触网，仅拦畸形超长串，不做真实可达性校验。
     */
    const val MAX_URL_LENGTH: Int = 2048

    /**
     * 放行协议封闭集（全小写、无通配）：http / https / mailto / tel 四类常规可跳转协议。
     * 兜底理由：规格未列协议白名单；javascript / data / file / vbscript 等可执行或本地面协议
     * 不在集内即落拒绝，禁按前缀通配放行；新增协议只改本集一处。
     */
    val ALLOWED_SCHEMES: Set<String> = setOf("http", "https", "mailto", "tel")

    /** NUL 字符（U+0000）：链接串含此字符即判畸形，落空字节拒绝。 */
    const val NUL_CHAR: Char = '\u0000'
}

/**
 * 一条待校验链接的归一化模型（不可变纯数据；原文保留，协议与主机为归一化结果，无显式协议 / 主机时为 null）。
 *
 * @param original 原始链接串（未加工，留痕回源）。
 * @param scheme 归一化小写协议；锚点 / 相对路径无显式协议时为 null。
 * @param host 归一化小写主机；mailto / tel 等无主机概念，或缺主机被拒前暂记 null。
 */
data class LinkModel(
    val original: String,
    val scheme: String?,
    val host: String?,
)

/** 无显式协议链接的归类：站内锚点 / 站点绝对路径 / 相对路径。 */
enum class LinkCategory {

    /** 以 # 开头的站内锚点，指向当前气泡 / 章节内位置，不发起外部跳转。 */
    ANCHOR,

    /** 以 / 开头的站点绝对路径，主机沿用当前页面，由上层排版 / 路由层解析。 */
    ABSOLUTE_PATH,

    /** 无协议、不以 / 或 # 开头的相对片段，按当前上下文路径解析。 */
    RELATIVE_PATH,
}

/** 拒绝态原因码：协议越面 / 缺主机 / 超长 / 含空字节 / 空输入分档，便于上层按码分流，不共用笼统失败。 */
enum class LinkRejectReason {

    /** 协议不在封闭白名单内（含 javascript / data / file 等危险或本地面协议）。 */
    SCHEME_NOT_ALLOWED,

    /** http / https 解析后缺主机（如 `https:///path`、`https://`）。 */
    HOST_MISSING,

    /** 字符长度超过 [LinkGuardBudget.MAX_URL_LENGTH]。 */
    TOO_LONG,

    /** 串内含 NUL（U+0000）空字节，判畸形。 */
    CONTAINS_NULL_BYTE,

    /** 空串 / 纯空白输入，无可校验对象。 */
    EMPTY_INPUT,
}

/** 链接校验状态机事件；封闭分支，上层按事件驱动 [LinkGuard] 推进判定。 */
sealed class LinkGuardEvent {

    /**
     * 一次跳转前校验：给出原始链接串；解析与归一在裁决入口内完成，事件只携带原文。
     *
     * @param raw 原始链接串；空白 / 畸形串在裁决入口落拒绝态。
     */
    data class Check(val raw: String) : LinkGuardEvent()
}

/**
 * 跳转前链接校验密封结论（sealed 三分支；边界态各带非空原因码与留痕信息，禁 `null` 兜底、禁静默放行）。
 *
 * 上层 `when(state)` 须穷尽三分支：危险协议与畸形 URL 必须落 [LinkGuardState.Rejected]，
 * 不允许在裁决层默认放行。
 */
sealed class LinkGuardState {

    /**
     * 已放行：协议在白名单内且形态合法；携带归一化小写协议与主机（mailto / tel 主机为 null）。
     *
     * @param scheme 归一化小写协议（取自 [LinkGuardBudget.ALLOWED_SCHEMES]）。
     * @param host 归一化小写主机；无主机概念的协议为 null。
     * @param model 归一化链接模型（原文随附留痕）。
     */
    data class Accepted(
        val scheme: String,
        val host: String?,
        val model: LinkModel,
    ) : LinkGuardState()

    /**
     * 已归类：无显式协议的站内锚点 / 路径链接，不发起外部跳转；类别随附，由上层按上下文解析。
     *
     * @param category 链接类别（锚点 / 站点绝对路径 / 相对路径）。
     * @param model 归一化链接模型（scheme / host 为 null）。
     */
    data class Classified(
        val category: LinkCategory,
        val model: LinkModel,
    ) : LinkGuardState()

    /**
     * 拒绝：协议越面 / 缺主机 / 超长 / 含空字节 / 空输入；不补默认目标、不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param message 拒绝说明留痕；非空。
     * @param original 被拒原始链接串；可回源是哪一条因何出局。
     */
    data class Rejected(
        val reason: LinkRejectReason,
        val message: String,
        val original: String,
    ) : LinkGuardState()
}
