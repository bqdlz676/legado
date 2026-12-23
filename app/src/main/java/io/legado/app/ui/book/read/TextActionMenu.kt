package io.legado.app.ui.book.read

import androidx.annotation.RequiresApi
import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.UserErrorFormatter
import io.legado.app.utils.toastOnUi

/**
 * 文本选择动作菜单（旧 PopupWindow 壳保留，内部承载切到 ink Compose 令牌体系）。
 *
 * 对外口径逐字冻结：构造 [TextActionMenu] (context, callBack)、[upMenu]、[show] 七参
 * 定位口径与 [CallBack] 签名不变。旧 RecyclerView + 旧 item 布局已移除；条目分区仍走
 * [loadTextSelectMenuConfig] 既有配置口径，动作先交宿主 [CallBack.onMenuItemSelected]
 * 拦截，未拦截再走本件复制 / 分享 / 浏览器 / 外部 PROCESS_TEXT 兜底。
 *
 * 承接落点：选词 / 手柄 / 高亮落库链由新壳 [io.legado.app.ui.book.read.ink.InkSelectionController]
 * 与 [io.legado.app.ui.book.read.ink.InkHighlightActionMenu] 承接（InkSelectionHost 装配）；
 * 本旧壳只保留条目派发与回调桥，不另造第二份选区状态。
 */
