package io.legado.app.ui.map.globe.host

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.help.artifact.closure.DeityClosure
import io.legado.app.help.render.ReadDrawGate
import io.legado.app.ui.map.globe.offline.TextureKind
import io.legado.app.utils.NetworkUtils

/**
 * 地球仪 Android 宿主（地图页入口接线目标）。
 *
 * 职责：持有纯 JVM [GlobeHostController]，把 Compose 自绘壳 [GlobeScreenHost] 挂上；
 * 网络状态经 [NetworkUtils] 转发门面离线兜底，内置种子素材（星空 / 地名 atlas / 战役
 * 路线）视为本机预缓存，未联网时门面自动切程序化 / 种子兜底，不空白、不崩溃。
 *
 * 本类不实现 GLES 底层渲染：球体三维网格与纹理 pass 留后续渲染层切片；当前壳走
 * Compose Canvas 正交投影的程序化舆图，门面几何 / 回放 / 离线逻辑全部真实调用。
 */
class GlobeActivity : AppCompatActivity() {

    private lateinit var host: GlobeHostController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = GlobeHostController()

        // §7.6 / §9.2：读取反跳 extra（phase / deityId / cosmoAnchor）；非法 / 缺失回退 EARTH，不崩、不留空态。
        host.applyCosmoFocus(
            phase = intent.getStringExtra(EXTRA_PHASE),
            deityId = intent.getStringExtra(EXTRA_DEITY_ID),
            cosmoAnchor = intent.getStringExtra(EXTRA_COSMO_ANCHOR),
        )
        // 闭环十条反跳：定位既有五方锚点（中央组落中原 34N/112E，不造第六锚点）；非闭环 / 查不到不飞行。
        host.cosmoFocus?.deityId?.let { deityId ->
            DeityClosure.viewRouteForId(deityId)?.let { route ->
                host.flyTo(route.anchor.lat, route.anchor.lng)
            }
        }

        // 网络观察层写入：在线 / 离线决定门面走真实纹理还是缓存 / 程序化兜底。
        host.setOnline(NetworkUtils.isAvailable())
        // 内置种子素材随包就位，按预缓存登记；卫星 / 云层等远程纹理未命中时走兜底。
        host.markAssetCached(TextureKind.STAR_SKY)
        host.markAssetCached(TextureKind.LABEL_ATLAS)
        host.markAssetCached(TextureKind.CAMPAIGN_ROUTES)

        setContent {
            GlobeScreenHost(host = host, onBack = { finish() })
        }
    }

    override fun onResume() {
        super.onResume()
        // 回前台时刷新一次网络档位，覆盖中途断网 / 复网的情况。
        host.setOnline(NetworkUtils.isAvailable())
        // 地图前台：置抑制闸，阅读页 onDraw 空返回，不与地图抢 GPU 线程（切片-21 · 21-5）。
        ReadDrawGate.suppress(HOST_GLOBE)
    }

    override fun onPause() {
        // 成对摘牌：地球仪退后台 / 关闭后解除抑制，阅读页切回首帧即恢复绘制。
        ReadDrawGate.release(HOST_GLOBE)
        super.onPause()
    }

    private companion object {
        /** extra 键（§7.6.1）：相位 / 神仙反跳主键 / 定位锚点键。 */
        const val EXTRA_PHASE: String = "phase"
        const val EXTRA_DEITY_ID: String = "deityId"
        const val EXTRA_COSMO_ANCHOR: String = "cosmoAnchor"

        /** 抑制闸宿主标识（21-5）：地球仪宿主持牌，成对 onResume/onPause 调用。 */
        const val HOST_GLOBE: String = "globe"
    }
}
