package io.legado.app.core.port

/**
 * FU-204 Toast 时序端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：前台短时反馈（成功 / 失败 / 提示）若直调平台 Toast，纯 JVM 单测无法断言
 * 「这条是否真的弹出、同文是否在去重窗内被压住」。本端口把「展示一条短时消息 + 同文短窗
 * 去重」抽象出去：生产实现桥到平台 Toast，测试实现落内存记录；调用方只认 [Toast2Port]。
 *
 * 并存关系（R5 对照组）：仓内既有 [NotificationPort] 走系统通知栏提醒（notify / cancel、
 * 标识覆盖、后台到点 / 下载完成）；本端口走前台浮层短时反馈，平台通道与生命周期不同。按 R5
 * 宽反馈域口径挂 `2` 后缀与既有通知端口并存对照，互不吞并。既有 Toast 件均非 core 端口：
 *  - `app/src/main/java/io/legado/app/utils/ToastUtils.kt:48` / `:70`
 *    `Toast.makeText(...)` 既有扩展封装（`toastOnUi` / `longToastOnUiLegacy`）。
 *  - `app/src/main/java/io/legado/app/ui/components/InkToast.kt:37` / `:39`
 *    `ToastKind` / `ToastMessage` —— Compose 视觉件，不承担投递时序。
 *
 * 去重口径：同一消息在 [DEDUP_WINDOW_MS]（500 毫秒）内重复调用，第二次起记为
 * `deduped=true`，不再投递平台；窗口边界按「`now - lastShown < 500ms` 判重」，恰好 500ms
 * 不算重。时钟由实现层注入（生产接平台时钟，测试接固定 / 脚本时钟），端口接口不直读系统时钟。
 *
 * 边界：空白消息不投递平台，仍留一条 `deduped=false` 记录；本端口不向调用方抛异常。
 * 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface Toast2Port {

    /**
     * 展示一条短时消息；同文 500ms 去重窗内重复调用记为去重。
     *
     * @param msg 消息文本；空白串不投递平台。
     * @param ms 展示时长（毫秒）；生产接线层据此映射平台短时 / 长时档位，端口层不换算平台常量。
     * @return 本次调用的留痕记录（消息、时刻、是否被去重压住）。
     */
    fun show(msg: String, ms: Int): ToastRecord

    companion object {
        /** 同文去重窗长度（毫秒）；FU-204 冻结 500ms。 */
        const val DEDUP_WINDOW_MS: Long = 500L
    }
}

/**
 * 一次 Toast 调用的留痕快照（不可变 DTO，不携带平台句柄）。
 *
 * @param msg 消息原文；空白串原样留痕。
 * @param shownAtMs 本次调用时刻（epoch 毫秒，由注入时钟给出；测试桩可固定）。
 * @param deduped `true` 表示命中 500ms 去重窗、未再投递平台；`false` 表示本次实际投递。
 */
data class ToastRecord(
    val msg: String,
    val shownAtMs: Long,
    val deduped: Boolean,
)