@SuppressLint("RestrictedApi")
class TextActionMenu(private val context: Context, private val callBack: CallBack) :
    PopupWindow(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) {

    private data class ActionDescriptor(
        val itemId: Int,
        val title: String,
        val intent: Intent? = null,
        /** 条目前置图标；无对应登记图标的条目为 null，只画文字。 */
        val iconRes: Int? = null,
    )

    private var barItems: List<ActionDescriptor> = emptyList()
    private var moreItems: List<ActionDescriptor> = emptyList()
    private var moreExpanded by mutableStateOf(false)

    init {
        isTouchable = true
        isOutsideTouchable = false
        isFocusable = false
        val composeView = ComposeView(context).apply {
            setContent { MenuContent() }
        }
        contentView = composeView
        setOnDismissListener { resetToPrimaryView() }
        upMenu()
    }

    /** 按既有配置分区重建条目（bar / more）；外部 PROCESS_TEXT 应用条目同口径保留。 */
    fun upMenu() {
        val builtInItems = TextSelectMenuItem.entries.associate { item ->
            item.key to ActionDescriptor(
                itemId = item.menuId ?: Menu.NONE,
                title = context.getString(item.titleRes),
                // 弹窗四件（复制/高亮/搜索/分享）取 PopupActionIcons 映射；其余条目回落 null。
                iconRes = PopupActionIcons.iconFor(item),
            )
        }
        val processTextItems = queryProcessTextActivities()
        val partition = loadTextSelectMenuConfig(context).partitionItems(
            builtInItems = builtInItems,
            processTextItems = processTextItems,
            allItems = builtInItems.values + processTextItems,
        )
        barItems = partition.bar
        moreItems = partition.more
        resetToPrimaryView()
    }

    private fun resetToPrimaryView() {
        moreExpanded = false
    }

    fun show(
        view: View,
        windowHeight: Int,
        startX: Int,
        startTopY: Int,
        startBottomY: Int,
        endX: Int,
        endBottomY: Int
    ) {
        upMenu()
        when {
            startTopY > 500 -> {
                showAtLocation(
                    view,
                    Gravity.BOTTOM or Gravity.START,
                    startX,
                    windowHeight - startTopY
                )
            }

            endBottomY - startBottomY > 500 -> {
                showAtLocation(view, Gravity.TOP or Gravity.START, startX, startBottomY)
            }

            else -> {
                showAtLocation(view, Gravity.TOP or Gravity.START, endX, endBottomY)
            }
        }
    }

    // ── 外部 PROCESS_TEXT 应用枚举（旧壳同口径保留） ──

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createProcessTextIntent(): Intent {
        return Intent()
            .setAction(Intent.ACTION_PROCESS_TEXT)
            .setType("text/plain")
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun getSupportedActivities(): List<ResolveInfo> {
        return context.packageManager
            .queryIntentActivities(createProcessTextIntent(), 0)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createProcessTextIntentForResolveInfo(info: ResolveInfo): Intent {
        return createProcessTextIntent()
            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
            .setClassName(info.activityInfo.packageName, info.activityInfo.name)
    }

    private fun queryProcessTextActivities(): List<ActionDescriptor> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
        return runCatching {
            getSupportedActivities().map { info ->
                ActionDescriptor(
                    itemId = Menu.NONE,
                    title = info.loadLabel(context.packageManager).toString(),
                    intent = createProcessTextIntentForResolveInfo(info),
                )
            }
        }.onFailure {
            context.toastOnUi(UserErrorFormatter.message(context, it))
        }.getOrDefault(emptyList())
    }

    // ── 动作派发 ──

    private fun onItemClick(descriptor: ActionDescriptor) {
        if (!callBack.onMenuItemSelected(descriptor.itemId)) {
            onDescriptorAction(descriptor)
        }
        callBack.onMenuActionFinally()
    }

    private fun onDescriptorAction(descriptor: ActionDescriptor) {
        when (descriptor.itemId) {
            R.id.menu_copy -> context.sendToClip(callBack.selectedText)
            R.id.menu_share_str -> context.share(callBack.selectedText)
            R.id.menu_browser -> {
                runCatching {
                    val intent = if (callBack.selectedText.isAbsUrl()) {
                        Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse(callBack.selectedText)
                        }
                    } else {
                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(SearchManager.QUERY, callBack.selectedText)
                        }
                    }
                    context.startActivity(intent)
                }.onFailure {
                    it.printOnDebug()
                    context.toastOnUi(UserErrorFormatter.message(context, it))
                }
            }

            else -> descriptor.intent?.let {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching {
                        it.putExtra(Intent.EXTRA_PROCESS_TEXT, callBack.selectedText)
                        context.startActivity(it)
                    }.onFailure { e ->
                        AppLog.put("执行文本菜单操作出错\n$e", e, true)
                    }
                }
            }
        }
    }

    private fun onItemLongClick(): Boolean {
        // 旧壳长按条目：切换「朗读选择内容 / 从选择处一直朗读」偏好，toast 口径不变。
        if (AppConfig.contentSelectSpeakMod == 0) {
            AppConfig.contentSelectSpeakMod = 1
            context.toastOnUi("切换为从选择的地方开始一直朗读")
        } else {
            AppConfig.contentSelectSpeakMod = 0
            context.toastOnUi("切换为朗读选择内容")
        }
        return true
    }

    // ── Compose 组合 ──

    @Composable
    private fun MenuContent() {
        val visibleItems = if (moreExpanded) moreItems else barItems
        val interactionSource = remember { MutableInteractionSource() }
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
        ) {
            visibleItems.forEach { descriptor ->
                Row(
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onItemClick(descriptor) },
                        onLongClick = { onItemLongClick() },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 弹窗动作图标（复制/高亮/搜索/分享）：图标与文字同色，外层行已有读屏语义，
                    // 图标 contentDescription 置 null，避免 TalkBack 把同一动作念两遍。
                    descriptor.iconRes?.let { iconRes ->
                        Image(
                            painter = painterResource(iconRes),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(InkTokens.textPrimary),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    BasicText(
                        text = descriptor.title,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 15.sp,
                            color = InkTokens.textPrimary,
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    )
                }
            }
            if (moreItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { moreExpanded = !moreExpanded },
                        onLongClick = { callBack.onEditTextActionMenu() },
                    ),
                ) {
                    BasicText(
                        text = if (moreExpanded) {
                            context.getString(R.string.back)
                        } else {
                            context.getString(R.string.reader_menu_more)
                        },
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 15.sp,
                            color = InkTokens.textSecondary,
                        ),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    interface CallBack {
        val selectedText: String

        fun onMenuItemSelected(itemId: Int): Boolean

        fun onMenuActionFinally()

        fun onEditTextActionMenu()
    }
}
