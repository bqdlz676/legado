package io.legado.app.port

import io.legado.app.core.port.ClockPort
import io.legado.app.core.port.Toast2Port
import io.legado.app.core.port.ToastRecord

/**
 * [Toast2Port] 的唯一生产实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 平台 API 回源（grep 命中行，禁止编造方法名；Toast 端口的适配器是全仓唯一允许触碰平台
 * Toast 的端口实现，core 侧消费方只依赖 [Toast2Port] 接口，grep 不到本实现类名，R4）：
 *  - `Toast.makeText(context, msg, duration).show()` 直接调用点：
 *    `app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt:289`
 *    `Toast.makeText(this@InkReadActivity, ..., Toast.LENGTH_SHORT).show()`（档位常量见 :292）
 *    `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:114`
 *    `Toast.makeText(this, "先打开一本书", Toast.LENGTH_SHORT).show()`
 *    `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:125`
 *    `Toast.makeText(this@RelationActivity, ..., Toast.LENGTH_LONG)`
 *    `app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:158`
 *    `Toast.makeText(this@RelationActivity, ...)`
 *  - 既有扩展封装内的 `Toast.makeText`：
 *    `app/src/main/java/io/legado/app/utils/ToastUtils.kt:48`
 *    `toastLegacy = Toast.makeText(this, message, Toast.LENGTH_SHORT)`
 *    `app/src/main/java/io/legado/app/utils/ToastUtils.kt:70`
 *    `toastLegacy = Toast.makeText(this, message, Toast.LENGTH_LONG)`
 *  - 既有 `Toast` 构造 / 展示：`app/src/main/java/io/legado/app/utils/ToastUtils.kt:30`
 *    `toast = Toast(this)`；`:39` `toast?.show()`。
 *
 * 为什么平台投递注入为 lambda：保持适配器可在纯 JVM 环境装配测试；`Toast.makeText` 的真实
 * 绑定推迟到启动接线层，lambda 内才允许调用平台 Toast。去重窗判定（500ms）与留痕记录在本类
 * 完成；时钟经 [ClockPort] 注入，实现内不直读系统时钟。平台只收 `LENGTH_SHORT` /
 * `LENGTH_LONG` 档位，`ms` 到档位的映射在接线层完成，本类不臆造任意时长的平台 API。
 */
class Toast2PortAdapter(
    private val clock: ClockPort,
    private val platformShow: (CharSequence, Int) -> Unit,
) : Toast2Port {

    /** 同文上次投递时刻（epoch 毫秒）；去重窗判定用。 */
    private val lastShownAt = mutableMapOf<String, Long>()

    /** 全部调用留痕，按调用顺序排列；供测试 / 接线对账。 */
    private val records = mutableListOf<ToastRecord>()

    override fun show(msg: String, ms: Int): ToastRecord {
        val now = clock.nowMillis()
        if (msg.isBlank()) {
            val record = ToastRecord(msg, now, deduped = false)
            records.add(record)
            return record
        }
        val previous = lastShownAt[msg]
        val deduped = previous != null && now - previous < Toast2Port.DEDUP_WINDOW_MS
        if (!deduped) {
            lastShownAt[msg] = now
            runCatching { platformShow(msg, ms) }
        }
        val record = ToastRecord(msg, now, deduped)
        records.add(record)
        return record
    }

    /** 全部留痕记录快照，按调用顺序排列。 */
    fun snapshot(): List<ToastRecord> = records.toList()
}
