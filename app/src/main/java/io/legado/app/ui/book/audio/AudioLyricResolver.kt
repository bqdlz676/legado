package io.legado.app.ui.book.audio

/**
 * 歌词来源裁定（纯函数，JVM 测试直调，不触达 Android 控件 / View）。
 *
 * 优先级：本地同名 .lrc 文本 > 书源规则下发 LRC；两者皆空归一为 [ResolvedLyric.absent]。
 * 归一规则对齐既有 androidTest 口径：空白串、纯换行制表、字面量 "null" 都视为无歌词，
 * 不允许把这类伪歌词喂进 LyricViewX 撑出空白行。
 */
object AudioLyricResolver {

    /** 原始文本归一：null / 空白 / 字面量 "null" → null；否则去首尾空白返回。 */
    fun normalize(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        return trimmed
    }

    /** 本地优先、源兜底裁定；[localLrc] 缺失或不合规时回落到 [sourceLrc]。 */
    fun resolve(localLrc: String?, sourceLrc: String?): ResolvedLyric {
        normalize(localLrc)?.let { return ResolvedLyric(it, ResolvedLyric.Origin.LOCAL_FILE) }
        normalize(sourceLrc)?.let { return ResolvedLyric(it, ResolvedLyric.Origin.SOURCE) }
        return ResolvedLyric(null, ResolvedLyric.Origin.NONE)
    }

    /** 缓存音频文件名 → 同名 .lrc 文件名（去扩展名换 .lrc；无扩展名时直接补 .lrc）。 */
    fun sameNameLrcName(audioFileName: String): String {
        val stem = audioFileName.substringBeforeLast('.', audioFileName)
        return "$stem.lrc"
    }
}

/**
 * 裁定结果：[text] 非空即有歌词；[origin] 供日志 / 调试回溯来源，画面层不消费。
 */
data class ResolvedLyric(
    val text: String?,
    val origin: Origin,
) {

    enum class Origin { LOCAL_FILE, SOURCE, NONE }

    val present: Boolean get() = text != null
}
