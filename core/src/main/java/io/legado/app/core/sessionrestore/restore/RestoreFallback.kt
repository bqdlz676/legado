package io.legado.app.core.sessionrestore.restore

// 兜底落点：任何解析失败/守卫未过的场景都回第 0 章第 0 偏移，保证界面永远有可渲染位置、不留空白态
object RestoreFallback {

    // 固定新鲜态落点：reason=FRESH，明确标识这是无历史快照可用时的初始进入位置
    fun first(): RestoreTarget = RestoreTarget(0, 0, "FRESH")
}
