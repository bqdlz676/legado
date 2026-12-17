package io.legado.app.ui.map.relativity

import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.core.relativity.sky.RelativitySkyHost
import io.legado.app.help.sensor.GyroBridge

/**
 * 相对论卫星 · 第一人称天球 Android 宿主（R4 地面模式闭环入口）。
 *
 * 职责：装配 core 内核 [RelativitySkyHost]，挂 Compose 自绘壳 [RelativitySkyScreen]；
 * 申领姿态传感器桥（罗盘 / 陀螺仪），把系统末次已知定位写入门面；定位 / 传感器任一缺失
 * 均走内核兜底（赤道演示点 + 触屏拖动），不留空白态。
 *
 * 边界：本件不重算星历、不接实时 TLE；卫星落位与过境结论全部来自 R1 冻结数据包，
 * 内核只做地平投影与姿态换算。
 */
class RelativitySkyActivity : AppCompatActivity() {

    private var host: RelativitySkyHost? = null
    private var sensorAvailable: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bundle = runCatching { RelativitySkyAssets.load() }.getOrNull()
        val skyHost = if (bundle != null) {
            RelativitySkyHost(
                config = bundle.config,
                thresholds = bundle.thresholds,
                stalenessPolicy = bundle.staleness,
                stations = bundle.stations,
                satellites = bundle.satellites,
            )
        } else {
            // 数据包缺失：装配空表内核，落 missing 兜底态，不崩不空白。
            RelativitySkyHost(
                config = RelativitySkyAssets.defaultConfig(),
                thresholds = RelativitySkyAssets.defaultThresholds(),
                stalenessPolicy = RelativitySkyAssets.defaultPolicy(),
                stations = emptyList(),
                satellites = emptyList(),
            )
        }
        host = skyHost

        // 姿态桥持牌：level>0 即罗盘 / 陀螺仪至少一路在线；false 退回触屏手动拖动。
        sensorAvailable = GyroBridge.acquire(SENSOR_HOST, this)
        if (sensorAvailable) skyHost.setSensorPose(true, 0.0, 0.0, 0.0)

        injectLastLocation(skyHost)

        setContent {
            RelativitySkyScreen(
                host = skyHost,
                sensorAvailable = sensorAvailable,
                onBack = { finish() },
            )
        }
    }

    /** 末次已知定位注入；无权限 / 无提供者 / 无缓存均回落内核兜底演示点，不弹权限墙。 */
    private fun injectLastLocation(skyHost: RelativitySkyHost) {
        @Suppress("MissingPermission")
        val last: Location? = runCatching {
            val lm = getSystemService(LOCATION_SERVICE) as? LocationManager
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
        if (last != null) skyHost.setLocation(last.latitude, last.longitude, last.altitude)
    }

    override fun onResume() {
        super.onResume()
        runCatching { GyroBridge.setDisplayRotation(windowManager.defaultDisplay.rotation) }
    }

    override fun onPause() {
        super.onPause()
        GyroBridge.release(SENSOR_HOST)
    }

    override fun onDestroy() {
        super.onDestroy()
        GyroBridge.release(SENSOR_HOST)
        host = null
    }

    private companion object {
        /** 姿态桥持牌标识，与书架 / 地图 / 战役三宿主隔离（引用计数口径）。 */
        const val SENSOR_HOST: String = "relativity-sky"
    }
}
