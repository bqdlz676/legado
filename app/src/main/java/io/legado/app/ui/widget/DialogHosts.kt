package io.legado.app.ui.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.code.CodeEditActivity
import io.legado.app.ui.code.CodeTextTransfer

/**
 * 反向依赖切断第一步：底座弹窗（ui/widget）对阅读层 / 导入层 / 编辑器层的全部认知，
 * 收敛到下面四类可注入钩子。签名只收基础类型、Context、Uri、Intent 等框架类型，
 * 不泄漏任何上层 Activity 类名或上层实体。
 *
 * 第一步内 [DialogHosts] 全部槽位使用默认实现，默认实现保留现有调用路径一行不变；
 * B 线在宿主侧注入真实现之后，本文件对上包的 import 与四个 Default* 对象整体废弃删除。
 */

/** 读书页宿主：备忘录面板挂载 / 卸载时通知宿主刷新阅读菜单与系统栏可见性计数。 */
interface ReaderPanelHost {

    /** 面板挂载：对应旧路径 `bottomDialog++`。 */
    fun onPanelAttached(activity: Context?)

    /** 面板卸载：与挂载配对，对应旧路径 `bottomDialog--`。 */
    fun onPanelDetached(activity: Context?)
}

/** 导入页宿主：WebView 命中 legado / yuedu 内部协议链接时，由宿主路由到一键导入壳。 */
interface ImportPageHost {

    /**
     * @return true 表示链接已被宿主接管；false 表示未处理（底座按安全默认不跳转）。
     */
    fun onInternalSchemeLink(context: Context?, uri: Uri): Boolean
}

/** 全屏编辑宿主：代码 / 文本查看弹窗请求打开全屏编辑器。 */
interface FullscreenEditorHost {

    /**
     * CodeDialog 通道：构造启动全屏编辑器所需的 Intent。
     * 对话框仍自持 ActivityResult 启动器与结果回传，钩子只负责组装 Intent。
     *
     * @param text 内联文本；[textFilePath] 非空时文本走草稿文件。
     * @return 可启动的 Intent；宿主不提供编辑器能力时返回 null。
     */
    fun buildCodeEditorIntent(
        context: Context,
        text: String?,
        textFilePath: String?,
        readOnly: Boolean,
        cursorPosition: Int,
    ): Intent?

    /** TextDialog 通道：草稿经 cacheKey 暂存，由宿主拉起编辑器。 */
    fun openTextEditor(
        context: Context?,
        cacheKey: String,
        title: String?,
        languageName: String,
    )
}

/** 编辑缓冲传输：长文本在剪贴板 / 临时文件与编辑器之间搬运（纯 cacheDir 草稿读写，无 UI）。 */
interface TextBufferTransfer {

    /** 长文本落草稿文件，返回绝对路径；宿主不落盘时可返回 null。 */
    fun writeDraft(context: Context, text: String): String?

    /** 从草稿文件读回文本；失败返回 null。 */
    fun readDraft(context: Context, path: String): String?

    /** 配对清理草稿文件；path 为 null 时 no-op。 */
    fun deleteDraft(context: Context, path: String?)
}

/** 默认实现：第一步保持现有调用路径不变；B 线注入后随旧 import 一并删除。 */
private object DefaultReaderPanelHost : ReaderPanelHost {

    override fun onPanelAttached(activity: Context?) {
        (activity as? ReadBookActivity)?.let { it.bottomDialog++ }
    }

    override fun onPanelDetached(activity: Context?) {
        (activity as? ReadBookActivity)?.let { it.bottomDialog-- }
    }
}

private object DefaultImportPageHost : ImportPageHost {

    override fun onInternalSchemeLink(context: Context?, uri: Uri): Boolean {
        val ctx = context ?: return false
        // 旧路径：Fragment.startActivity<OnLineImportActivity> { data = uri }；
        // 不追加 FLAG_ACTIVITY_NEW_TASK，与原 Fragment 启动行为一致。
        ctx.startActivity(Intent(ctx, OnLineImportActivity::class.java).apply { data = uri })
        return true
    }
}

private object DefaultFullscreenEditorHost : FullscreenEditorHost {

    override fun buildCodeEditorIntent(
        context: Context,
        text: String?,
        textFilePath: String?,
        readOnly: Boolean,
        cursorPosition: Int,
    ): Intent = Intent(context, CodeEditActivity::class.java).apply {
        putExtra("useTextFile", true)
        if (textFilePath != null) {
            putExtra("textFile", textFilePath)
        } else {
            putExtra("text", text)
        }
        putExtra("readOnly", readOnly)
        putExtra("cursorPosition", cursorPosition)
    }

    override fun openTextEditor(
        context: Context?,
        cacheKey: String,
        title: String?,
        languageName: String,
    ) {
        val ctx = context ?: return
        // 旧路径：Fragment.startActivity<CodeEditActivity> { … }；同样不加 NEW_TASK 标志。
        ctx.startActivity(Intent(ctx, CodeEditActivity::class.java).apply {
            putExtra("cacheKey", cacheKey)
            putExtra("title", title)
            putExtra("languageName", languageName)
        })
    }
}

private object DefaultTextBufferTransfer : TextBufferTransfer {

    override fun writeDraft(context: Context, text: String): String? =
        CodeTextTransfer.write(context, text)

    override fun readDraft(context: Context, path: String): String? =
        CodeTextTransfer.read(context, path)

    override fun deleteDraft(context: Context, path: String?) =
        CodeTextTransfer.delete(context, path)
}

/** 可注入注册表：B 线在宿主侧替换对应默认实现；第一步全部槽位保持默认值。 */
object DialogHosts {

    @JvmField
    var reader: ReaderPanelHost = DefaultReaderPanelHost

    @JvmField
    var importer: ImportPageHost = DefaultImportPageHost

    @JvmField
    var editor: FullscreenEditorHost = DefaultFullscreenEditorHost

    @JvmField
    var transfer: TextBufferTransfer = DefaultTextBufferTransfer
}
