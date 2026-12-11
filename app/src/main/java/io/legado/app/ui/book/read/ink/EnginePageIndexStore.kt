package io.legado.app.ui.book.read.ink

import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * 引擎页序号独立持久化件。
 *
 * 〔主备口径〕
 * - 主：每页落版时把引擎页序号 + 行序号区间 + 章内字符锚点落盘；重进阅读页按引擎页序号
 *   恢复位置，不再只靠字符偏移反解页。
 * - 备：存档缺失 / 写坏 / 章号不符 → 读回 null，调用方回落既有字符偏移定位；不造假页序。
 *
 * 〔口径〕键 `ink.enginePageMark.<bookUrl>`，值为逗号分隔裸串；坏行 / 类型不符按没存过处理。
 * 不写 assets / 仓库，不落测试断言；IO 异常由偏好层兜底，本件不抛穿透到阅读页。
 */
internal object EnginePageIndexStore {

    private const val KEY_PREFIX = "ink.enginePageMark."

    /** 一次引擎页位置标记。 */
    data class EnginePageMark(
        val chapterIndex: Int,
        val enginePageIndex: Int,
        val firstSlot: Int,
        val lastSlot: Int,
        val chapterPos: Int,
        val savedAt: Long,
    )

    private fun key(bookUrl: String) = KEY_PREFIX + bookUrl

    /** 落盘当前页标记；bookUrl 空直接不落。 */
    fun save(bookUrl: String, mark: EnginePageMark) {
        if (bookUrl.isBlank()) return
        val raw = listOf(
            mark.chapterIndex,
            mark.enginePageIndex,
            mark.firstSlot,
            mark.lastSlot,
            mark.chapterPos,
            mark.savedAt,
        ).joinToString(",")
        appCtx.defaultSharedPreferences.putPrefString(key(bookUrl), raw)
    }

    /** 读回指定章标记；章号不符 / 坏串 / 缺失返回 null。 */
    fun load(bookUrl: String, chapterIndex: Int): EnginePageMark? {
        if (bookUrl.isBlank()) return null
        val raw = appCtx.defaultSharedPreferences.getString(key(bookUrl), null) ?: return null
        val parts = raw.split(",")
        if (parts.size != 6) return null
        val chapterIdx = parts[0].trim().toIntOrNull() ?: return null
        val enginePageIndex = parts[1].trim().toIntOrNull() ?: return null
        val firstSlot = parts[2].trim().toIntOrNull() ?: return null
        val lastSlot = parts[3].trim().toIntOrNull() ?: return null
        val chapterPos = parts[4].trim().toIntOrNull() ?: return null
        val savedAt = parts[5].trim().toLongOrNull() ?: return null
        val mark = EnginePageMark(
            chapterIndex = chapterIdx,
            enginePageIndex = enginePageIndex,
            firstSlot = firstSlot,
            lastSlot = lastSlot,
            chapterPos = chapterPos,
            savedAt = savedAt,
        )
        return mark.takeIf { it.chapterIndex == chapterIndex }
    }

    /** 清掉某书存档；换章 / 重读由调用方决定何时调用。 */
    fun clear(bookUrl: String) {
        if (bookUrl.isBlank()) return
        appCtx.defaultSharedPreferences.edit().remove(key(bookUrl)).apply()
    }
}
