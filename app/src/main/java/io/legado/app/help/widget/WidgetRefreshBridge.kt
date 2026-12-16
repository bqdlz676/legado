package io.legado.app.help.widget

import android.content.Context

/**
 * 小组件对外刷新槽。
 *
 * 定时侧（每日 8 点）调 [refreshPoem]；阅读侧每次翻页调 [refreshProgress]。
 * 内部走 [LegadoWidgetProvider.refresh] 遍历对应类型的全部已添加实例，无实例时直接返回，不报错。
 */
object WidgetRefreshBridge {

    /** 刷新诗句组件全部实例；8 点精刷由定时任务侧触发，不走系统周期刷新。 */
    fun refreshPoem(context: Context) {
        LegadoWidgetProvider.refresh(context, WidgetPoem2x1Provider::class.java)
    }

    /** 刷新两个进度组件全部实例；翻页回调调用，保证竖线与章名随进度更新。 */
    fun refreshProgress(context: Context) {
        LegadoWidgetProvider.refresh(context, WidgetProgress4x1Provider::class.java)
        LegadoWidgetProvider.refresh(context, WidgetProgress4x3Provider::class.java)
    }
}
