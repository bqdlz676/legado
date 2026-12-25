package io.legado.app.help

import android.content.Context
import android.os.Build
import io.legado.app.BuildConfig
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.utils.FileUtils
import io.legado.app.utils.externalCache
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 问题反馈诊断包收集器（本地闭环，无后端上传）。
 *
 * 打包范围：用户描述、设备 / 版本信息、运行期 AppLog 快照、最近一条落盘日志、最近一条崩溃记录；
 * 写入前逐行脱敏，剔除 cookie / authorization / token / password / secret 等凭据与账号键值。
 * 收集器整体包在 runCatching 内，任何一步失败返回 null，由调用方 toast 兜底，不把异常抛到 UI。
 */
object FeedbackDiagnostics {

    private const val MAX_FILE_BYTES = 512 * 1024
    private const val DIAG_DIR = "diagnostics"
    private const val REDACTED = "[redacted]"

    /** URL query 敏感参数：值整段替换为 [REDACTED]，参数名保留便于定位问题。 */
    private val secretParamRegex = Regex(
        "(?i)([?&](?:password|passwd|token|access_token|refresh_token|secret|authorization|cookie|api_key|apikey|key|signature|sign)=)[^&\\s]*"
    )

    /** 凭据 / 账号键值对：冒号或等号后的值整段替换，键名保留。 */
    private val secretKvRegex = Regex(
        "(?i)(^|\\s)(authorization|proxy-authorization|proxyauthorization|cookie|set-cookie|token|access-token|refresh-token|password|passwd|secret|api-key|apikey|signature|sign|username|account|user_id|phone|email)\\s*[:=]\\s*.*"
    )

    /**
     * 收集诊断包到 cacheDir，返回 zip 文件；缺失 / 失败返回 null。
     * @param includeDiag 为 false 时只打包用户描述，不附带设备信息与日志。
     */
    fun collectPackage(context: Context, description: String, includeDiag: Boolean): File? = runCatching {
        // 每次调用新建：对象可被并发调用，而 SimpleDateFormat 非线程安全，不能挂静态共享。
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())
        val dir = FileUtils.createFolderIfNotExist(context.cacheDir, DIAG_DIR)
        val zipFile = File(dir, "feedback-$stamp.zip")
        ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
            writeEntry(zip, "feedback.txt", feedbackText(description, includeDiag))
            if (includeDiag) {
                writeEntry(zip, "device_info.txt", deviceInfoText(context))
                AppLog.exportText(AppLog.logs).takeIf { it.isNotBlank() }?.let {
                    writeEntry(zip, "applog_runtime.txt", sanitize(it))
                }
                latestLogFile(context)?.let { writeEntry(zip, "applog_file.txt", readCap(it)) }
                latestCrashFile(context)?.let { writeEntry(zip, "crash.log", readCap(it)) }
            }
        }
        zipFile
    }.getOrNull()

    /** 生成复制到剪贴板的纯文本摘要；[zipPath] 为诊断包本地路径，未附带诊断时为 null。 */
    fun buildSummary(description: String, includeDiag: Boolean, zipPath: String?): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        return buildString {
            appendLine("【问题反馈】")
            appendLine("时间：$now")
            appendLine("描述：${description.ifBlank { "（未填写）" }}")
            appendLine("附带诊断信息：${if (includeDiag) "是" else "否"}")
            if (!zipPath.isNullOrBlank()) appendLine("诊断包：$zipPath")
        }.trimEnd()
    }

    /** 逐行脱敏：先清 URL 敏感参数，再清凭据 / 账号键值对；非敏感行原样保留。 */
    internal fun sanitize(source: String): String {
        return source.lines().joinToString("\n") { line ->
            var out = secretParamRegex.replace(line) { m -> m.groupValues[1] + REDACTED }
            out = secretKvRegex.replace(out) { m -> m.groupValues[1] + m.groupValues[2] + ": $REDACTED" }
            out
        }
    }

    private fun feedbackText(description: String, includeDiag: Boolean): String {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        return buildString {
            appendLine("time=$now")
            appendLine("includeDiag=$includeDiag")
            appendLine("description=")
            appendLine(description.ifBlank { "（未填写）" })
        }
    }

    private fun deviceInfoText(context: Context): String {
        val appInfo = AppConst.appInfo
        val metrics = context.resources.displayMetrics
        return buildString {
            appendLine("packageName=${context.packageName}")
            appendLine("versionName=${appInfo.versionName}")
            appendLine("versionCode=${appInfo.versionCode}")
            appendLine("appVariant=${appInfo.appVariant}")
            appendLine("debug=${BuildConfig.DEBUG}")
            appendLine("manufacturer=${Build.MANUFACTURER}")
            appendLine("brand=${Build.BRAND}")
            appendLine("model=${Build.MODEL}")
            appendLine("device=${Build.DEVICE}")
            appendLine("product=${Build.PRODUCT}")
            appendLine("display=${Build.DISPLAY}")
            appendLine("release=${Build.VERSION.RELEASE}")
            appendLine("sdkInt=${Build.VERSION.SDK_INT}")
            appendLine("securityPatch=${Build.VERSION.SECURITY_PATCH}")
            appendLine("abis=${Build.SUPPORTED_ABIS.joinToString(",")}")
            appendLine("screen=${metrics.widthPixels}x${metrics.heightPixels} density=${metrics.density}")
            appendLine("heapSize=${Runtime.getRuntime().maxMemory()}")
        }
    }

    private fun latestLogFile(context: Context): File? {
        val folder = File(context.externalCache, "logs")
        return folder.listFiles { it.isFile && it.name.startsWith("appLog-") }
            ?.sortedByDescending { it.lastModified() }
            ?.firstOrNull()
    }

    private fun latestCrashFile(context: Context): File? {
        val folder = File(context.externalCache, "crash")
        return folder.listFiles { it.isFile && it.name.startsWith("crash-") }
            ?.sortedByDescending { it.lastModified() }
            ?.firstOrNull()
    }

    private fun readCap(file: File): String {
        val bytes = file.inputStream().use { input ->
            val buf = ByteArray(MAX_FILE_BYTES)
            val read = input.read(buf)
            if (read <= 0) ByteArray(0) else buf.copyOf(read)
        }
        return sanitize(String(bytes, Charsets.UTF_8))
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}
