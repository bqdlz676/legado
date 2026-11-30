package io.legado.app.core.port

import io.legado.app.core.port.FontSourcePort

/**
 * 字体加载判型策略（core 功能侧，零平台依赖，纯 JVM 可测）。
 *
 * 职责：给定字体标识、来源端口、体积预算与句柄构造缝，按旧 `ui/font/FontRegistry.kt`
 * 加载顺序产出显式结果分型——成功 / 超体积拒绝 / 三类损坏失败；失败原因不再以 null 吞掉，
 * 上层可区分「超体积 / 体积不可读 / 字节不可读 / 构造失败」。
 *
 * 与老实现对应（旧文件冻结只读，见实现报告 §3.1）：
 *  - 体积红线校验对应 `FontRegistry.kt:64-66` 的 `RejectedOversize`；
 *  - 体积不可读对应 `FontRegistry.kt:59-63` 首条 `LoadFailed`；
 *  - 字节不可读对应 `FontRegistry.kt:70-74` 第二条 `LoadFailed`；
 *  - 句柄构造失败对应 `FontRegistry.kt:77-79` 第三条 `LoadFailed`。
 *
 * 边界：本策略不构造平台句柄（Typeface / FontFamily 归视觉侧），构造缝以 `(ByteArray) -> Any?`
 * 接入，返回空即判构造失败；不持有目录名、阈值数值、颜色字号等外观与装配常量。
 *
 * 〔写法口径·勿回退〕`LoadFailed` 是嵌套在 [FontLoadOutcome] 内的二级分型，Kotlin **不把
 * 接口内嵌套类型带进外层 / 实现体作用域**：厂外引用三条失败态必须写全限定名
 * `FontLoadOutcome.LoadFailed.SizeUnreadable` / `FontLoadOutcome.LoadFailed.BytesUnreadable`
 * / `FontLoadOutcome.LoadFailed.HandleConstructionFailed`；漏掉 `LoadFailed` 这一层、
 * 或用 typealias 走别名再点分型，都会 Unresolved（本仓已两次踩坑，
 * 口径同 `core/src/main/java/io/legado/app/core/host/ReadingHost.kt` 末尾注释）。
 */
object FontLoadPolicy {

    /** 预算判定分型：通过（未超红线）/ 超限拒绝（体积超出预算）。 */
    sealed interface BudgetVerdict {

        /** 体积在预算之内（含等于上限）；预算为空表示无红线约束，同样通过。 */
        object WithinBudget : BudgetVerdict

        /** 体积超出预算红线，拒绝内置，回落系统兜底。 */
        data class ExceedsBudget(val bytes: Long, val budgetBytes: Long) : BudgetVerdict
    }

    /**
     * 预算判定纯函数：输入字节数 + 上限，输出明确分型。
     *
     * 契约口径（沿用老 `size > budget` 才拒，等于上限不拒）：
     *  - [budgetBytes] 为 null：未配置红线（老 `maxSubsetBytes?.let` 空跳分支），判通过；
     *  - [bytes] <= [budgetBytes]：含等于上限，判通过；
     *  - [bytes] > [budgetBytes]：判超限拒绝。
     */
    fun judgeBudget(bytes: Long, budgetBytes: Long?): BudgetVerdict {
        val budget = budgetBytes ?: return BudgetVerdict.WithinBudget
        return if (bytes > budget) {
            BudgetVerdict.ExceedsBudget(bytes = bytes, budgetBytes = budget)
        } else {
            BudgetVerdict.WithinBudget
        }
    }

    /**
     * 按加载顺序评估一枚字体标识，产出显式 [FontLoadOutcome]。
     *
     * 顺序镜像旧注册表：先读体积 → 过预算红线 → 取字节 → 交构造缝；任一步失败即落对应
     * 失败分型，不再回传 null 让上层猜原因。
     *
     * @param identity 字体标识（文件名 / 资源名，原样保留大小写）；空白标识由上游链解析层先收口。
     * @param source 字体来源端口；体积 / 字节读取失败返回 null，由本函数转成显式失败分型。
     * @param budgetBytes 体积预算（字节）；null 表示本角色未配置红线。
     * @param constructHandle 句柄构造缝：拿到字节后由视觉侧接入平台构造；返回 null 即构造失败。
     */
    fun evaluate(
        identity: String,
        source: FontSourcePort,
        budgetBytes: Long?,
        constructHandle: (ByteArray) -> Any?,
    ): FontLoadOutcome {
        val bytes = source.sizeOf(identity)
            ?: return FontLoadOutcome.LoadFailed.SizeUnreadable(identity)

        when (val verdict = judgeBudget(bytes, budgetBytes)) {
            is BudgetVerdict.ExceedsBudget ->
                return FontLoadOutcome.RejectedOversize(
                    identity = identity,
                    bytes = bytes,
                    budgetBytes = verdict.budgetBytes,
                )
            BudgetVerdict.WithinBudget -> Unit
        }

        val payload = source.bytesOf(identity)
            ?: return FontLoadOutcome.LoadFailed.BytesUnreadable(identity)

        val handle = constructHandle(payload)
            ?: return FontLoadOutcome.LoadFailed.HandleConstructionFailed(identity)

        return FontLoadOutcome.Ready(
            identity = identity,
            bytes = bytes,
            payload = payload,
            handle = handle,
        )
    }
}

/**
 * 字体加载结果分型（core 显式失败语义，替代旧实现以 null 吞掉失败类型）。
 *
 * 对应旧 `ui/font/FontLoadResult.kt` 五态；句柄的平台类型（Typeface / FontFamily）不进 core，
 * 成功态只以 `Any` 透传构造缝产出的句柄，类型还原归视觉侧。
 */
sealed interface FontLoadOutcome {

    /** 被评估的字体标识（文件名 / 资源名）。 */
    val identity: String

    /** 校验通过：体积在红线内、字节可读、构造缝产出句柄。 */
    data class Ready(
        override val identity: String,
        val bytes: Long,
        val payload: ByteArray,
        val handle: Any,
    ) : FontLoadOutcome

    /** 超体积：文件存在且可读，但超出该角色体积红线，拒绝内置、回落系统兜底。 */
    data class RejectedOversize(
        override val identity: String,
        val bytes: Long,
        val budgetBytes: Long,
    ) : FontLoadOutcome

    /** 损坏 / 读取失败显式分型（对应旧 `LoadFailed`，三条路径各自独立成态，不许再用 null 吞）。 */
    sealed interface LoadFailed : FontLoadOutcome {

        /** 体积不可读：端口 `sizeOf` 返回 null，无法参与红线校验（老 `FontRegistry.kt:59-63`）。 */
        data class SizeUnreadable(override val identity: String) : LoadFailed

        /** 字节不可读：端口 `bytesOf` 返回 null，资产存在但读不出内容（老 `FontRegistry.kt:70-74`）。 */
        data class BytesUnreadable(override val identity: String) : LoadFailed

        /** 构造失败：字节可读但句柄构造缝返回空（损坏 / 非字体格式 / 解析异常，老 `FontRegistry.kt:77-79`）。 */
        data class HandleConstructionFailed(override val identity: String) : LoadFailed
    }
}
