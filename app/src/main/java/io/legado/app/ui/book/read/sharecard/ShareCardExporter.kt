package io.legado.app.ui.book.read.sharecard

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import io.legado.app.constant.AppConst
import io.legado.app.core.compute.card.ExportPlanner
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException

/**
 * 书摘分享卡 · 落盘导出件（X44）。
 *
 * 职责：离屏位图 → PNG 字节 → 可分享目录落盘，产出 [ExportedCard] 回执（Uri / 路径 / 尺寸 / 体积）。
 * 不做截图、不持 Compose 图层；编码与写文件整段收在 IO 调度器，阻塞点不留主线程。
 *
 * 降级链（与既有卡片导出同一口径，不另造目录规则）：
 *  - API 29+：`MediaStore.Downloads` 作用域写入 `Download/落文卡片/`，无需存储运行时权限；
 *  - API <29：公共 Download 目录 `落文卡片/` 子目录直写；公共目录不可写时退到应用外部私有目录；
 *  - 任意异常（IO / 权限 / 存储未挂载）一律记日志并落失败回执，不向 UI 抛异常、不崩。
 */
object ShareCardExporter {

    /** 落盘子目录名（规格给定「落文卡片」）。 */
    private const val RELATIVE_DIR: String = "落文卡片"

    /**
     * 批量落盘导出。
     *
     * @param context 宿主 Context；函数内不长期持有。
     * @param frames 已装配帧序列；空序列直接给失败回执，不产空卡。
     * @param bitmaps 与 frames 一一对应的离屏位图。
     * @return 导出结果：成功条目 + 失败原因（null = 全部成功）。
     */
    suspend fun export(
        context: Context,
        frames: List<ShareCardFrame>,
        bitmaps: List<Bitmap>,
    ): ShareCardExportResult = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) {
            return@withContext ShareCardExportResult(emptyList(), "无书摘正文，未生成卡片")
        }
        val items = mutableListOf<ExportedCard>()
        var failure: String? = null

        frames.forEachIndexed { index, frame ->
            try {
                val bitmap = bitmaps[index]
                // 先压成字节：体积以 PNG 压缩后为准，同时复用同一份字节落盘，不二次编码。
                val bytes = ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
                val fileName = pageName(frame.task.suggestedFileName, frame.pageCount, frame.pageIndex)
                val uri = persist(context, bytes, fileName)
                val pathText = pathText(uri, fileName)
                items += ExportedCard(
                    fileName = fileName,
                    uri = uri,
                    pathText = pathText,
                    widthPx = bitmap.width,
                    heightPx = bitmap.height,
                    byteSize = bytes.size.toLong(),
                )
            } catch (e: CancellationException) {
                // 协程取消原样抛回：不被 catch(Throwable) 吞掉，避免宿主离场后导出仍在跑。
                throw e
            } catch (e: Throwable) {
                failure = e.message ?: "落盘异常"
                Log.w("ShareCard", "书摘卡导出失败: ${e.message}", e)
            }
        }
        ShareCardExportResult(items, failure)
    }

    /**
     * 落盘前存储预检：按位图原始像素 × 4 字节/像素估算，留 1.5 倍余量（PNG 压缩前保守口径）。
     * 单卡与长图合计在此预算内；估算为上界，不参与精确体积回执。
     */
    internal fun estimateNeededBytes(bitmaps: List<Bitmap>): Long =
        bitmaps.sumOf { it.width.toLong() * it.height * 4 } * 3 / 2

    /** 所在卷可用字节；外部存储未挂载时回落应用缓存目录卷，取不到记 0。 */
    internal fun freeBytesAvailable(context: Context): Long {
        val base = context.getExternalFilesDir(null) ?: context.cacheDir
        return runCatching { StatFs(base.absolutePath).freeBytes }.getOrDefault(0L)
    }

    /**
     * 长图拼接位图落盘：PNG 编码 → 与单卡同目录写入，回执回显路径 / 尺寸 / 体积 / 卡数。
     * 编码与写文件收在 IO 调度器；协程取消原样抛出，其余异常返回 null，由批量链收口确定失败原因。
     */
    suspend fun exportLongImage(
        context: Context,
        bitmap: Bitmap,
        cardCount: Int,
        baseName: String,
    ): LongImageExport? = withContext(Dispatchers.IO) {
        try {
            val bytes = ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
            val stem = baseName.removeSuffix(ExportPlanner.FILE_EXT)
            val fileName = "${stem}_长图${ExportPlanner.FILE_EXT}"
            val uri = persist(context, bytes, fileName)
            LongImageExport(
                fileName = fileName,
                uri = uri,
                pathText = pathText(uri, fileName),
                widthPx = bitmap.width,
                heightPx = bitmap.height,
                byteSize = bytes.size.toLong(),
                cardCount = cardCount,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w("ShareCard", "长图导出失败: ${e.message}", e)
            null
        }
    }

    /**
     * 系统分享已落盘图片。
     *
     * 单条走 `EXTRA_STREAM` 单 Uri；多条走 `ArrayList<Uri>`；统一授读权限 + 新任务栈。
     * 无成功条目时不拉起选择器；分享动作本身失败由 `runCatching` 收口，不崩。
     */
    fun shareImages(context: Context, items: List<ExportedCard>) {
        val uris = items.mapNotNull { it.uri }
        if (uris.isEmpty()) return
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "image/png"
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size == 1) {
                putExtra(android.content.Intent.EXTRA_STREAM, uris.first())
            } else {
                @Suppress("UNCHECKED_CAST")
                putExtra(android.content.Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        runCatching {
            context.startActivity(android.content.Intent.createChooser(intent, "分享书摘卡"))
        }
    }

    /** 文件名：单页用内核建议名；多页在扩展名前插 `_p{序号}`，序号从 1 起。 */
    private fun pageName(baseName: String, pageCount: Int, pageIndex: Int): String {
        if (pageCount <= 1) return baseName
        val ext = ExportPlanner.FILE_EXT
        val stem = if (baseName.endsWith(ext)) baseName.removeSuffix(ext) else baseName
        return "${stem}_p${pageIndex + 1}$ext"
    }

    /** 落盘分支：Q+ 走 MediaStore；低版本走公共目录，不可写再退私有目录。 */
    private fun persist(context: Context, bytes: ByteArray, fileName: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            persistViaMediaStore(context, bytes, fileName)
        } else {
            persistViaLegacyFile(context, bytes, fileName)
        }
    }

    /** API 29+：MediaStore.Downloads 作用域写入；先占 IS_PENDING，写完置 0 通知媒体库扫描。 */
    private fun persistViaMediaStore(context: Context, bytes: ByteArray, fileName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/$RELATIVE_DIR")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { stream ->
                stream.write(bytes)
            } ?: return null
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** API <29：公共 Download 目录；公共目录不可写退应用外部私有目录，保证至少导出成功一次。 */
    private fun persistViaLegacyFile(context: Context, bytes: ByteArray, fileName: String): Uri? {
        val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val publicTarget = File(publicDir, RELATIVE_DIR)
        val targetDir = if (publicTarget.exists() || publicTarget.mkdirs()) {
            publicTarget
        } else {
            val privateDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return null
            File(privateDir, RELATIVE_DIR)
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) return null
        val file = File(targetDir, fileName)
        FileOutputStream(file).use { out ->
            out.write(bytes)
        }
        // 低版本文件 Uri 经 FileProvider 包一层，授读权限才对接收方生效。
        return runCatching {
            FileProvider.getUriForFile(context, AppConst.authority, file)
        }.getOrElse { Uri.fromFile(file) }
    }

    /** 路径文案：MediaStore 记相对目录；文件 Uri 取其路径，都不可得时回落文件名。 */
    private fun pathText(uri: Uri?, fileName: String): String {
        if (uri == null) return fileName
        val scheme = uri.scheme
        return when {
            scheme == "file" -> uri.path ?: fileName
            else -> "Download/$RELATIVE_DIR/$fileName"
        }
    }
}
