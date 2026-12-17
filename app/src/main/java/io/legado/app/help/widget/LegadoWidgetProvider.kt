package io.legado.app.help.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import io.legado.app.R
import io.legado.app.ui.welcome.WelcomeActivity

/**
 * 小组件壳层公共基类：三份尺寸共用刷新与整块点击跳转逻辑。
 * 子类只声明布局资源与绑定口径；数据一律取 [WidgetProviderRegistry]，空数据兜底由 Models 纯函数裁决。
 */
abstract class LegadoWidgetProvider : AppWidgetProvider() {

    /** 子类返回自己的 RemoteViews 布局资源 id。 */
    protected abstract val layoutRes: Int

    /** 子类把供给口数据绑到 views；空数据形态由 Models 纯函数裁决为占位。 */
    protected abstract fun bind(context: Context, views: RemoteViews)

    final override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val views = RemoteViews(context.packageName, layoutRes)
        bind(context, views)
        views.setOnClickPendingIntent(R.id.widget_root, openHomePendingIntent(context))
        for (id in appWidgetIds) {
            manager.updateAppWidget(id, views)
        }
    }

    /** 整块点击进落文主入口（欢迎壳）；后续接入层可在此补 extra 指向具体在读书。 */
    private fun openHomePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WelcomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getActivity(context, REQUEST_HOME, intent, flags)
    }

    companion object {

        private const val REQUEST_HOME = 1001

        /**
         * 刷新槽：定时（每日 8 点）或翻页回调调用，按组件类型更新全部已添加实例。
         * 实例由本基类反射构造后走 onUpdate，避免子类各自重复 manager 遍历口径。
         */
        fun refresh(context: Context, provider: Class<out AppWidgetProvider>) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, provider)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val instance = provider.getDeclaredConstructor().newInstance()
            instance.onUpdate(context, manager, ids)
        }
    }
}
