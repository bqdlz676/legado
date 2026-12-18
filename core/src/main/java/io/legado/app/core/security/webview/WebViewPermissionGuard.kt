package io.legado.app.core.security.webview

/**
 * SEC-WEBVIEW-01 WebView 敏感权限守卫（落文3.0 总规格 v3 §4.3 / PRIV-PERM-02）。
 *
 * 纯 JVM 声明层：WebView 沙箱不向页面授予任何敏感能力；接入层收到 WebChromeClient
 * 权限请求（onPermissionRequest / 地理定位 / 文件选择）时，按本守卫口径一律拒绝并回落
 * 原生授权入口。权限本身的申请与授予在原生层完成，不经 WebView 通道。
 *
 * 边界约定：能力枚举可空调用；任何查询恒返回拒绝，诊断文案非空，不抛异常。
 */
object WebViewPermissionGuard {

    /**
     * WebView 不得触及的敏感能力。
     */
    enum class WebViewCapability {
        /** 相机（拍照 / 扫码）。 */
        CAMERA,

        /** 麦克风（录音）。 */
        MICROPHONE,

        /** 地理位置。 */
        LOCATION,

        /** 文件系统任意读写访问。 */
        FILE_SYSTEM_ANY
    }

    /**
     * 单次权限判定结果。
     *
     * @param granted 恒为 false：沙箱内不授予敏感能力；
     * @param capability 被查询的能力；
     * @param reason 机器可读原因码；
     * @param diagnosis 面向页面与接入层的拒绝说明，非空。
     */
    data class Decision(
        val granted: Boolean,
        val capability: WebViewCapability,
        val reason: String,
        val diagnosis: String
    ) {
        /** 兼容判定习惯读法：拒绝即不可用。 */
        val denied: Boolean get() = !granted
    }

    /** 该能力在 WebView 沙箱内是否可得：恒 false。 */
    fun isGranted(capability: WebViewCapability): Boolean = false

    /** 该能力的拒绝诊断文案，非空。 */
    fun diagnose(capability: WebViewCapability): String = when (capability) {
        WebViewCapability.CAMERA -> "WebView 沙箱不授予相机权限；拍照 / 扫码请走原生授权入口"
        WebViewCapability.MICROPHONE -> "WebView 沙箱不授予麦克风权限；录音请走原生授权入口"
        WebViewCapability.LOCATION -> "WebView 沙箱不授予定位权限；位置请求请走原生授权入口"
        WebViewCapability.FILE_SYSTEM_ANY -> "WebView 沙箱不授予任意文件系统访问；文件选取请走原生文件选择器"
    }

    /**
     * 受理一次能力请求：恒拒绝并留痕能力名与诊断。
     */
    fun request(capability: WebViewCapability): Decision = Decision(
        granted = false,
        capability = capability,
        reason = "permission_denied_webview_sandbox",
        diagnosis = diagnose(capability)
    )

    /** 全部敏感能力的拒绝清单：供接入层初始化时一次性登记沙箱口径。 */
    fun denyAll(): List<Decision> = WebViewCapability.values().map { request(it) }
}
