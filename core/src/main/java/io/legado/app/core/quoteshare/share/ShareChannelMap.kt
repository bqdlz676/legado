package io.legado.app.core.quoteshare.share

/**
 * 分享渠道：纯文本、图片、链接、剪贴板四类。
 * 枚举值纯本地，不映射系统 Intent。
 */
enum class ShareChannel {
    TEXT, IMAGE, LINK, CLIPBOARD
}

/**
 * 渠道选择：按固定优先级从可用集合中挑第一个；全空回退 CLIPBOARD。
 * 优先级 TEXT→LINK→CLIPBOARD→IMAGE，保证纯文本场景优先走最轻量渠道。
 */
object ShareChannelMap {

    private val priority = listOf(
        ShareChannel.TEXT,
        ShareChannel.LINK,
        ShareChannel.CLIPBOARD,
        ShareChannel.IMAGE
    )

    fun resolve(available: Set<ShareChannel>): ShareChannel {
        // 按优先级顺序找首个可用；集合为空时兜底剪贴板，避免分享无出口。
        for (channel in priority) {
            if (channel in available) return channel
        }
        return ShareChannel.CLIPBOARD
    }
}
