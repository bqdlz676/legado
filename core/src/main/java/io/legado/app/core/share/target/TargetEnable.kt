package io.legado.app.core.share.target

import io.legado.app.core.share.content.ShareKind

/**
 * 目标可用性判定：按内容形态与字数判定目标是否可用；不可用给原因码 + 可读原因。
 *
 * 为什么归 core：形态白名单匹配与长度阈值比较是纯规则，不碰系统服务 / 存储 / UI；
 * 本件不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸机械判红）。目标是否真的装好、权限是否授予归接线层探测，本件只按内容口径判。
 *
 * 〔口径冻结〕
 * - 判定顺序：空内容 → 形态不支持 → 超长；前一闸命中即返回，不继续往下比。
 * - 原因码集中在 [ReasonCode]，接线层按码做分支（置灰 / 隐藏 / 提示），不解析中文原因串。
 * - 相册 / 文件通道在本层不设字数上限；剪贴板与第三方各有长度闸，阈值集中此件。
 * - 纯函数、确定性：同一入参两次调用结论逐字段一致；不抛异常、不返 `null`。
 */
object TargetEnable {

    /** 剪贴板字数上限（字）：超出落 [ReasonCode.TOO_LONG]。 */
    const val CLIPBOARD_MAX_CHARS: Int = 2000

    /** 第三方通道字数上限（字）：超出落 [ReasonCode.TOO_LONG]。 */
    const val THIRD_PARTY_MAX_CHARS: Int = 4000

    /**
     * 不可用原因码；接线层按码分支，中文原因串仅供展示与回源核对。
     */
    object ReasonCode {
        /** 空内容：正文字数 ≤ 0，任何目标都不可用。 */
        const val EMPTY_CONTENT: String = "EMPTY_CONTENT"

        /** 形态不支持：目标白名单不含该 [ShareKind]。 */
        const val KIND_UNSUPPORTED: String = "KIND_UNSUPPORTED"

        /** 超长：字数超过该目标通道长度闸。 */
        const val TOO_LONG: String = "TOO_LONG"
    }

    /**
     * 判定封闭结果：可用 / 不可用两态互斥；不可用必带原因码。
     */
    sealed interface TargetDecision {

        /** 可用：[target] 可进对应分享通道。 */
        data class Enabled(val target: ShareTarget) : TargetDecision

        /**
         * 不可用：[reasonCode] 取 [ReasonCode] 常量；[reason] 为可读中文短句。
         */
        data class Disabled(
            val target: ShareTarget,
            val reasonCode: String,
            val reason: String,
        ) : TargetDecision
    }

    /**
     * 可用性入口：空内容 → 形态白名单 → 通道长度闸。
     *
     * @param target 待判定目标。
     * @param kind 内容形态。
     * @param charCount 正文字数；≤ 0 判空内容。
     */
    fun decide(target: ShareTarget, kind: ShareKind, charCount: Int): TargetDecision {
        if (charCount <= 0) {
            return TargetDecision.Disabled(
                target = target,
                reasonCode = ReasonCode.EMPTY_CONTENT,
                reason = "正文字数 $charCount 为 0，空内容不可分享",
            )
        }
        if (kind !in target.supports) {
            return TargetDecision.Disabled(
                target = target,
                reasonCode = ReasonCode.KIND_UNSUPPORTED,
                reason = "目标「${target.label}」不支持形态「$kind」",
            )
        }
        val limit = when (target) {
            ShareTarget.Clipboard -> CLIPBOARD_MAX_CHARS
            ShareTarget.ThirdParty -> THIRD_PARTY_MAX_CHARS
            ShareTarget.Album, ShareTarget.File -> Int.MAX_VALUE
        }
        if (charCount > limit) {
            return TargetDecision.Disabled(
                target = target,
                reasonCode = ReasonCode.TOO_LONG,
                reason = "字数 $charCount 超过「${target.label}」上限 $limit",
            )
        }
        return TargetDecision.Enabled(target)
    }
}
