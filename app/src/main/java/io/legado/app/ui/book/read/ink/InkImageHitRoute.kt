package io.legado.app.ui.book.read.ink

/**
 * 正文图片命中路由（C1：点中正文图 → 开图集；C2：关闭回原位）。
 *
 * 职责边界：
 *  - **只做编排**：几何命中裁决归 [InkMediaHitResolver]；原位记录 / 回跳决策归 [InkGalleryReturnCore]；
 *    跨章待命目标生命周期归纯 JVM [InkGalleryPendingReturn]；图集 refs / 序号 / 缩放态归独占件
 *    [InkImageGalleryState]；章 / 页 / 位真值唯一在 `ReadBook`，本件不存第二份章文本 / 页码镜像；
 *  - 端口 [InkGalleryPort] 由装配层把控制器与 `ReadBook` 能力灌进来；本件不持 Activity / View / Context，
 *    普通 JVM 单测可用假端口构造。
 *
 * 三条链路：
 *  1. **点正文图 → 开图集**：端口出当前页图片目标 + 变换 → resolver 裁决；命中 `Image` 且 src 非空、
 *     章图集非空 → 记原位、开图集；旧待命目标先作废（再开图集只认本次原位）；命中空白 / 越界 /
 *     非图片种类 / 无图 → 不吞点击，交回原链路；
 *  2. **关闭回原位**：[dismiss] 取 core 决策；同页只关；跨页同章一次 `openChapter(章, 原位位)`；
 *     跨章走两段式：先登记待命目标并第一段 `openChapter(章, 0)` 到章首，章真正切到目标章后由
 *     [onChapterSettled] 比对命中，第二段 `openChapter(章, 原位位)` 落回原位页；决策取出后原位即清空；
 *  3. **空图集**：refs 空不开浮层，也不记原位。
 *
 * 两段式插曲闸：章没到目标章 → [onChapterSettled] 不出跳、待命保留；用户自己翻页 / 进度跳转 →
 * 装配层调 [invalidatePending] 主动作废；连续两次打开图集 → 后一次登记覆盖前一次待命。
 */
class InkImageHitRoute(private val port: InkGalleryPort) {

    /** 图集状态机（独占件）；refs 空即关闭态。 */
    val gallery: InkImageGalleryState = InkImageGalleryState()

    /** 打开图集时记下的原位；`null` = 无可回原位（空图集 / 已回跳 / 已收摊）。 */
    var origin: GalleryOrigin? = null
        private set

    /** 跨章两段式待命目标（纯 JVM 状态机）；`null` = 无待命中。 */
    private val pendingReturn = InkGalleryPendingReturn()

    /** 待命目标只读视图（装配层 / 测试观察用）；`null` = 无待命。 */
    val pending: GalleryReturnPending? get() = pendingReturn.pending

    /**
     * 正文点中裁决（壳在气泡 / 翻页之前先调本件）。
     *
     * @return `true` = 已消费（开了图集，调用侧不得再出气泡 / 翻页）；`false` = 未命中图片，交回原链路。
     */
    fun onTapImage(x: Float, y: Float): Boolean {
        val transform = port.hitTransform()
        val targets = port.pageImageTargets()
        val hit = InkMediaHitResolver.resolve(x, y, targets, transform) ?: return false
        if (hit.kind != InkMediaKind.Image) return false
        val src = hit.src?.trim().orEmpty()
        if (src.isEmpty()) return false

        val refs = port.chapterImageRefs()
        if (refs.isEmpty()) return false

        // 再开图集：旧待命目标作废，本次原位重新记录，旧回跳不残留。
        pendingReturn.invalidate()
        val index = refs.indexOfFirst { it.src == src }.coerceIn(0, refs.lastIndex)
        origin = InkGalleryReturnCore.recordOpen(
            chapterIndex = port.currentChapterIndex(),
            pageIndex = port.currentPageIndex(),
            chapterPos = port.currentChapterPos(),
            galleryNonEmpty = refs.isNotEmpty(),
        )
        gallery.open(refs, index)
        return true
    }

