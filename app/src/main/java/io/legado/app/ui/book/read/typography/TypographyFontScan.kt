package io.legado.app.ui.book.read.typography

import io.legado.app.utils.FileUtils
import splitties.init.appCtx
import java.io.File

/** 系统内置字体档位数：与 `R.array.system_typefaces` 同序，0 默认 / 1 衬线 / 2 等宽。 */
private const val SYSTEM_TYPEFACE_COUNT = 3

/**
 * 扫描真实可选字体：系统内置三档先行；私有字体目录（`externalFiles/font`）内
 * `.ttf/.otf` 文件按文件名排序追加。目录缺失 / 读取异常回落仅系统三档，不抛空白态。
 *
 * 为什么收成件：正文排版面板与标题字体循环档共用同一份扫描口径，避免两处各扫一遍
 * 导致条目集合不一致；扫描结果只含真实存在的文件，不伪造内置字体名。
 */
internal fun scanInstalledFonts(systemLabels: List<String>): List<TypoFontEntry> {
    val system = List(SYSTEM_TYPEFACE_COUNT) { index ->
        TypoFontEntry(
            label = systemLabels.getOrElse(index) { "系统字体 $index" },
            path = "",
            systemTypeface = index,
        )
    }
    val fontRegex = Regex("(?i).*\\.[ot]tf")
    val files = runCatching {
        File(FileUtils.getPath(appCtx.getExternalFilesDir(null) ?: return@runCatching emptyList(), "font"))
            .listFiles { file -> file.name.matches(fontRegex) }
            ?.sortedBy { it.name }
            ?.map { TypoFontEntry(label = it.name, path = it.absolutePath) }
            .orEmpty()
    }.getOrDefault(emptyList())
    return system + files
}
