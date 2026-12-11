package io.legado.app.ui.book.read.ink

/**
 * 正文外链打开方式裁决（B2：先确认再跳）。
 *
 * 旧面口径：`ContentTextView` 里所有 `TextHtmlColumn.linkUrl` 一律进
 * `OpenUrlConfirmActivity`（`AndroidManifest.xml:523` 已注册，Activity 从 Intent extra `uri` 取值），
 * 也就是**先让读者确认再跳浏览器**。新面此前是直跳 `ACTION_VIEW`，比旧面更激进——
 * 误触一次就把读者甩到浏览器，属体验倒退。本件把"确认 / 直跳 / 拒绝"三选一做成纯裁决。
 *
 * 边界：只认 `http` / `https`。其余 scheme（`intent:` / `javascript:` / `file:` / `content:`）
 * 一律拒，交给调用方出提示——不在正文链接里开未知 scheme，这是安全边界不是功能取舍。
 */
object InkExternalOpenCore {

    /**
     * 打开方式：**一律先确认再跳**，确认载体二选一（系统确认页 / 壳内自绘确认），
     * 不存在"没确认页就直接甩浏览器"的降级分支。
     */
    enum class Mode {
        /** 交给确认页（`OpenUrlConfirmActivity`），读者点过才跳。 */
        Confirm,

        /** 确认页不可用：由壳层自绘确认（同一决策语义，载体换成壳内弹窗）。 */
        SelfConfirm,

        /** 地址空白 / scheme 不被允许：不开、由调用方出提示。 */
        Blocked,
    }

    private val ALLOWED_PREFIXES = listOf("http://", "https://")

    /**
     * 裁决打开方式。
     *
     * @param url 正文链接地址（可能带首尾空白）。
     * @param hasConfirmHost 确认页是否可用（装配层用 `PackageManager.resolveActivity` 判）。
     */
    fun decide(url: String, hasConfirmHost: Boolean): Mode {
        val raw = url.trim()
        if (raw.isEmpty()) return Mode.Blocked
        if (!isBrowsable(raw)) return Mode.Blocked
        return if (hasConfirmHost) Mode.Confirm else Mode.SelfConfirm
    }

    /** 只放行 http / https（大小写不敏感）。 */
    fun isBrowsable(url: String): Boolean {
        val raw = url.trim()
        if (raw.isEmpty()) return false
        return ALLOWED_PREFIXES.any { raw.startsWith(it, ignoreCase = true) }
    }
}