    /**
     * 关闭图集并按决策回原位（浮层「关闭」/ 返回通道调）。
     *
     * @return `true` = 有原位并已按决策收摊（跨章 / 跨页已发起回跳，同页只关）；`false` = 无可回原位，
     *         调用侧不得假装成功。
     */
    fun dismiss(): Boolean {
        val recorded = origin ?: return false
        val decision = InkGalleryReturnCore.decide(
            origin = recorded,
            currentChapterIndex = port.currentChapterIndex(),
            currentPageIndex = port.currentPageIndex(),
            chapterCount = port.chapterCount(),
            pageCount = port.pageCount(recorded.chapterIndex),
        )
        // 回跳目标取出即清空，不残留。
        origin = null
        gallery.close()
        if (decision == null || decision.kind == GalleryReturnKind.SamePage) return true
        when (decision.kind) {
            GalleryReturnKind.CrossPage ->
                port.openChapter(decision.chapterIndex, decision.chapterPos)
            GalleryReturnKind.CrossChapter -> {
                // 两段式第一段：登记待命目标，开章到章首；章真正切到目标章后由 onChapterSettled 补第二段。
                pendingReturn.register(decision.chapterIndex, decision.chapterPos)
                port.openChapter(decision.chapterIndex, 0)
            }
            GalleryReturnKind.SamePage -> Unit
        }
        return true
    }

    /**
     * 章 / 页稳定后回源比对待命目标（装配层在章切换 / 翻页后的 settle 效应里调）。
     *
     * 判据只有一条：当前章号 == 待命章号 → 命中即清，第二段 `openChapter(章, 原位位)`；
     * 章号不符 → 待命保留不动，不出跳；无待命 → 空操作。不做 sleep / 轮询等待章到达。
     */
    fun onChapterSettled() {
        val target = pendingReturn.match(port.currentChapterIndex()) ?: return
        port.openChapter(target.chapterIndex, target.chapterPos)
    }

    /**
     * 主动作废待命目标：用户自己翻页 / 进度跳转 / 再开图集前由装配层调，
     * 清掉跨章待命，避免插曲状态把读者送到错页。
     */
    fun invalidatePending() {
        pendingReturn.invalidate()
    }
}

/**
 * 图集路由端口：章 / 页 / 位 / 目标 / 跳章五类能力由装配层灌入。
 *
 * 约定：所有读方法必须回源唯一状态源（`ReadBook` / `InkReadController`），端口实现侧不缓存、
 * 不改写引擎口径；图片目标由当前页 `TextPage` 的 `ImageColumn` 构建（rect 为内容坐标）。
 */
interface InkGalleryPort {

    /** 屏幕 → 内容坐标逆映射参数（→ 由控制器当前 View 尺寸 / 缩放平移构建）。 */
    fun hitTransform(): InkHitTransform

    /** 当前页图片目标（→ 由 `controller.currentTextPage()` 的 `ImageColumn` 构建）。 */
    fun pageImageTargets(): List<InkMediaTarget>

    /** 当前章图集 refs（章内各页 `ImageColumn.src` 去重保序；空章返回空表）。 */
    fun chapterImageRefs(): List<InkImageRef>

    /** 当前章序号（→ `ReadBook.durChapterIndex`）。 */
    fun currentChapterIndex(): Int

    /** 当前页序号 0 基（→ `ReadBook.durPageIndex`）。 */
    fun currentPageIndex(): Int

    /** 当前章内字符位（→ `ReadBook.durChapterPos`）。 */
    fun currentChapterPos(): Int

    /** 全书章数（→ `ReadBook.curTextChapter.chaptersSize`；`ReadBook` 上**没有** `chapterSize` 字段，已核）。 */
    fun chapterCount(): Int

    /** 指定章页数（→ `chapter.pageSize`；章越界 / 未加载返回 0，core 按章首停降级）。 */
    fun pageCount(chapterIndex: Int): Int

    /** 跳章 / 页（→ `InkReadController.openChapter(chapterIndex, durChapterPos)`）。 */
    fun openChapter(chapterIndex: Int, chapterPos: Int)
}
