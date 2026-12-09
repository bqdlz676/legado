package io.legado.app.ui2.settingspage.state

/**
 * 设置条目检索：标题与副标题都参与匹配，大小写不敏感。
 *
 * 边界：
 *  - 关键词为空（含纯空白）返回空表，不退回全量条目；
 *  - 命中结果按分组平铺顺序输出，不保留分组层级；
 *  - 子串匹配 / 空组隐藏等规则收口在 core `settingsrows` 宿主，本门面只经
 *    [SettingsRowsBridge] 做模型翻译，不在门面内复制匹配规则。
 */
fun search(groups: List<SettingGroup>, kw: String): List<SettingItem> {
    if (kw.isBlank()) return emptyList()
    val bridge = SettingsRowsBridge()
    bridge.dataReady(groups)
    bridge.search(kw)
    return bridge.matches()
}
