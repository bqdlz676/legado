package io.legado.app.core.host.deckleblank

/**
 * 三类空态归类：页高非法优先判定，其次深度为零，再次粗糙度为零。
 * 纯 JVM 整数；nowMs 由入参传入，不读系统时钟。
 */
class BlankHost {

    /**
     * 归类入口：先拦负深度/负粗糙度，再按页高非法 → 深度为零 → 粗糙度为零的优先级收口，
     * 最后才比对深度是否超页高。前序类别命中即返回，保证同一输入只落一类、结果确定可复现。
     */
    fun classify(
        depth: Int,
        pageHeight: Int,
        roughness: Int,
        nowMs: Long
    ): BlankState {
        if (depth < 0 || roughness < 0) {
            return BlankState.Failed("negative input")
        }
        if (pageHeight <= 0) {
            return BlankState.Empty(
                BlankProfile(
                    kind = BlankKind.PAGE_HEIGHT_ILLEGAL,
                    copyKey = "deckle.blank.pageHeight",
                    suggestion = "请输入大于零的页高后再生成毛边",
                    atMs = nowMs
                )
            )
        }
        if (depth == 0) {
            return BlankState.Empty(
                BlankProfile(
                    kind = BlankKind.DEPTH_ZERO,
                    copyKey = "deckle.blank.depth",
                    suggestion = "毛边深度为零，纸面与书口齐平",
                    atMs = nowMs
                )
            )
        }
        if (roughness == 0) {
            return BlankState.Empty(
                BlankProfile(
                    kind = BlankKind.ROUGHNESS_ZERO,
                    copyKey = "deckle.blank.roughness",
                    suggestion = "粗糙度为零，表面平整不起毛",
                    atMs = nowMs
                )
            )
        }
        if (depth > pageHeight) {
            return BlankState.Degraded(
                BlankProfile(
                    kind = BlankKind.NORMAL,
                    copyKey = "deckle.normal",
                    suggestion = "毛边深度超过页高，已降级按页高裁切",
                    atMs = nowMs
                ),
                reason = "depth>pageHeight"
            )
        }
        return BlankState.Ready(
            BlankProfile(
                kind = BlankKind.NORMAL,
                copyKey = "deckle.normal",
                suggestion = "书口毛边参数齐备",
                atMs = nowMs
            )
        )
    }
}
