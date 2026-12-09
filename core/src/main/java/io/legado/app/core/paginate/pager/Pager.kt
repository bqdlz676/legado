package io.legado.app.core.paginate.pager

/**
 * 纯函数翻页状态机（纯 JVM）：在总页数与当前页之间做 next / prev / jump / 首末迁移，
 * 返回新页号与端点标记。
 *
 * 为什么归 core：页号转移规则不依赖视图与持久化，同输入两次调用逐字一致；不读系统钟、
 * 不触 IO，时间戳由 [atMs] 入参传入。回环行为由 [wrap] 入参显式开启，状态机内部不藏默认回环。
 */
object Pager {

    /**
     * 下一页：末页继续下翻时，[wrap] 开启则绕回首页，否则停在末页。
     * 适用条件：总页数为正、当前页在 `[0, totalPages)` 内。
     */
    fun next(totalPages: Int, current: Int, wrap: Boolean = false, atMs: Long): PagerResult {
        validate(totalPages, current)?.let { return it }
        val last = totalPages - 1
        val page = if (current == last) {
            if (wrap) 0 else last
        } else {
            current + 1
        }
        return moved(page, totalPages, atMs)
    }

    /**
     * 上一页：首页继续上翻时，[wrap] 开启则绕回末页，否则停在首页。
     * 适用条件：总页数为正、当前页在 `[0, totalPages)` 内。
     */
    fun prev(totalPages: Int, current: Int, wrap: Boolean = false, atMs: Long): PagerResult {
        validate(totalPages, current)?.let { return it }
        val last = totalPages - 1
        val page = if (current == 0) {
            if (wrap) last else 0
        } else {
            current - 1
        }
        return moved(page, totalPages, atMs)
    }

    /**
     * 跳转到指定页：目标必须落在 `[0, totalPages)`；越界落跳转非法态，不回退到首页兜底。
     * 适用条件：总页数为正、当前页在范围内；目标页号由调用方给定。
     */
    fun jump(totalPages: Int, current: Int, target: Int, wrap: Boolean = false, atMs: Long): PagerResult {
        validate(totalPages, current)?.let { return it }
        if (target < 0 || target >= totalPages) {
            return PagerResult.JumpInvalid(
                "跳转目标 $target 越界：合法区间 [0, ${totalPages - 1}]，总页数 $totalPages",
            )
        }
        return moved(target, totalPages, atMs)
    }

    /**
     * 回到首页：端点直达，不经过中间页；[wrap] 留作接口对称，首末迁移不受回环影响。
     * 适用条件：总页数为正、当前页在范围内。
     */
    fun first(totalPages: Int, current: Int, wrap: Boolean = false, atMs: Long): PagerResult {
        validate(totalPages, current)?.let { return it }
        return moved(0, totalPages, atMs)
    }

    /**
     * 跳到末页：端点直达，不经过中间页；[wrap] 留作接口对称，首末迁移不受回环影响。
     * 适用条件：总页数为正、当前页在范围内。
     */
    fun last(totalPages: Int, current: Int, wrap: Boolean = false, atMs: Long): PagerResult {
        validate(totalPages, current)?.let { return it }
        return moved(totalPages - 1, totalPages, atMs)
    }

    /** 输入校验闸：总页非正落空总页态，当前页越界落越界态；全过返回 `null`。 */
    private fun validate(totalPages: Int, current: Int): PagerResult? {
        if (totalPages <= 0) {
            return PagerResult.EmptyTotal("总页数非正（$totalPages），回环开启也无页可绕")
        }
        if (current < 0 || current >= totalPages) {
            return PagerResult.OutOfRange(
                "当前页 $current 越界：合法区间 [0, ${totalPages - 1}]，总页数 $totalPages",
            )
        }
        return null
    }

    /** 组装迁移结果：端点标记按新页号与总页数现算，不沿用旧状态。 */
    private fun moved(page: Int, totalPages: Int, atMs: Long): PagerResult.Moved {
        return PagerResult.Moved(
            page = page,
            atFirst = page == 0,
            atLast = page == totalPages - 1,
            totalPages = totalPages,
            atMs = atMs,
        )
    }
}
