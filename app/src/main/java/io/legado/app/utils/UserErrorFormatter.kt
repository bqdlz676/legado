package io.legado.app.utils

import android.content.Context
import io.legado.app.R
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 用户可见错误文案收口（W8）。
 *
 * 为什么需要这一层：此前多处直接把 `Throwable.localizedMessage` 或带 `ImportError:` 前缀的
 * 调试串弹给用户，网络断开 / 超时 / 文件缺失时出现空 toast 或英文堆栈首行，属于体验缺陷。
 * 本工具只做「已知类型 → 资源文案」映射与首行清洗；完整异常仍由调用方写 AppLog，便于排查。
 *
 * 适用边界：只用于 toast / 错误态展示，不用于日志或技术诊断；未知异常保留清洗后的首行，
 * 若首行仍像异常类名 / 堆栈则回落通用失败文案，保证永远不会出现空白提示。
 */
object UserErrorFormatter {

    /**
     * 把异常转成可直接展示给用户的一行文案。
     *
     * @param context 任意 Context（内部只取字符串资源）
     * @param throwable 捕获到的异常；会沿 cause 链判断是否为网络 / 文件类根因
     * @param fallback 兜底文案，默认「操作失败，请稍后重试」
     */
    fun message(
        context: Context,
        throwable: Throwable,
        fallback: String = context.getString(R.string.unknown_error),
    ): String {
        val root = generateSequence(throwable) { it.cause }.lastOrNull() ?: throwable
        val mappedRes = when (root) {
            is UnknownHostException, is ConnectException -> R.string.network_connection_unavailable
            is SocketTimeoutException -> R.string.timeout
            is FileNotFoundException -> R.string.error_read_file
            else -> null
        }
        if (mappedRes != null) return context.getString(mappedRes)
        return sanitize(throwable.localizedMessage) ?: fallback
    }

    /**
     * 清洗调试前缀并取首个有效行；空白 / 显然的堆栈行返回 null，交给兜底文案。
     */
    fun sanitize(raw: String?): String? {
        val line = raw
            ?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.isNotEmpty() }
            ?: return null
        val cleaned = line
            .removePrefix("ImportError:")
            .removePrefix("ImportHighlightRuleError:")
            .removePrefix("java.lang.")
            .trim()
        if (cleaned.isBlank()) return null
        if (cleaned.startsWith("at ") || cleaned.contains("Exception:")) return null
        return cleaned.take(160)
    }
}
