package io.legado.app.help.cloudread

import android.content.Context
import io.legado.app.constant.PreferKey
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString

/**
 * WebDAV 凭据快照。[configured] = 地址 / 账号 / 密码三件均非空白。
 */
data class CloudReadCredentials(
    val url: String,
    val account: String,
    val password: String,
) {
    val configured: Boolean
        get() = url.isNotBlank() && account.isNotBlank() && password.isNotBlank()
}

/**
 * 凭据读写层。
 *
 * 键位复用既有 [PreferKey.webDavUrl] / [PreferKey.webDavAccount] / [PreferKey.webDavPassword]，
 * 与 [io.legado.app.help.AppWebDav] 同一来源，不新增同义分叉偏好键。
 *
 * 存储口径沿用项目既有约定：密码在默认 SharedPreferences 中明文落盘（既有 WebDAV 备份配置
 * 与 Backup/Restore 导出链路同样按明文处理）；本批次不新增加密依赖。
 */
object CloudReadConfigStore {

    fun load(context: Context): CloudReadCredentials = CloudReadCredentials(
        url = context.getPrefString(PreferKey.webDavUrl).orEmpty().trim(),
        account = context.getPrefString(PreferKey.webDavAccount).orEmpty().trim(),
        password = context.getPrefString(PreferKey.webDavPassword).orEmpty(),
    )

    fun save(context: Context, url: String, account: String, password: String) {
        context.putPrefString(PreferKey.webDavUrl, url.trim())
        context.putPrefString(PreferKey.webDavAccount, account.trim())
        context.putPrefString(PreferKey.webDavPassword, password)
    }
}
