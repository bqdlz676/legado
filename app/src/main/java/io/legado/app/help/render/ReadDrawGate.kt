package io.legado.app.help.render

import java.util.concurrent.ConcurrentHashMap

/**
 * 阅读绘制抑制闸（切片-21 · 21-5：GPU 不竞争）。
 *
 * 背景：地图（球面 / 平面 / 沙盘 / 穿越 / 星空）前台 resumed 期间，阅读页若继续 onDraw，
 * 两套绘制面在同一 GPU 线程抢上下文；本闸按宿主持牌置位，阅读绘制面在抑制期 onDraw 直接
 * 空返回，地图退到后台 / 关闭时成对摘牌恢复，切回首帧即恢复绘制，不留空白态。
 *
 * 口径：
 * - 持牌引用计数：key 为宿主标识（`map-shell` / `globe` / `place-map`），同一宿主重入只算
 *   一张牌；生命周期成对错乱时，一个宿主的 onPause 不会摘掉另一宿主的牌；
 * - 成对、幂等：[suppress] 重复置位不叠加监听，[release] 重复摘牌安全，最后一张牌摘掉才解除
 *   抑制；无残留回调 listener（持牌集合清空即残留为 0）；
 * - 不持有 Activity / View 引用：只记字符串宿主标识，不存在静态强引用泄漏；
 * - 纯 JVM：无 android.* import；onDraw 里只读一个 [isSuppressed] 布尔，不做阻塞 IO。
 */
object ReadDrawGate {

    /** 持牌宿主集合；并发安全，Activity 生命周期与绘制线程各自读写不串牌。 */
    private val holders = ConcurrentHashMap.newKeySet<String>()

    /** 任一地图宿主持牌即视为阅读绘制应抑制；绘制线程每次 onDraw 只读此标志。 */
    @Volatile
    var isSuppressed: Boolean = false
        private set

    private fun refresh() {
        isSuppressed = holders.isNotEmpty()
    }

    /** 地图宿主回前台：上牌抑制阅读绘制；重复上牌幂等，不叠加监听。 */
    fun suppress(host: String) {
        holders.add(host)
        refresh()
    }

    /** 地图宿主退后台 / 关闭：摘牌；重复摘牌幂等，最后一张牌摘掉才解除抑制。 */
    fun release(host: String) {
        holders.remove(host)
        refresh()
    }

    /** 持牌宿主数（单测 / 诊断用；残留回调 listener 数=0 即此集合清空）。 */
    fun holderCount(): Int = holders.size

    /** 仅供单测复位：用例之间清牌，不改变生产「生命周期成对调用」的口径。 */
    internal fun reset() {
        holders.clear()
        refresh()
    }
}
