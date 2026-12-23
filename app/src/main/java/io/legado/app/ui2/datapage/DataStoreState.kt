package io.legado.app.ui2.datapage

/**
 * 数据馆页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派，
 * 不允许出现第五个隐式分支；每态都有可见内容，失败态始终给重试触点。
 *
 * 与统计页口径一致：状态面只放只读快照，下载 / 导入 / 移除 / 重校验等动作由页面编排层上交
 * [PackManagerController] 执行，本件不持下载器与安装器状态。
 */
sealed interface DataStoreState {

    /** 加载中：骨架呼吸占位，不显示真实条目；无可见文案缺口。 */
    object Loading : DataStoreState

    /**
     * 就绪态：[rows] 为清单行快照（已装 / 选中 / 缺失 / 校验均由运行时现算）。
     * 清单整表为空不落到本态，由 [Empty] 承接。
     */
    data class Ready(val rows: List<PackManagerController.PackView>) : DataStoreState

    /** 空态：清单里没有可安装的数据包；仍给重试入口，不只画一幅画不出路。 */
    object Empty : DataStoreState

    /**
     * 失败态：[msg] 是人读说明（读不到清单 / 运行失败两类措辞）；空串兜底「读取数据包清单失败」。
     * 底部重试重新拉取清单，不吞错误。
     */
    data class Error(val msg: String) : DataStoreState
}

/** 字节数人类可读（B / KB / MB / GB）；非正数给「—」。汇总条与数据包行共用，避免双份口径。 */
internal fun humanReadableBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toFloat()
    var unit = 0
    while (value >= 1024f && unit < units.lastIndex) {
        value /= 1024f
        unit++
    }
    val text = String.format("%.2f", value).trimEnd('0').trimEnd('.')
    return "$text ${units[unit]}"
}
