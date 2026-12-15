package io.legado.app.ui.map.sandbox

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.legado.app.help.ExternalAssetResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 战役 JSON Android 薄适配：外置包优先 / APK 兜底读流，交纯 JVM 解析；失败返 null 回落 DEM / 种子。 */
object CampaignTerrainLoader {

    /** 战役资产路径单源；收口到 [SandboxConfig]，与 DEM 路径同口径。 */
    const val ASSET_PATH: String = SandboxConfig.CAMPAIGN_ASSET_PATH

    /** 阻塞读 + 解析；调用方必须挂在后台调度。失败返 null，不外抛。 */
    fun readBlocking(context: Context): CampaignTerrain? =
        runCatching {
            ExternalAssetResolver.open(context, ASSET_PATH)?.use { stream ->
                CampaignTerrainParser.parse(stream.readBytes().toString(Charsets.UTF_8))
            }
        }.getOrNull()
}

/** 订阅战役地形装载状态：首帧 null，后台解析完成后回填 [CampaignTerrain]。 */
@Composable
fun rememberCampaignTerrain(): CampaignTerrain? {
    val context = LocalContext.current
    var meta by remember { mutableStateOf<CampaignTerrain?>(null) }
    DisposableEffect(context) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            val parsed = CampaignTerrainLoader.readBlocking(context)
            withContext(Dispatchers.Main) { meta = parsed }
        }
        onDispose { scope.cancel() }
    }
    return meta
}
