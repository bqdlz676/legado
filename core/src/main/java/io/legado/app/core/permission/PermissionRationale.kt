package io.legado.app.core.permission

/**
 * PRIV-PERM-01 权限三段式说明器内核。
 *
 * 规格落点（§6.0 PRIV-PERM-01）：所有敏感权限按三段式「触发场景 + 用途 + 拒绝后哪些功能仍可用」
 * 说明；拒绝后给替代方案（通知栏控制/文本输入/手动选图），不循环弹窗；系统设置跳转失败给逐厂商
 * 手动路径与「应用分身两边授权」提醒。断言：主流厂商/拒绝/永久拒绝/设置页缺失四路径。
 * kill switch：跳转失败给手动路径。
 *
 * 基线差距：`PermissionActivity.showSettingDialog()` 只收一段 rationale 文案，无三段结构化说明、
 * 无替代方案与手动路径。本件把三段模型、替代方案、厂商手动路径收口为纯内核，说明器按模型落字。
 *
 * 二阶影响：
 *  - 三段式与防循环弹窗解耦：说明文案结构化，拒绝次数闸门仍由宿主控制；
 *  - 替代方案按权限类型给：通知权限→通知栏控制；相机→手动选图；麦克风→文本输入；
 *  - 设置页缺失：给通用手动路径 + 应用分身提醒，不引导死路。
 */
data class PermissionRationale(
    val permission: String,
    /** 触发场景：什么动作会拉起该权限。 */
    val scene: String,
    /** 用途：权限用来做什么。 */
    val usage: String,
    /** 拒绝后仍可用的功能清单。 */
    val keptCapabilities: List<String>,
    /** 拒绝后的替代方案清单。 */
    val alternatives: List<String>,
)

/**
 * 系统设置跳转失败时的手动路径指引。
 *
 * @param permission 权限标识。
 * @param vendorLabel 厂商/系统名。
 * @param steps 手动授权步骤（按顺序列出）。
 * @param cloneHint 应用分身两边授权提醒。
 */
data class PermissionManualPath(
    val permission: String,
    val vendorLabel: String,
    val steps: List<String>,
    val cloneHint: String,
)

/** 权限说明目录：按权限标识取三段式文案；未登记回落通用说明。 */
object PermissionRationaleCatalog {

    const val PERMISSION_CAMERA = "camera"
    const val PERMISSION_MICROPHONE = "microphone"
    const val PERMISSION_NOTIFICATION = "notification"
    const val PERMISSION_STORAGE = "storage"
    const val PERMISSION_ALERT_WINDOW = "alert_window"

    private val catalog: Map<String, PermissionRationale> = mapOf(
        PERMISSION_CAMERA to PermissionRationale(
            permission = PERMISSION_CAMERA,
            scene = "扫书封 / 导入图片时调用",
            usage = "识别封面与书籍信息，辅助入库",
            keptCapabilities = listOf("手动录入书名作者", "选择本机已有书籍文件导入"),
            alternatives = listOf("手动选图入库", "手动录入书目"),
        ),
        PERMISSION_MICROPHONE to PermissionRationale(
            permission = PERMISSION_MICROPHONE,
            scene = "语音搜索 / 听书入口调用",
            usage = "识别语音输入并转成文本搜索",
            keptCapabilities = listOf("文本搜索", "浏览书架与发现页"),
            alternatives = listOf("降级为文本输入搜索"),
        ),
        PERMISSION_NOTIFICATION to PermissionRationale(
            permission = PERMISSION_NOTIFICATION,
            scene = "追更更新与下载完成提醒",
            usage = "推送章节更新与下载状态通知",
            keptCapabilities = listOf("阅读", "书架管理", "手动检查更新"),
            alternatives = listOf("通知栏手动查看更新"),
        ),
        PERMISSION_STORAGE to PermissionRationale(
            permission = PERMISSION_STORAGE,
            scene = "导入本地书籍 / 导出笔记",
            usage = "读写本机书籍文件与备份内容",
            keptCapabilities = listOf("在线书源阅读", "云端同步内容"),
            alternatives = listOf("通过书源在线添加书籍"),
        ),
        PERMISSION_ALERT_WINDOW to PermissionRationale(
            permission = PERMISSION_ALERT_WINDOW,
            scene = "听书悬浮控制窗",
            usage = "在其他应用上层显示朗读控制条",
            keptCapabilities = listOf("应用内听书控制"),
            alternatives = listOf("退回应用内控制条"),
        ),
    )

    /** 取三段式说明；未登记回落通用文案。 */
    fun rationaleFor(permission: String): PermissionRationale =
        catalog[permission] ?: PermissionRationale(
            permission = permission,
            scene = "相关功能触发时调用",
            usage = "完成该功能所需的系统能力",
            keptCapabilities = listOf("其余基础阅读功能不受影响"),
            alternatives = listOf("可在系统设置中重新授权"),
        )

    /**
     * 系统设置跳转失败时的手动路径；厂商未知给通用步骤。
     * @param permission 权限标识。
     * @param vendor 厂商/系统名；null 表示未知。
     */
    fun manualPathFor(permission: String, vendor: String?): PermissionManualPath {
        val label = vendor ?: "本机系统"
        val steps = listOf(
            "打开系统「设置」",
            "进入「应用管理」找到落文",
            "在「权限」中开启对应项",
        )
        return PermissionManualPath(
            permission = permission,
            vendorLabel = label,
            steps = steps,
            cloneHint = "若使用应用分身，需在分身两侧分别授权",
        )
    }

    /** 不循环弹窗：拒绝达到阈值后不再弹说明框，直接走拒绝回调。 */
    const val DENY_GATE_THRESHOLD = 5
}
