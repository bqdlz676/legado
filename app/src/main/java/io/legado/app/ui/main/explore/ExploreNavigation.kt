package io.legado.app.ui.main.explore

import android.content.Context
import android.content.Intent
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.ui.book.read.ink.InkReadActivity
import io.legado.app.utils.startActivity

/**
 * 发现页目标页解析：把页面层 [ExploreTarget] 描述落成既有 Activity 跳转。
 *
 * 目录级入口（无具体实体）不带实体 extra；extra 键口径与阅读气泡路由
 * （OpenPerson / OpenPlace / OpenRelation）保持一致，条目级跳转由气泡侧透传。
 *
 * 壳层（shell 包）只挂槽位、不持有 Context 拉起；发现页所有行级跳转统一经本对象收口，
 * 壳槽不向返回栈压入 Activity（D25 返回栈一致口径）。
 */
internal object ExploreNavigation {

    fun open(context: Context, entry: ContentLibraryEntry) {
        when (val target = entry.target ?: return) {
            is ExploreTarget.ActivityTarget -> openActivity(context, target)
            is ExploreTarget.Book -> Unit
            is ExploreTarget.ShelfManage -> openGroup(context)
            // RSS 订阅主界面是壳内覆盖层，弹起由 [ExploreScreenHost] 截获，本路由不拉起 Activity。
            is ExploreTarget.RssSubscription -> Unit
        }
    }

    /** 继续阅读 / 分组内单本 → 阅读页，extra `bookUrl`（与书架 openBook 同口径）。 */
    fun openBook(context: Context, bookUrl: String) {
        val intent = Intent(context, InkReadActivity::class.java)
        intent.putExtra("bookUrl", bookUrl)
        context.startActivity(intent)
    }

    /** 分组落点 → 书架管理既有宿主（无 extra）。 */
    fun openGroup(context: Context) {
        context.startActivity<BookshelfManageActivity>()
    }

    private fun openActivity(context: Context, target: ExploreTarget.ActivityTarget) {
        val intent = Intent(context, target.activityClass)
        target.extras.forEach { (key, value) -> intent.putExtra(key, value) }
        target.intExtras.forEach { (key, value) -> intent.putExtra(key, value) }
        context.startActivity(intent)
    }
}
