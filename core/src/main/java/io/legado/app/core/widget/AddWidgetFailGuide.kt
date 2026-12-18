package io.legado.app.core.widget

/**
 * 识别到的厂商路径；未知厂商落 [UNKNOWN] 走通用兜底，不抛异常。
 */
enum class WidgetVendor {
    HUAWEI,
    XIAOMI,
    OPPO,
    VIVO,
    HONOR,
    UNKNOWN,
}

/**
 * 添加组件/快捷方式失败后的引导结果。
 *
 * @param vendorKey 厂商枚举键，供外壳上报与分流。
 * @param vendorName 厂商展示名；未知厂商为「通用」。
 * @param steps 该厂商桌面添加路径的分步指引（不可变）。
 * @param dualCloneReminder 应用分身/双开两边授权提醒，任何厂商都附带。
 */
data class FailGuide(
    val vendorKey: String,
    val vendorName: String,
    val steps: List<String>,
    val dualCloneReminder: String,
)

/**
 * 组件/快捷方式添加失败的厂商路径引导（WIDGET-HOME-01，v3 §6.6）。
 *
 * 兜底原则：厂商名缺失、空串或方言对不上时回落通用路径，不崩；
 * 所有路径都附「应用分身两边授权」提醒——双开/分身只在一边授权时，组件同样不显示。
 */
object AddWidgetFailGuide {

    /** 分身授权提醒：固定文案，两边空间都要给组件与快捷方式权限。 */
    const val DUAL_CLONE_REMINDER: String =
        "应用分身/双开环境：须在主空间与分身空间两边都授予组件与快捷方式权限，仅一边授权组件不显示。"

    /** 按厂商关键字归类；识别不出回落 [WidgetVendor.UNKNOWN]。 */
    fun vendorOf(raw: String?): WidgetVendor {
        val key = raw?.trim()?.lowercase().orEmpty()
        return when {
            key.isEmpty() -> WidgetVendor.UNKNOWN
            key.contains("huawei") || key.contains("华为") -> WidgetVendor.HUAWEI
            key.contains("honor") || key.contains("荣耀") -> WidgetVendor.HONOR
            key.contains("xiaomi") || key.contains("小米") ||
                key.contains("redmi") || key.contains("红米") -> WidgetVendor.XIAOMI
            key.contains("oppo") || key.contains("oneplus") || key.contains("一加") -> WidgetVendor.OPPO
            key.contains("vivo") || key.contains("iqoo") -> WidgetVendor.VIVO
            else -> WidgetVendor.UNKNOWN
        }
    }

    /** 取失败引导；厂商配置缺失时自动走通用路径。 */
    fun guide(vendor: String?): FailGuide = when (vendorOf(vendor)) {
        WidgetVendor.HUAWEI -> FailGuide(
            vendorKey = WidgetVendor.HUAWEI.name,
            vendorName = "华为",
            steps = listOf(
                "桌面长按空白处进入编辑，选择「服务卡片/小组件」。",
                "在列表找到落文，长按拖动到桌面空位。",
                "若列表为空：桌面下滑搜索「小组件」，确认桌面启动器权限未被禁用。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
        WidgetVendor.XIAOMI -> FailGuide(
            vendorKey = WidgetVendor.XIAOMI.name,
            vendorName = "小米/红米",
            steps = listOf(
                "桌面长按空白处，选择「添加小组件」。",
                "找到落文组件，拖动到桌面空位。",
                "抽屉模式：在抽屉长按落文图标，选择「添加到桌面/创建快捷方式」。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
        WidgetVendor.OPPO -> FailGuide(
            vendorKey = WidgetVendor.OPPO.name,
            vendorName = "OPPO/一加",
            steps = listOf(
                "桌面长按空白处，选择「插件/小组件」。",
                "找到落文组件，拖动到桌面空位。",
                "抽屉模式：长按落文图标，选择「添加到桌面」。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
        WidgetVendor.VIVO -> FailGuide(
            vendorKey = WidgetVendor.VIVO.name,
            vendorName = "vivo/iQOO",
            steps = listOf(
                "桌面长按空白处，选择「桌面插件」。",
                "找到落文组件，拖动到桌面空位。",
                "抽屉模式：上滑进入抽屉，长按落文图标添加组件。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
        WidgetVendor.HONOR -> FailGuide(
            vendorKey = WidgetVendor.HONOR.name,
            vendorName = "荣耀",
            steps = listOf(
                "桌面长按空白处进入编辑，选择「服务卡片/小组件」。",
                "找到落文组件，长按拖动到桌面空位。",
                "若入口缺失：设置-应用-应用管理中确认桌面启动器未被限制。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
        WidgetVendor.UNKNOWN -> FailGuide(
            vendorKey = WidgetVendor.UNKNOWN.name,
            vendorName = "通用",
            steps = listOf(
                "桌面长按空白处（或双指捏合）进入编辑，打开「小组件/插件」列表。",
                "在列表找到落文，拖动到桌面空位。",
                "若仍无入口：到设置-应用管理检查桌面启动器的组件与快捷方式权限。",
            ),
            dualCloneReminder = DUAL_CLONE_REMINDER,
        )
    }
}
