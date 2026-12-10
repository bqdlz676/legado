package io.legado.app.ui.config

/**
 * WebDAV 密码掩码唯一口径（设置页双入口共用）。
 *
 * 背景：B3 新链与旧链 [io.legado.app.ui.config.sections.BackupSection] 曾各自实现掩码，
 * 字符分别为「•」与「*」，同一密码两处展示不一致。本文件收口掩码字符与重复规则，
 * 两侧只允许调用 [maskWebDavPassword]，不许再内联第二套掩码字符。
 */

/** 密码掩码字符；双入口唯一来源，新增入口不得另选字符。 */
const val WEBDAV_MASK_CHAR: Char = '•'

/**
 * 密码掩码：按原文长度重复 [WEBDAV_MASK_CHAR]；空白原文回落 null，由调用方落显占位文案。
 * 纯函数，无 Android / Compose 依赖，可直接单测。
 */
fun maskWebDavPassword(raw: String?): String? =
    raw?.takeIf { it.isNotBlank() }?.let { WEBDAV_MASK_CHAR.toString().repeat(it.length) }
