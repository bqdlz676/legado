package io.legado.app.core.privacyveil

/**
 * 阅读隐私遮蔽结果（sealed）：正常态给出遮蔽后的展示串；各边界态均带非空 [reason]，
 * 上层可直接落日志 / 提示，不允许出现无因可溯的空白态。
 *
 * 为什么遮蔽口径放 core：书名、作者、章节进度等敏感串在隐私会话内的展示规则是纯文本
 * 变换，不碰视图、不读时钟、不持有状态；时间一律由入参 [atMs] 传入，本层不解释时钟来源。
 */
sealed class PrivacyVeilResult {

    /** 遮蔽成功：[output] 保留头尾、中段以遮蔽符替换；[keptHead]/[keptTail] 为实留字符数。 */
    data class Masked(
        val output: String,
        val keptHead: Int,
        val keptTail: Int,
        val atMs: Long,
    ) : PrivacyVeilResult()

    /** 源串为空或全空白：没有可遮蔽内容，[reason] 说明缺失项。 */
    data class SourceBlank(val reason: String) : PrivacyVeilResult()

    /** 保留区间非法：头尾保留量为负，或头尾之和超过原文长度，[reason] 带具体取值。 */
    data class SpanInvalid(val reason: String) : PrivacyVeilResult()

    /** 隐私会话已过期：[atMs] 不早于会话截止时刻，遮蔽不生效，[reason] 对照两个时间戳。 */
    data class SessionExpired(val reason: String) : PrivacyVeilResult()

    /** 遮蔽符非法：遮蔽符为空白或不可见字符，避免遮蔽结果与原文混淆，[reason] 带字符描述。 */
    data class MaskInvalid(val reason: String) : PrivacyVeilResult()
}
