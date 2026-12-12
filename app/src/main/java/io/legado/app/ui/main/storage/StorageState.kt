package io.legado.app.ui.main.storage

/**
 * 存储页整页状态契约。纯 Kotlin 不可变快照，渲染层穷尽 `when` 分派，不留隐式空分支。
 */
internal sealed interface StorageUiState {

    /** 首启遍历中：骨架呼吸占位，不展示真实条目。 */
    object Loading : StorageUiState

    /** 就绪：[snapshot] 为六类实测快照；整表异常由 [Error] 承接，不混进本态。 */
    data class Ready(val snapshot: StorageSnapshot) : StorageUiState

    /** 读取整表失败：[msg] 可人读说明；底部给重试触点，不吞错误。 */
    data class Error(val msg: String) : StorageUiState
}

/** 单类行内运行态：进行中标记 + 最近一次清理结论（成功释放量 / 失败原因）。 */
internal data class BucketJob(
    val running: Boolean = false,
    val result: String? = null,
    val failed: Boolean = false,
)

/**
 * 二次确认请求。
 *
 * @property target 单类清理或清空全部。
 * @property step 确认步数：1 = 首次警示，2 = 不可撤销再确认；两步都过才执行。
 */
internal data class ConfirmRequest(
    val target: ConfirmTarget,
    val step: Int = 1,
)

/** 确认弹窗作用对象：单类或全部。 */
internal sealed class ConfirmTarget {
    data class One(val bucket: StorageBucket) : ConfirmTarget()
    object All : ConfirmTarget()
}
