package io.legado.app.ui.book.audio

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.isFileScheme
import io.legado.app.utils.readText
import splitties.init.appCtx
import java.io.File

/**
 * 本地同名 .lrc 读取：挂在当前播放音频（缓存文件 / 本地路径）旁的 `<同名>.lrc`。
 *
 * 边界口径：文件缺失、权限不足、Provider 不支持父目录枚举、内容损坏等任何异常都回 null，
 * 交由书源 LRC 兜底；再没有就落「无歌词」占位，本链路不许崩、不许空白页。
 */
object AudioLyricLocalSource {

    /** 读与播放音频同名的 .lrc 文本；[mediaUri] 为空或读取失败一律回 null。 */
    fun readSiblingLrc(mediaUri: String?): String? {
        if (mediaUri.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(mediaUri)
            when {
                uri.isFileScheme() -> readFromFile(uri)
                uri.isContentScheme() -> readFromDocument(uri)
                else -> null
            }
        }.getOrNull()
    }

    private fun readFromFile(uri: Uri): String? {
        val audioPath = uri.path ?: return null
        val audio = File(audioPath)
        val parent = audio.parentFile ?: return null
        val lrc = File(parent, AudioLyricResolver.sameNameLrcName(audio.name))
        if (!lrc.isFile) return null
        return runCatching { lrc.readText(Charsets.UTF_8) }.getOrNull()
    }

    private fun readFromDocument(uri: Uri): String? {
        val audio = DocumentFile.fromSingleUri(appCtx, uri) ?: return null
        val parent = audio.parentFile ?: return null
        val audioName = audio.name ?: return null
        val lrc = parent.findFile(AudioLyricResolver.sameNameLrcName(audioName)) ?: return null
        return runCatching { lrc.readText(appCtx) }.getOrNull()
    }
}
