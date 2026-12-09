package io.legado.app.core.privacyveil

/**
 * 纯函数隐私遮蔽器（纯 JVM）：隐私会话内把敏感串中段替换为遮蔽符。
 *
 * 为什么归 core：给定原文与保留量后的中段遮蔽是确定性文本变换，同输入两次调用逐字一致；
 * 不读系统钟、不引时钟库、不触 IO，时间戳由 [atMs] 入参传入，便于离线重放与固定时间断言。
 */
object PrivacyVeiler {

    /**
     * 遮蔽入口：保留头部 [keepHead] 个字符与尾部 [keepTail] 个字符，其余替换为 [mask]。
     * 适用条件：会话未过期；[mask] 为可见非空白字符；头尾保留量非负且之和不超过原文长度。
     *
     * @param raw 待遮蔽原文；空白串直接分流 [PrivacyVeilResult.SourceBlank]
     * @param keepHead 头部保留字符数，0 表示头部不保留
     * @param keepTail 尾部保留字符数，0 表示尾部不保留
     * @param mask 中段遮蔽符，不允许空白字符
     * @param activeUntilMs 隐私会话截止时刻（毫秒），由上层传入
     * @param atMs 当前时刻（毫秒），由上层入参传入，本层不取系统钟
     */
    fun veil(
        raw: String,
        keepHead: Int,
        keepTail: Int,
        mask: Char,
        activeUntilMs: Long,
        atMs: Long,
    ): PrivacyVeilResult {
        if (raw.isBlank()) {
            return PrivacyVeilResult.SourceBlank("待遮蔽文本为空或全空白，无可遮蔽内容")
        }
        if (atMs >= activeUntilMs) {
            return PrivacyVeilResult.SessionExpired(
                "隐私会话已于 $activeUntilMs 过期，当前时刻 $atMs，遮蔽不生效",
            )
        }
        if (mask.isWhitespace()) {
            return PrivacyVeilResult.MaskInvalid("遮蔽符不能为空白字符：'$mask'")
        }
        if (keepHead < 0 || keepTail < 0) {
            return PrivacyVeilResult.SpanInvalid("保留量不能为负：head=$keepHead, tail=$keepTail")
        }
        val total = raw.length
        if (keepHead + keepTail > total) {
            return PrivacyVeilResult.SpanInvalid(
                "头尾保留量之和 $keepHead+$keepTail 超过文本长度 $total",
            )
        }
        val head = raw.substring(0, keepHead)
        val tail = raw.substring(total - keepTail, total)
        val maskedLen = total - keepHead - keepTail
        val output = head + mask.toString().repeat(maskedLen) + tail
        return PrivacyVeilResult.Masked(output, keepHead, keepTail, atMs)
    }
}
