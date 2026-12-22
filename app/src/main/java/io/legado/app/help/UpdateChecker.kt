package io.legado.app.help

import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 手动检查更新：清单 JSON 容错解析 + 版本号比对（纯逻辑，可单测）。
 *
 * 清单约定字段（均可缺省，缺省走兜底）：versionCode: Long、versionName: String、url: String、notes: String。
 * 不引新依赖，JSON 解析复用项目既有 GSON；网络走既有共享 okHttpClient。
 */
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val url: String,
    val notes: String,
)

/** 清单 JSON 映射：字段可缺、类型可偏；GSON 对缺省成员保留默认值。 */
private class UpdateManifestJson(
    val versionCode: Long = 0L,
    val versionName: String = "",
    val url: String = "",
    val notes: String = "",
)

object UpdateChecker {

    /**
     * 拉取清单并解析为 [UpdateManifest]。
     * 网络失败 / 响应非成功 / 响应体为空 / 解析失败均抛 [NoStackTraceException]，由调用方 toast + AppLog 留痕。
     */
    suspend fun fetch(checkUrl: String): UpdateManifest = withContext(Dispatchers.IO) {
        val url = checkUrl.trim()
        if (url.isBlank()) throw NoStackTraceException("update source not configured")
        val res = okHttpClient.newCallResponse { url(url) }
        if (!res.isSuccessful) throw NoStackTraceException("update check failed (${res.code})")
        val body = res.body?.text().orEmpty()
        if (body.isBlank()) throw NoStackTraceException("update checklist empty")
        val json = GSON.fromJsonObject<UpdateManifestJson>(body).getOrElse {
            throw NoStackTraceException("update checklist parse failed: ${it.localizedMessage}")
        }
        UpdateManifest(
            versionCode = json.versionCode,
            versionName = json.versionName.trim(),
            url = json.url.trim(),
            notes = json.notes.trim(),
        )
    }

    /**
     * versionCode 大于当前版本才视为可更新；versionCode 为 0 的清单不参与比对（缺编号时交人工看清单，不弹更新窗）。
     */
    fun isNewer(manifest: UpdateManifest, currentVersionCode: Long): Boolean {
        if (manifest.versionCode <= 0L) return false
        return manifest.versionCode > currentVersionCode
    }
}
