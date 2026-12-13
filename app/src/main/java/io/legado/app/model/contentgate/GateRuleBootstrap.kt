package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate

/**
 * 闸门规则生产装配收口（R20）。
 *
 * 把默认规则 provider 绑到 [ContentGate.provider]；安装后闸门不再直通，
 * 三类内容（章节正文 / 图片 URL / 媒体地址）都走真实静态判定。
 *
 * 幂等：重复安装不重复构造 provider；规则本体是纯逻辑，不触碰主进程状态，
 * 任一步失败由调用方按既有 bootstrap 口径收口，不拖垮启动。
 */
object GateRuleBootstrap {

    @Volatile
    private var installed = false

    fun install() {
        if (installed) return
        installed = true
        ContentGate.provider = DefaultGateRuleProvider(
            whitelistChecker = { kind, key -> ContentGate.isWhitelisted(kind, key) }
        )
    }
}
