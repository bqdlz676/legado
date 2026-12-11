package io.legado.app.ui.book.read.ink

/**
 * 正文链接打开路由（B1 内部章 / B2 章内锚点 / B3 外链 / B4 脚注转交）。
 *
 * 职责边界：
 *  - **只做编排**：URL 分类归 [InkLinkRouter]；打开意图裁决归 [InkLinkOpenCore]；
 *    几何命中归 [InkMediaHitResolver]；章 / 页 / 位真值唯一在 `ReadBook`，本件不存第二份
 *    章文本 / 页码镜像；
 *  - 端口 [InkLinkPort] 由装配层（`InkReaderBook`）把控制器与 `ReadBook` 能力灌进来；
 *    本件不持 Activity / View / Context，普通 JVM 单测可用假端口构造；
 *  - `InkLinkRouter.kt` 为只读复用件，本批不改；脚注面板归独占脚注批次，本链只做转交占位。
 *
 * 四条链路：
 *  1. **内部章**：裁决命中章引用 → 端口解析章序（core 越界夹首末）→ `openChapter`；
 *  2. **章内锚点**：端口定位本章字符位 → `openChapter(当前章, 锚点位)`；
 *  3. **外链**：交端口 `openExternal`；端口返回失败 → 按 core 兜底 key 出提示；
 *  4. **脚注引用**：`deferToFootnote` 转交脚注批次，本链不开面板。
 *
 * 未闭合并（见桶内 `未闭合.md`）：外链确认弹窗 / Intent 唤起槽位、章引用标题匹配口径、
 * 锚点注册表均在装配层 / 邻线，本批冻结件 0 改动。
 */
class InkLinkOpenRoute(private val port: InkLinkPort) {

    /**
     * 正文点中链接裁决（壳在出气泡 / 翻页之前先调本件）。
     *
     * 几何命中复用 [InkMediaHitResolver]；命中 `Link` 且 `linkUrl` 非空才进分类裁决。
     *
     * @return `true` = 已消费（已出跳转 / 已交外链 / 已转交脚注，调用侧不得再出气泡 / 翻页）；
     *         `false` = 未命中链接或不动作，交回原链路。
     */
    fun onTapLink(x: Float, y: Float): Boolean {
        val transform = port.hitTransform()
        val targets = port.pageLinkTargets()
        val hit = InkMediaHitResolver.resolve(x, y, targets, transform) ?: return false
        val url = hit.linkUrl?.trim().orEmpty()
        if (url.isEmpty()) return false
        return dispatch(url)
    }

    /**
     * 直开链接（命中面已带 URL、无需几何裁决时的入口，例如字符命中对象直出 `linkUrl`）。
     *
     * @return `true` = 已消费；`false` = 空白 / 不动作，交回原链路。
     */
    fun openUrl(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return false
        return dispatch(raw)
    }

    /** 分类 → core 裁决 → 端口执行；NoAction 一律不吞点击。 */
    private fun dispatch(url: String): Boolean {
        val target = InkLinkRouter.classify(url)
        val context = LinkOpenContext(
            currentChapterIndex = port.currentChapterIndex(),
            chapterCount = port.chapterCount(),
            resolvedChapterIndex = (target as? InkLinkTarget.InternalChapter)
                ?.let { port.chapterIndexForRef(it.chapterUrl) },
            anchorCharPos = (target as? InkLinkTarget.Anchor)?.let { port.anchorCharPos(it.ref) },
        )
        return when (val action = InkLinkOpenCore.decide(target, context)) {
            is LinkAction.OpenInternalChapter -> {
                port.openChapter(action.chapterIndex, action.chapterPos)
                true
            }

            is LinkAction.OpenAnchor -> {
                port.openChapter(action.chapterIndex, action.chapterPos)
                true
            }

            is LinkAction.OpenExternal -> {
                val opened = port.openExternal(action.url)
                if (!opened) port.showMessage(action.failMessageKey)
                true
            }

            is LinkAction.DeferredToFootnote -> {
                port.deferToFootnote(action.id)
                true
            }

            is LinkAction.NoAction -> {
                action.messageKey?.let { port.showMessage(it) }
                false
            }
        }
    }
}

/**
 * 链接路由端口：章 / 页 / 位 / 解析 / 外链 / 提示 / 转交七类能力由装配层灌入。
 *
 * 约定：所有读方法必须回源唯一状态源（`ReadBook` / `InkReadController`），端口实现侧
 * 不缓存、不改写引擎口径；外链 Intent / Uri / 外部 App 唤起全在实现侧，接口签名不暴露
 * Android 框架类型。
 */
interface InkLinkPort {

    /** 屏幕 → 内容坐标逆映射参数（→ 由控制器当前 View 尺寸 / 缩放平移构建）。 */
    fun hitTransform(): InkHitTransform

    /** 当前页链接目标（→ 由 `controller.currentTextPage()` 的 `TextHtmlColumn` 构建）。 */
    fun pageLinkTargets(): List<InkMediaTarget>

    /** 当前章序号（→ `ReadBook.durChapterIndex`）。 */
    fun currentChapterIndex(): Int

    /** 全书章数（→ `ReadBook.chapterSize`）。 */
    fun chapterCount(): Int

    /** 内部章引用 → 章序号；章标题 / URL 未匹配返回 `null`（匹配口径见 `接入点.md`）。 */
    fun chapterIndexForRef(ref: String): Int?

    /** 章内锚点名 → 本章字符位；锚点未定位返回 `null`。 */
    fun anchorCharPos(ref: String): Int?

    /** 跳章 / 页（→ `InkReadController.openChapter(chapterIndex, durChapterPos)`）。 */
    fun openChapter(chapterIndex: Int, chapterPos: Int)

    /**
     * 唤起外部通道（→ 装配层 `Intent(ACTION_VIEW)` + 包管理解析）。
     * @return `true` = 已交外部通道；`false` = 无可唤起目标 / 唤起失败，端口侧不出 Intent。
     */
    fun openExternal(url: String): Boolean

    /** 出兜底提示（→ 装配层 stringRes 映射 + toast；key 定义在 [InkLinkOpenCore]）。 */
    fun showMessage(messageKey: String)

    /** 转交脚注批次（→ 脚注面板通道；本链不开面板）。 */
    fun deferToFootnote(id: String)
}
