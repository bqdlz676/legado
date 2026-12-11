package io.legado.app.core.robust

/**
 * 空数据三态兜底（N-004）。
 *
 * 为什么要有它：宿主页在「没数据」时最容易被写成一片空白，用户读不出「还在加载」和「已经坏了」的区别，
 * 结果就是把人挡在门口不告诉为什么。三态必须互斥且各有各的话，才不会退化成空白页。
 *
 * 适用条件：任何列表/详情/沙盘面板在渲染前先过 [resolve]，拿到的状态直接驱动界面，禁止各处自己判空。
 * 纯 JVM，零 Android/Compose 依赖 —— 这样它能在 core 单测里直接验，不必起模拟器。
 */
sealed class EmptyDataFallback {

    /** 正在加载：界面给骨架屏或暖金扫光，禁给"暂无内容"。 */
    data object Loading : EmptyDataFallback()

    /** 加载成功但确实没数据：给出「空得有理」的标题与提示，而不是留白。 */
    data class Empty(val title: String, val hint: String) : EmptyDataFallback()

    /** 加载失败：必须带可读原因；[retryable] 决定界面上要不要给"重试"。 */
    data class Failed(val reason: String, val retryable: Boolean) : EmptyDataFallback()

    /** 有数据：交给宿主正常渲染（存在这一态是为了让 resolve 对四类输入都封闭，不留隐式分支）。 */
    data class Data(val count: Int) : EmptyDataFallback()

    companion object {
        const val DEFAULT_EMPTY_TITLE: String = "暂无内容"
        const val DEFAULT_EMPTY_HINT: String = "换个条件再试试"
        const val DEFAULT_FAIL_REASON: String = "加载失败，请稍后再试"

        /**
         * 把散落在各处的三个布尔/可空量收敛成一个状态。
         *
         * 优先级故意定成 加载中 > 失败 > 空 > 有数据：
         * 因为「正在加载」时弹「失败了」是最伤人的误报，而快要成功时又弹失败同样如此；
         * 反之 loading 与 error 同时为真只可能出现在重试瞬间，此时该显示加载，不该显示错误。
         *
         * @param loading 是否在请求中
         * @param error 失败原因，null 表示没失败；空白字符串按「没写原因」处理而不是当成功
         * @param count 已到手的数据条数，负数按 0 处理（上游算差值时可能出现负数）
         */
        fun resolve(
            loading: Boolean,
            error: String?,
            count: Int,
            emptyTitle: String = DEFAULT_EMPTY_TITLE,
            emptyHint: String = DEFAULT_EMPTY_HINT,
            retryable: Boolean = true,
        ): EmptyDataFallback {
            if (loading) return Loading
            val reason = error?.trim().orEmpty()
            if (reason.isNotEmpty()) return Failed(reason, retryable)
            // error 传了但全是空白：算「上游给了一个空原因」，仍然要当失败报，否则用户看到空白页会更困惑
            if (error != null) return Failed(DEFAULT_FAIL_REASON, retryable)
            val safeCount = if (count < 0) 0 else count
            if (safeCount == 0) {
                return Empty(
                    title = emptyTitle.trim().ifEmpty { DEFAULT_EMPTY_TITLE },
                    hint = emptyHint.trim().ifEmpty { DEFAULT_EMPTY_HINT },
                )
            }
            return Data(safeCount)
        }
    }
}
