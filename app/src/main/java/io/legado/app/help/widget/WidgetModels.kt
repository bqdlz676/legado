package io.legado.app.help.widget

/**
 * 桌面小组件数据契约与兜底映射（壳层）。
 *
 * 本文件不持有 Android Context、不持有 RemoteViews，展示裁决规则可在纯 JVM 单测内直接调用断言。
 * 诗句语料与在读进度数据源尚未并入集成分支，默认实现返空，由后续接入层替换供给口。
 */

/**
 * 诗句组件展示模型。
 *
 * @property text 诗句正文；空白视为无句。
 * @property source 出处，如《诗经·周南·关雎》；可空，空时画面层隐藏来源行，壳层不展示来源。
 */
data class WidgetPoem(
    val text: String,
    val source: String?,
)

/**
 * 进度组件展示模型。
 *
 * @property bookName 正在读的书名；空白视为无在读。
 * @property chapterName 当前章名；可空。
 * @property progressFraction 阅读进度占比，0 到 1；无在读时为 null。
 * @property recentChars 最近点过的生字，壳层截断到 5 个以内。
 */
data class WidgetProgress(
    val bookName: String?,
    val chapterName: String?,
    val progressFraction: Float?,
    val recentChars: List<String>,
)

/** 诗句组件视图态：占位为 true 时画面只渲染占位文案，不渲染诗句行。 */
data class PoemViewState(
    val showPlaceholder: Boolean,
    val lines: List<String>,
)

/** 进度组件视图态：书名空走书占位；生字空走生字占位；进度占比空表示暂无进度。 */
data class ProgressViewState(
    val showBookPlaceholder: Boolean,
    val bookName: String?,
    val chapterName: String?,
    val progressFraction: Float?,
    val recentChars: List<String>,
    val showCharPlaceholder: Boolean,
)

/** 生字清单上限：规格 4×3 展示最近点过的 5 个生字。 */
const val WIDGET_RECENT_CHAR_LIMIT = 5

/**
 * 诗句兜底映射：入参 null 或正文空白即走占位；否则正文一行入列。
 * 任何 null 与空白形态都有确定画面，不抛异常穿透到 RemoteViews 侧。
 */
fun widgetPoemLines(poem: WidgetPoem?): PoemViewState {
    if (poem == null || poem.text.isBlank()) {
        return PoemViewState(showPlaceholder = true, lines = emptyList())
    }
    return PoemViewState(showPlaceholder = false, lines = listOf(poem.text.trim()))
}

/**
 * 进度兜底映射：
 * 书名空白走书占位；生字去空白后截断到 5 个，全空走生字占位；
 * 进度占比裁剪到 0 到 1，书名空时进度一并置空，不画半截朱砂线。
 */
fun widgetProgressLines(
    bookName: String?,
    chapterName: String?,
    progressFraction: Float?,
    recentChars: List<String>,
): ProgressViewState {
    val bookBlank = bookName.isNullOrBlank()
    val chars = recentChars
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .take(WIDGET_RECENT_CHAR_LIMIT)
    val chapter = chapterName?.trim()?.takeIf { it.isNotBlank() }
    val fraction = if (bookBlank || progressFraction == null) {
        null
    } else {
        progressFraction.coerceIn(0f, 1f)
    }
    return ProgressViewState(
        showBookPlaceholder = bookBlank,
        bookName = bookName?.trim()?.takeIf { it.isNotBlank() },
        chapterName = chapter,
        progressFraction = fraction,
        recentChars = chars,
        showCharPlaceholder = chars.isEmpty(),
    )
}
