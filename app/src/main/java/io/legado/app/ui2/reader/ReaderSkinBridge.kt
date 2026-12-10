package io.legado.app.ui2.reader

import androidx.compose.runtime.mutableStateOf
import io.legado.app.model.ReadBook
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 新皮章节快照：正文纯文本 + 章节内字符偏移 + 章节序号（换章变化探测用）。
 * 纯数据，零 Compose 依赖；EMPTY 为未加载兜底。
 */
internal data class ReaderChapterSnapshot(
    val chapterIndex: Int,
    val text: String,
    val offset: Int,
) {
    companion object {
        val EMPTY = ReaderChapterSnapshot(-1, "", 0)
    }
}

/**
 * 新皮浮层开合状态：目录 / 设置两档；None 为不叠加。
 * 状态由宿主壳组合期读取，[ReaderSkinBridge.clear] 随 detach 一并复位。
 */
internal enum class ReaderOverlayKind { None, Toc, Settings }

/**
 * 新皮 ↔ 老阅读模型的章节状态观察点（轻量单例）。
 *
 * 链路：Activity 在老链路章节内容更新回调（`upContent` / `contentLoadFinish`）里调
 * [notifyChapterChanged]；[ReaderSkinHost] 订阅 [snapshot]，章节文本 / 偏移变化后重喂分页。
 *
 * 边界：
 * - 不注册 `ReadBook.CallBack` 第二槽（唯一槽位被宿主 Activity 占用），不新造数据源；
 *   正文与偏移沿用 [ReaderChapterSource] 窄桥；
 * - 不直接改 `durChapterIndex`；上一章 / 下一章走老链路既有入口（`keyPage` 委托 →
 *   `ReadBook.openChapter`），本桥只回灌文本与进度；
 * - [clear] 供 detach 时清空快照，避免残留上一章文字；重复 attach 由 Host 重读快照，不重复注册。
 */
internal object ReaderSkinBridge {

    private val state = mutableStateOf(ReaderChapterSnapshot.EMPTY)
    private val overlayState = mutableStateOf(ReaderOverlayKind.None)
    private val skinState = mutableStateOf(ReaderSkinPrefs.readActiveSkin())
    private val configVersionState = mutableStateOf(0)

    /** 当前章节快照；Host 组合期读取，快照变化触发重喂。 */
    val snapshot: ReaderChapterSnapshot get() = state.value

    /** 当前浮层开合状态；Host 组合期读取，浮层变化触发叠加层重绘。 */
    val overlay: ReaderOverlayKind get() = overlayState.value

    /** 当前皮肤契约；皮肤切换后由 [refreshSkin] 刷新，Host 读取触发重绘。 */
    val activeSkin: SkinSpec get() = skinState.value

    /** 排版配置版本号；字号 / 行距 / 边距 / 翻页方式写入后自增，Host 读取触发分页重算。 */
    val configVersion: Int get() = configVersionState.value

    /** 重读老皮配置与皮肤 id，刷新皮肤契约状态。 */
    fun refreshSkin() {
        skinState.value = ReaderSkinPrefs.readActiveSkin()
    }

    /** 排版配置改动后自增版本号；不直接改章节快照。 */
    fun bumpConfigVersion() {
        configVersionState.value++
    }

    /** 打开目录浮层；不重复注册观察点。 */
    fun openToc() {
        overlayState.value = ReaderOverlayKind.Toc
    }

    /** 打开设置浮层。 */
    fun openSettings() {
        overlayState.value = ReaderOverlayKind.Settings
    }

    /** 收起浮层；不改动章节快照。 */
    fun closeOverlay() {
        overlayState.value = ReaderOverlayKind.None
    }

    /**
     * 走老皮既有入口跳转章节；不自行改 `durChapterIndex`，
     * 换章文本 / 偏移由 Activity 回调链路经 [notifyChapterChanged] 回灌。
     */
    fun openChapter(index: Int) {
        ReadBook.openChapter(index)
    }

    /**
     * 从窄桥重读当前章节正文纯文本与章节内字符偏移，刷新快照。
     * 章节尚未加载完成时正文为空，Host 走空页兜底，不崩。
     */
    fun notifyChapterChanged() {
        state.value = ReaderChapterSnapshot(
            chapterIndex = ReadBook.durChapterIndex,
            text = ReaderChapterSource.chapterText(),
            offset = ReaderChapterSource.chapterOffset(),
        )
    }

    /**
     * 进度回写：把新皮当前页首字符偏移写入老皮 `durChapterPos`，并走既有 `saveRead()` 落库。
     * 退出再进据此复原到同章附近；不触碰章节序号。
     */
    fun persistProgress(offset: Int) {
        ReadBook.durChapterPos = offset.coerceAtLeast(0)
        ReadBook.saveRead()
    }

    /** detach 时清空快照与浮层状态；叠加层摘除后不留上一章文本或残留开合浮层。 */
    fun clear() {
        state.value = ReaderChapterSnapshot.EMPTY
        overlayState.value = ReaderOverlayKind.None
    }
}
