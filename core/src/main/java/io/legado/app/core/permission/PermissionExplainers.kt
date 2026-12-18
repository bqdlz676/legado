package io.legado.app.core.permission

/**
 * 权限说明器注册表：按权限/编码取三段式说明；未知或空编码回落诊断兜底件。
 *
 * 〔兜底〕注册表不收编的权限不崩：返回 [FALLBACK] 诊断说明器，三段式与替代方案齐备，
 * 界面据此仍能给出可行动文案（PRIV-PERM-02：拒绝权限仍可读）。
 * 纯注册表：不联网、不读时钟、不持平台类型。
 */
object PermissionExplainers {

    /**
     * 未知/空权限的兜底诊断说明器。三段式与替代方案补齐，不允许出现空白态；
     * [PermissionExplainer.kind] 为 null 表示未落编。
     */
    val FALLBACK: PermissionExplainer = PermissionExplainer(
        kind = null,
        sceneTrigger = "应用在需要对应能力时会向您申请该权限。",
        purpose = "用于完成您当下选择的操作；拒绝不会影响已下载书籍的阅读。",
        availableAfterDeny = listOf("已下载书籍照常翻页阅读", "书架与笔记仍可使用"),
        alternatives = listOf(
            PermissionAlternative("稍后再授权", "可在系统设置中随时重新开启"),
        ),
    )

    private val byKind: Map<PermissionKind, PermissionExplainer> = mapOf(
        PermissionKind.NOTIFICATION to PermissionExplainer(
            kind = PermissionKind.NOTIFICATION,
            sceneTrigger = "开启听书后台播放、下载完成提醒或章节更新提醒时。",
            purpose = "在通知栏展示播放进度、下载状态与更新提醒，锁屏时也能看到。",
            availableAfterDeny = listOf(
                "已下载书籍照常阅读",
                "听书在应用内仍可播放",
                "不影响书架与笔记",
            ),
            alternatives = listOf(
                PermissionAlternative("应用内控制", "不挂通知栏，在阅读页/听书页内操作播放与下载"),
                PermissionAlternative("稍后开启", "需要时可在系统设置中重新授权通知"),
            ),
        ),
        PermissionKind.STORAGE to PermissionExplainer(
            kind = PermissionKind.STORAGE,
            sceneTrigger = "导入本地书籍、保存封面/笔记或选择离线下载目录时。",
            purpose = "读写您指定的书籍文件与缓存，把书下载到本机供离线阅读。",
            availableAfterDeny = listOf(
                "内置书库与在线阅读不受影响",
                "已下载书籍照常翻阅",
                "笔记可暂存应用内部存储",
            ),
            alternatives = listOf(
                PermissionAlternative("手动选文件", "通过系统文件选择器逐项导入，不开放整目录访问"),
                PermissionAlternative("应用内目录", "使用应用内部存储保存，不读写外部目录"),
            ),
        ),
        PermissionKind.CAMERA to PermissionExplainer(
            kind = PermissionKind.CAMERA,
            sceneTrigger = "扫书封识别入库、拍摄封面或扫条码时。",
            purpose = "调用相机取景，识别书封或条码后把书目加入书架。",
            availableAfterDeny = listOf(
                "搜书名入库仍可使用",
                "在线阅读与书架不受影响",
                "已有笔记照常查看",
            ),
            alternatives = listOf(
                PermissionAlternative("手动输入书名", "在搜索框键入书名或作者查找"),
                PermissionAlternative("相册选图", "从相册选取已有书封照片识别"),
            ),
        ),
        PermissionKind.RECORD_AUDIO to PermissionExplainer(
            kind = PermissionKind.RECORD_AUDIO,
            sceneTrigger = "语音搜索或录入朗读备忘时。",
            purpose = "拾取语音转成文字，用于搜索或记录；不做声纹与音色克隆。",
            availableAfterDeny = listOf(
                "文本搜索全程可用",
                "听书与阅读不受影响",
            ),
            alternatives = listOf(
                PermissionAlternative("文本输入", "改用键盘输入搜索词或备忘内容"),
            ),
        ),
        PermissionKind.LOCATION to PermissionExplainer(
            kind = PermissionKind.LOCATION,
            sceneTrigger = "查看地图沙盘对应大地地点或按地区浏览时。",
            purpose = "定位您所在位置，在 3D 沙盘上对齐星宿对应的地域节点。",
            availableAfterDeny = listOf(
                "地图沙盘可手动拖动浏览",
                "古籍与名著阅读不受影响",
            ),
            alternatives = listOf(
                PermissionAlternative("手动选地点", "在地图上手动选择城市或地点查看"),
            ),
        ),
        PermissionKind.CLIPBOARD to PermissionExplainer(
            kind = PermissionKind.CLIPBOARD,
            sceneTrigger = "从其他应用复制书名/链接后粘贴到落文时。",
            purpose = "读取您主动粘贴的剪贴板文本，识别书名或分享链接入库。",
            availableAfterDeny = listOf(
                "搜书名与扫码入库不受影响",
                "在线阅读照常",
            ),
            alternatives = listOf(
                PermissionAlternative("手动键入", "直接在搜索框录入书名或链接"),
            ),
        ),
        PermissionKind.FLOAT_WINDOW to PermissionExplainer(
            kind = PermissionKind.FLOAT_WINDOW,
            sceneTrigger = "开启听书悬浮窗、边读边看沙盘或桌面叠加控件时。",
            purpose = "在其他应用上层显示小窗，便于边听书边操作或对照沙盘。",
            availableAfterDeny = listOf(
                "应用内听书与沙盘正常使用",
                "不影响阅读主链",
            ),
            alternatives = listOf(
                PermissionAlternative("应用内切换", "在落文内切换听书页与沙盘页，不开悬浮窗"),
            ),
        ),
    )

    /** 按权限取说明器；未收编件回落 [FALLBACK]。 */
    fun forKind(kind: PermissionKind): PermissionExplainer = byKind[kind] ?: FALLBACK

    /** 按编码取说明器；空白或未知编码回落 [FALLBACK]，不抛异常。 */
    fun forCode(code: String): PermissionExplainer {
        val kind = PermissionKind.fromCode(code) ?: return FALLBACK
        return forKind(kind)
    }
}
