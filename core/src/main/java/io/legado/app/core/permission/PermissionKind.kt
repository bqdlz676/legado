package io.legado.app.core.permission

/**
 * 精选最小敏感权限集（PRIV-PERM-01 / PRIV-PERM-02，v3 §6.0/§6.6）。
 *
 * 〔口径〕
 * 1. 只纳入落文实际按需触发的权限：通知、存储、相机、录音、定位、剪贴板、悬浮窗；
 *    不照搬反例（抖音 268 权限、各家 largeHeap / requestLegacyExternalStorage）。
 * 2. [code] 为稳定编码，供注册表与回执对齐；未知编码由注册表回落诊断说明器，不崩。
 */
enum class PermissionKind(val code: String) {
    /** 通知：听书后台播放、下载完成与章节更新提醒。 */
    NOTIFICATION("notification"),

    /** 存储：导入本地书籍、保存封面/笔记、离线下载目录。 */
    STORAGE("storage"),

    /** 相机：扫书封入库、拍摄封面或扫条码。 */
    CAMERA("camera"),

    /** 录音：语音搜索或朗读备忘录入（不做声纹/音色克隆）。 */
    RECORD_AUDIO("record_audio"),

    /** 定位：地图沙盘对齐大地地点、按地区浏览。 */
    LOCATION("location"),

    /** 剪贴板：读取用户主动粘贴的书名/分享链接。 */
    CLIPBOARD("clipboard"),

    /** 悬浮窗：听书小窗、边读边看沙盘的桌面叠加控件。 */
    FLOAT_WINDOW("float_window");

    companion object {
        /** 按编码回落匹配；空白或未知返回 null，由调用方走兜底说明器。 */
        fun fromCode(code: String): PermissionKind? =
            entries.firstOrNull { it.code == code.trim().lowercase() }
    }
}
