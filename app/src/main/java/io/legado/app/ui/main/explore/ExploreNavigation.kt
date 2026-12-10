package io.legado.app.ui.main.explore

import android.content.Context
import android.content.Intent
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.utils.startActivity

/**
 * 发现页目标页解析：把页面层 [ExploreTarget] 描述落成既有 Activity 跳转。
 *
 * 目录级入口（无具体实体）不带实体 extra；extra 键口径与阅读气泡路由
 * （OpenPerson / OpenPlace / OpenRelation）保持一致，条目级跳转由气泡侧透传。
 */
internal object ExploreNavigation {

    fun open(context: Context, entry: ContentLibraryEntry) {
        when (val target = entry.target ?: return) {
            is ExploreTarget.ActivityTarget -> openActivity(context, target)
            is ExploreTarget.Book -> Unit
            is ExploreTarget.ShelfManage -> context.startActivity<BookshelfManageActivity>()
        }
    }

    private fun openActivity(context: Context, target: ExploreTarget.ActivityTarget) {
        val intent = Intent(context, target.activityClass)
        target.extras.forEach { (key, value) -> intent.putExtra(key, value) }
        target.intExtras.forEach { (key, value) -> intent.putExtra(key, value) }
        context.startActivity(intent)
    }
}
