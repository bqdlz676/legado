package io.legado.app.ui2.reader

import android.app.Activity
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.reader.unresolved.UnresolvedBridge
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 新皮叠加层安装器：把 [ReaderSkinHost] 以叠加层方式挂到老阅读页容器上。
 *
 * 背景：宿主是老 View 体系的 Activity（非 Compose 场景），布局 res 不允许改动；
 * 这里代码创建 [ComposeView]，宿主 Activity（AppCompatActivity）经视图树提供
 * 生命周期 / ViewModelStore / SavedStateRegistry Owner，组合随宿主安全创建与回收。
 *
 * 开关：[ENABLED] 置 false 时不挂载叠加层，阅读页回到老渲染链路；本刀不改 res、不改 Manifest。
 *
 * 章节正文与阅读偏移经 [ReaderChapterSource] 窄桥取老链路已有状态；分页 / 页数由
 * [ReaderSkinHost] 内部分页器实算，不再使用老占位页数。
 */
object ReaderSkinInstaller {

    /** 一键回退开关：false = 不挂新皮叠加层，老渲染链路原样生效。 */
    const val ENABLED: Boolean = true

    @Volatile
    private var overlay: ComposeView? = null

    /**
     * 安装叠加层。重复调用时先摘掉旧层，避免叠两层。
     *
     * @param activity 宿主 Activity（本仓 BaseActivity 继承 AppCompatActivity，自带视图树 Owner）。
     * @param container 阅读页容器（ReadView，FrameLayout），叠加层 match 父级盖在其上。
     * @param skin 注入宿主壳的皮肤契约。
     * @param pageIndex 兼容老调用：章节内字符偏移（老链路曾误作页序号传入），作为初始阅读位置；<0 时回落 [initialOffset]。
     * @param pageCount 兼容老调用占位：新皮页数由分页器实算，本入参不再供给 Host。
     * @param onTurn 翻页裁决回调，页角交回外部老翻页入口落页。
     * @param onMenuTap 中点分区回调，唤起老皮菜单。
     * @param chapterText 章节纯文本；缺省取窄桥当前章节正文。
     * @param initialOffset 缺省阅读偏移（章节内字符偏移）；缺省取窄桥当前进度。
     */
    fun install(
        activity: Activity,
        container: ViewGroup,
        skin: SkinSpec,
        pageIndex: Int,
        pageCount: Int,
        onTurn: (Corner) -> Unit,
        onMenuTap: () -> Unit,
        chapterText: String = ReaderChapterSource.chapterText(),
        initialOffset: Int = ReaderChapterSource.chapterOffset(),
    ) {
        overlay?.let { container.removeView(it) }

        val composeView = ComposeView(activity)
        val startOffset = pageIndex.takeIf { it >= 0 } ?: initialOffset

        composeView.setContent {
            ReaderSkinHost(
                skin = skin,
                chapterText = chapterText,
                initialOffset = startOffset,
                onTurn = onTurn,
                onMenuTap = onMenuTap,
            )
        }

        container.addView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        overlay = composeView

        // 首帧回灌一次章节快照；后续换章由 Activity 回调经 [ReaderSkinBridge] 推送。
        ReaderSkinBridge.notifyChapterChanged()
    }

    /** 摘掉叠加层；容器上没有挂过时为空操作。同时清空章节快照、未解标注缓存与 Sheet 状态。 */
    fun detach(container: ViewGroup) {
        overlay?.let { container.removeView(it) }
        overlay = null
        ReaderSkinBridge.clear()
        UnresolvedBridge.clear()
    }
}
