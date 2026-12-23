package io.legado.app.core.host.permplan.deny

import io.legado.app.core.host.permplan.ask.PermKind

/**
 * 降级说明文案收口：一句话说清「为什么降级 + 替代做法」，恒非空。
 *
 * 为什么文案与路径分离：路径是计算结论，文案是展示层原料；同一路径在不同权限类下
 * 说法不同，集中映射便于接线层直接取用，也避免 UI 各写一套口径。
 */
object DenyCopy {

    /**
     * 取一句降级说明；任何未登记的组合都回落通用兜底句，保证 [String.isBlank] 恒为 `false`。
     */
    fun copy(kind: PermKind, path: DenyPath): String {
        val text = when (kind to path) {
            PermKind.STORAGE to DenyPath.USE_CACHE ->
                "未授权存储：本次仅使用会话内缓存，退出后不保留下载与导出内容。"
            PermKind.STORAGE to DenyPath.DISABLE_FEATURE ->
                "未授权存储：本地导出与离线缓存已关闭，需要时可在系统设置中重新开启。"
            PermKind.NETWORK to DenyPath.USE_CACHE ->
                "未授权网络：先阅读本机已有缓存内容，联网更新功能暂不可用。"
            PermKind.NETWORK to DenyPath.MANUAL_INPUT ->
                "未授权网络：可手动输入书源地址或文本内容，完成本次操作。"
            PermKind.NETWORK to DenyPath.DISABLE_FEATURE ->
                "未授权网络：在线获取已关闭，当前仅保留本机内容。"
            PermKind.NOTIFICATION to DenyPath.DISABLE_FEATURE ->
                "未授权通知：章节完成提醒已关闭，可在书架列表手动查看更新。"
            PermKind.LOCATION to DenyPath.MANUAL_INPUT ->
                "未授权定位：可手动选择所在地区，完成地域筛选。"
            PermKind.LOCATION to DenyPath.DISABLE_FEATURE ->
                "未授权定位：地域筛选功能已关闭。"
            PermKind.MICROPHONE to DenyPath.MANUAL_INPUT ->
                "未授权麦克风：可手动输入文字，替代语音录入。"
            PermKind.MICROPHONE to DenyPath.DISABLE_FEATURE ->
                "未授权麦克风：语音录入功能已关闭。"
            PermKind.STORAGE to DenyPath.READ_ONLY ->
                "未授权相关权限：当前以只读方式使用，不改动本机数据。"
            else ->
                "该项权限未授予，相关能力已按降级方案处理；可在系统设置中重新授权。"
        }
        return text.ifBlank { "该项权限未授予，相关能力已按降级方案处理。" }
    }
}
