package io.legado.app.ui.book.read.ink

/**
 * 落文 · 阅读页真空态文案（U5 真空态四态的唯一出处，长计划 N-002）。
 *
 * 为什么单独抽一个纯 Kotlin 件而不直接写死在 Compose 里：
 * 1. 四态的文案是「用户看到的唯一解释」，改动会被产品与验收逐字比对，放在可单测的对象里才能锁住；
 * 2. Compose 面与自绘壳（VerticalPageView）两条渲染路径都要同一套文案，写死在两边必然漂移。
 *
 * 文案口径（不许合并同义）：
 * - 无书：告诉用户去哪儿找书，不是报错；
 * - 无章：书在、章没就绪，属「等」不属「坏」，所以不给重试按钮而给等待说明；
 * - 空章：章在、正文确实空，属「数据缺」，给换章指引；
 * - 排版失败：章有正文但引擎没出页，属「可重试的坏」，必须给重试。
 */
object InkEmptyStates {

    /**
     * 空态文案包：标题一行 + 说明一行 + 是否可重试。
     *
     * @property kind 回指它所属的文字面状态，供将来按态分流图标 / 动作使用。
     *   注意：本字段只承接 [InkTextPageState] 五种原生态；离线无缓存这类「非排版态」
     *   会借用一个占位态（见 [InkOfflinePolicy]）。在界面真的按 [kind] 分流之前，
     *   消费方一律只看 [title] / [detail] / [retryable]，不要读 [kind] 判动作；
     *   将来分流时若要区分离线无缓存，应给 sealed 状态集补一个独立成员，或另立一套
     *   与文字面状态解耦的空态分类，而不是继续把它压进 [NoChapter]。
     */
    data class InkEmptyHint(
        val kind: InkTextPageState,
        val title: String,
        val detail: String,
        val retryable: Boolean,
    )

    const val TITLE_NO_BOOK = "还没有打开书"
    const val DETAIL_NO_BOOK = "从书架选一本，或在搜索里输入书名开始阅读"

    const val TITLE_NO_CHAPTER = "章节还没载入"
    const val DETAIL_NO_CHAPTER = "正在解析本章，稍候片刻；目录里的章节会按顺序载入"

    const val TITLE_EMPTY_CONTENT = "本章暂无正文"
    const val DETAIL_EMPTY_CONTENT = "这一章只有标题或占位段，翻到下一章继续读"

    const val TITLE_LAYOUT_FAILED = "本章排版未出页"
    const val DETAIL_LAYOUT_FAILED = "正文在但分页没有产出，重试一次；仍失败可切换字号或横排再试"

    /**
     * 状态 → 文案。就绪态返回 null（调用方据此不叠空态层）。
     *
     * 为什么地板态不返回兜底文案：给就绪态也返回一句话会让「空态层」在每次翻页时闪一下，
     * 比没有兜底更糟；未识别的未来状态则由 [fallback] 单独兜。
     */
    fun hintFor(state: InkTextPageState): InkEmptyHint? = when (state) {
        is InkTextPageState.Ready -> null
        is InkTextPageState.NoBook -> InkEmptyHint(
            kind = state, title = TITLE_NO_BOOK, detail = DETAIL_NO_BOOK, retryable = false,
        )
        is InkTextPageState.NoChapter -> InkEmptyHint(
            kind = state, title = TITLE_NO_CHAPTER, detail = DETAIL_NO_CHAPTER, retryable = false,
        )
        is InkTextPageState.EmptyContent -> InkEmptyHint(
            kind = state, title = TITLE_EMPTY_CONTENT, detail = DETAIL_EMPTY_CONTENT, retryable = false,
        )
        is InkTextPageState.LayoutFailed -> InkEmptyHint(
            kind = state, title = TITLE_LAYOUT_FAILED, detail = DETAIL_LAYOUT_FAILED, retryable = true,
        )
    }

    /** 兜底文案：未来新增状态忘了写映射时用，语气中性、可重试，不冒充具体原因。 */
    fun fallback(state: InkTextPageState): InkEmptyHint = InkEmptyHint(
        kind = state,
        title = "这一页暂时没有内容",
        detail = "重试一次；仍为空可退出重进本书",
        retryable = true,
    )
}
