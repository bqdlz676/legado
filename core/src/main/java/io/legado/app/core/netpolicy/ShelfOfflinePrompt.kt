// DL-NET-01 加入书架离线包/语音包询问模型（落文3.0 总规格 v3 §6.6）
// 纯 JVM：只携带询问要素与选择结果，不碰 UI；占用未知/空输入兜底不崩。
package io.legado.app.core.netpolicy

/** 离线资源包类型：正文离线包 / 语音（听书）包。 */
enum class OfflinePackKind {
    OFFLINE_PACK,
    VOICE_PACK
}

/** 用户在书架询问处的选择；拒绝不阻断阅读。 */
enum class ShelfChoice {
    DOWNLOAD,
    DECLINE
}

/**
 * 加入书架后的离线资源包询问模型。
 *
 * @param kind 离线包/语音包；
 * @param estimatedBytes 预计占用字节；null/负值表示占用未知；
 * @param askOnAddShelf 是否在加入书架时弹出询问；
 * @param estimatedSizeText 格式化后的占用文案，未知为 null。
 */
data class ShelfOfflinePrompt(
    val kind: OfflinePackKind,
    val estimatedBytes: Long?,
    val askOnAddShelf: Boolean,
    val estimatedSizeText: String?
) {
    companion object {
        /** 构造加入书架时的询问；bytes 为 null/负值兜底为占用未知，文案不空白、不抛异常。 */
        fun askAfterShelfAdd(kind: OfflinePackKind, estimatedBytes: Long?): ShelfOfflinePrompt =
            ShelfOfflinePrompt(
                kind = kind,
                estimatedBytes = estimatedBytes,
                askOnAddShelf = true,
                estimatedSizeText = formatEstimatedSize(estimatedBytes)
            )
    }
}

/** 询问选择结果：拒绝下载不阻断阅读（阅读层恒放行，本地副本/在线内容由阅读层自取）。 */
data class ShelfChoiceResult(
    val choice: ShelfChoice,
    val readingBlocked: Boolean
)

/** 书架询问选择解析。 */
object ShelfOffline {
    /**
     * 解析用户选择：选下载则记录待下载；选暂不下载不阻断阅读。
     * 边界：choice 为 null 按暂不下载兜底，仍不阻断阅读。
     */
    fun resolveChoice(prompt: ShelfOfflinePrompt, choice: ShelfChoice?): ShelfChoiceResult =
        ShelfChoiceResult(
            choice = choice ?: ShelfChoice.DECLINE,
            readingBlocked = false
        )
}

/**
 * 字节数格式化：1024 进制，逐级落到 B/KB/MB/GB；null 与负值兜底返回 null。
 * 输出确定（同一字节数文案恒定），便于展示与对账。
 */
fun formatEstimatedSize(bytes: Long?): String? {
    if (bytes == null || bytes < 0) return null
    if (bytes == 0L) return "0 B"
    val unit = 1024.0
    val gb = bytes / (unit * unit * unit)
    if (gb >= 1) return String.format("%.1f GB", gb)
    val mb = bytes / (unit * unit)
    if (mb >= 1) return String.format("%.1f MB", mb)
    val kb = bytes / unit
    if (kb >= 1) return String.format("%.1f KB", kb)
    return "$bytes B"
}
