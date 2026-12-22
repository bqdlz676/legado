package io.legado.app.ui.map.fallback

import android.app.ActivityManager
import android.content.Context
import io.legado.app.constant.AppLog
import io.legado.app.ui.map.season.ClimatePreset
import splitties.init.appCtx

/** GL ES 2.0 的 reqGlEsVersion 编码（2<<16）；SDK 存根常量不导出，故本地定值。 */
private const val GL_ES_2_0 = 0x00020000

/**
 * 兜底渲染探针快照（纯数据，平台无关）：3D / GL 后端与气候 / 平台配置是否就位。
 *
 * @param glAvailable 3D 后端是否可用；false 即 GL 丢失，交兜底状态机切 2D 水墨
 * @param configAvailable 气候 / 平台配置是否经资产解析就位；缺件只置回落标志，不改出图模式
 */
data class MapProbeSnapshot(
    val glAvailable: Boolean,
    val configAvailable: Boolean,
)

/**
 * 探针口（纯 JVM 可替换桩）：生产实现读系统运行时信号；缺信号时保守收口，
 * 不把「查不到」冒充「可用」。测试可直接挂 lambda 喂固定快照。
 */
fun interface MapRenderProbe {
    /**
     * @param preset 当前季节预设；null 表示气候服务未注入
     * @param sourceConfigAvailable 气候服务侧上报：当前预设是否来自资产解析（false = 回落内置默认）
     */
    fun probe(preset: ClimatePreset?, sourceConfigAvailable: Boolean): MapProbeSnapshot
}

/**
 * 生产探针（MAP-INK-01 二期）。
 *
 * 〔GL 判定〕读系统 OpenGL ES 系统特性：命中 ES2 / ES3 任一特性即视为后端可用；
 * 无 GL 上下文 / 特性查询抛异常时保守判 [MapProbeSnapshot.glAvailable] = false，
 * 由兜底档走 2D 水墨。当前 build 的 3D 后端为 Compose Canvas 软渲染，真实 GLES 管线
 * 落地后探针接真实上下文即可，桥接重试 / 回切口径不变。
 *
 * 〔配置判定〕预设非空且服务侧上报来自资产解析才算配置可用；内置四季兜底视同配置缺件，
 * 与 core 状态机「配置缺失只置回落标志」口径一致。
 */
object AndroidMapRenderProbe : MapRenderProbe {

    override fun probe(preset: ClimatePreset?, sourceConfigAvailable: Boolean): MapProbeSnapshot {
        val glAvailable = probeGlEsFeature()
        val configAvailable = preset != null && sourceConfigAvailable
        return MapProbeSnapshot(glAvailable = glAvailable, configAvailable = configAvailable)
    }

    /**
     * 读 PackageManager 的 OpenGL ES 特性；查询失败回落 false（保守走水墨），
     * 异常不外抛穿透渲染层。
     */
    private fun probeGlEsFeature(): Boolean = runCatching {
        // PackageManager 无 FEATURE_OPENGL_ES2/3 常量；GL ES 能力以设备配置的 reqGlEsVersion 为准。
        // 此处直接写 0x00020000（GL ES 2.0 编码 2<<16）：SDK 存根未导出 ConfigurationInfo.GL_ES_VERSION_2_0 常量。
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val req = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        req >= GL_ES_2_0
    }.getOrElse {
        AppLog.put("地图 GL 探针：系统特性读取失败，保守判后端不可用", it)
        false
    }
}
