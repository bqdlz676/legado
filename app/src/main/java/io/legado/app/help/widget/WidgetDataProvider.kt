package io.legado.app.help.widget

/**
 * 小组件数据供给契约。
 *
 * 后续诗句语料线与在读进度线接入时，实现本接口并经 [WidgetProviderRegistry] 替换默认空实现；
 * Provider、布局与刷新槽不随数据源更换而改动。
 */
interface WidgetDataProvider {

    /** 今日诗句；无句返 null，由壳层走占位。 */
    fun poem(): WidgetPoem?

    /** 当前在读；无书返空字段，由壳层走占位。 */
    fun progress(): WidgetProgress
}

/** 默认空实现：诗句 null、在读空、生字空表；壳层据此渲染占位，不崩、不留空白态。 */
object DefaultWidgetDataProvider : WidgetDataProvider {

    override fun poem(): WidgetPoem? = null

    override fun progress(): WidgetProgress = WidgetProgress(
        bookName = null,
        chapterName = null,
        progressFraction = null,
        recentChars = emptyList(),
    )
}

/** 供给口注册处：进程内单例；接入层只换实现，不动 Provider 与布局。 */
object WidgetProviderRegistry {

    @Volatile
    private var provider: WidgetDataProvider = DefaultWidgetDataProvider

    fun set(provider: WidgetDataProvider) {
        this.provider = provider
    }

    fun get(): WidgetDataProvider = provider
}
