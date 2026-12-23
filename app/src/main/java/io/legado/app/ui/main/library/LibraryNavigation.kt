package io.legado.app.ui.main.library

import android.content.Context
import android.content.Intent

/**
 * 馆藏跨页跳转收口（X86 / X94）：复用既有宿主与深链 extra，不新造第二套页面。
 *
 * 深链参数契约（与发现页库藏入口逐字对齐）：
 * - 典故方向：拉起 [AllusionIndexActivity]，extra [AllusionIndexActivity.EXTRA_ENTRY_ID]（`entryId`）直达典故条目；
 * - 字典 / 地名方向：拉起 [LibraryIndexActivity]，extra [LibraryIndexActivity.EXTRA_LIBRARY_MODE]（`libraryMode`）
 *   与 [LibraryIndexActivity.EXTRA_ENTRY_ID]（`entryId`）。
 * 两套宿主的直达条目主键 extra 共用同一键名 `entryId`（`EXTRA_ENTRY_ID`），不另造第二套深链键名；
 * 空串为目录级进入，宿主反查落空时退回目录并由浏览页给可读提示。
 */
object LibraryNavigation {

    /**
     * 打开指定馆藏分册。
     *
     * @param mode 目标分册；
     * @param entryId 直达条目主键（字头 / 词形 / placeId / 典故 id）；空串只进目录。
     */
    fun openLibraryEntry(context: Context, mode: LibraryMode, entryId: String) {
        val trimmed = entryId.trim()
        when (mode) {
            LibraryMode.ALLUSION -> {
                // 典故 → 典故名录宿主：直达条目共用 AllusionIndexActivity.EXTRA_ENTRY_ID（entryId）。
                val intent = Intent(context, AllusionIndexActivity::class.java).apply {
                    if (trimmed.isNotBlank()) {
                        putExtra(AllusionIndexActivity.EXTRA_ENTRY_ID, trimmed)
                    }
                }
                context.startActivity(intent)
            }
            LibraryMode.DICT, LibraryMode.PLACE -> {
                val intent = Intent(context, LibraryIndexActivity::class.java).apply {
                    putExtra(LibraryIndexActivity.EXTRA_LIBRARY_MODE, mode.wire)
                    if (trimmed.isNotBlank()) {
                        putExtra(LibraryIndexActivity.EXTRA_ENTRY_ID, trimmed)
                    }
                }
                context.startActivity(intent)
            }
        }
    }
}
