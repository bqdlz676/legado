package io.legado.app.ui.main.library

import android.content.Context
import android.content.Intent

/**
 * 馆藏跨页跳转收口（X86）：复用既有宿主 [LibraryIndexActivity] 与深链 extra，
 * 不新造第二套页面。
 *
 * 深链参数契约（与发现页库藏入口逐字对齐）：
 * - [LibraryIndexActivity.EXTRA_LIBRARY_MODE]：分册 wire（dict / place / allusion）；
 * - [LibraryIndexActivity.EXTRA_ENTRY_ID]：直达条目主键；空串为目录级进入，
 *   宿主反查落空时退回目录并由浏览页给可读提示。
 */
object LibraryNavigation {

    /**
     * 打开指定馆藏分册。
     *
     * @param mode 目标分册；
     * @param entryId 直达条目主键（字头 / 词形 / placeId / 典故 id）；空串只进目录。
     */
    fun openLibraryEntry(context: Context, mode: LibraryMode, entryId: String) {
        val intent = Intent(context, LibraryIndexActivity::class.java).apply {
            putExtra(LibraryIndexActivity.EXTRA_LIBRARY_MODE, mode.wire)
            if (entryId.isNotBlank()) {
                putExtra(LibraryIndexActivity.EXTRA_ENTRY_ID, entryId.trim())
            }
        }
        context.startActivity(intent)
    }
}
