package io.legado.app.ui.browser

/**
 * WB318 · 内置浏览器返回栈与外部跳转拦截判定——纯 Kotlin 状态定义。
 *
 * 口径：本文件只持有栈快照、事件、拒绝 / 拦截原因与裁决分态；归约规则见
 * [io.legado.app.ui.browser.BrowserBackstackResolver]。纯 JVM 状态，不 import
 * android.* / androidx.*，不触网络与 IO，普通 JVM 单测可直接构造与断言。
 *
 * 与既有 `WebViewActivity` 的口径衔接：既有件在 WebView 回调内嵌返回与跳转判定，
 * 依赖 `WebView.copyBackForwardList()`，无独立纯函数状态机；本件把「入栈去连续重复项、
 * 空栈返回关闭、非白名单域名拦截、超深淘汰最早项」四条规则抽成可单测的纯判定面，
 * 宿主接线时再把裁决映射回 Activity 行为。
 */

/**
 * 浏览器返回栈快照。
 *
 * @property entries 地址栈；末项为当前可见页，空表表示页面已关闭 / 无历史。栈内条目为
 * 去空白后的原始地址，主机名归一化只发生在白名单匹配时，不改写存储条目。
 * @property allowedHostSuffixes 放行主机后缀白名单；空集表示不做域名限制（仅拦截
 * 非内置协议，沿用既有开网浏览口径），非空时 http/https 主机须命中某一后缀才放行。
 */
data class BrowserBackstackState(
    val entries: List<String>,
    val allowedHostSuffixes: Set<String>,
) {

    companion object {

        /** 初始态：空栈、未配置域名白名单（开网浏览，协议面仍拦截外部协议）。 */
        val Initial: BrowserBackstackState = BrowserBackstackState(
            entries = emptyList<String>(),
            allowedHostSuffixes = emptySet<String>(),
        )
    }

    /** 当前可见页地址；栈空时返回 null，由调用方走空栈分支，不做空白兜底。 */
    val currentAddress: String? get() = entries.lastOrNull()

    /** 栈是否为空（无历史页）。 */
    val isEmpty: Boolean get() = entries.isEmpty()
}

/**
 * 状态机事件：宿主只发事件、不直接改 [BrowserBackstackState]。
 */
sealed interface BrowserBackstackEvent {

    /**
     * 在内置浏览器内打开地址。
     *
     * 地址在归约器内先做空白校验、协议与白名单分类；通过后按连续重复去重规则入栈。
     */
    data class OpenAddress(val address: String) : BrowserBackstackEvent

    /** 逐级返回；栈空或仅剩一页时裁决为关闭浏览器，不弹空栈。 */
    object GoBack : BrowserBackstackEvent
}

/**
 * 入栈请求被显式拒绝的原因；边界一律走 sealed 分态，禁 null 兜底、禁静默降级。
 */
enum class BrowserRejectReason {

    /** 地址去首尾空白后为空串，无可入栈条目。 */
    ADDRESS_BLANK,

    /** 栈深上限非法（小于等于 0）：无法承载任何条目，入栈请求拒绝。 */
    STACK_DEPTH_LIMIT_INVALID,
}

/**
 * 跳转被拦截为外部动作的原因；拦截不入栈，由宿主决定是否弹确认后转交外部应用。
 */
enum class BrowserInterceptReason {

    /** 协议非内置集合（http/https/legado/yuedu 之外），如 mailto、tel、javascript、market。 */
    EXTERNAL_SCHEME,

    /** http/https 主机未命中白名单后缀，按外部跳转处理。 */
    DOMAIN_NOT_WHITELISTED,
}

/**
 * 归约裁决：接受 / 拒绝 / 关闭 / 外部拦截四态穷尽；边界不返 null。
 *
 * 调用方按具体分态处理，[state] 始终携带裁决后的栈快照，便于宿主回放与单测对账。
 */
sealed interface BrowserBackstackDecision {

    /** 事件被接受，[state] 为归约后的新快照（连续重复入栈时快照原样不变）。 */
    data class Accepted(val state: BrowserBackstackState) : BrowserBackstackDecision

    /** 事件被显式拒绝；[reason] 为拒绝原因，[state] 为拒绝后的快照（原样）。 */
    data class Rejected(
        val reason: BrowserRejectReason,
        val state: BrowserBackstackState,
    ) : BrowserBackstackDecision

    /** 返回动作落到空栈 / 仅剩一页：宿主关闭浏览器；[state] 为空栈快照。 */
    data class ClosedByBack(val state: BrowserBackstackState) : BrowserBackstackDecision

    /** 地址被拦截为外部跳转；[reason] 为拦截原因，[address] 为原始待转地址，[state] 原样。 */
    data class ExternalIntercepted(
        val reason: BrowserInterceptReason,
        val address: String,
        val state: BrowserBackstackState,
    ) : BrowserBackstackDecision
}
