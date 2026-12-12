package io.legado.app.ui.main.library

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView

/**
 * 名物图鉴宿主（X78）。
 *
 * 与引用侧对齐：
 * - 包名 [io.legado.app.ui.main.library]、类名 [ArtifactDetailActivity]，
 *   与 `ExploreStateHolder.kt:15` import、`:139` `ActivityTarget(ArtifactDetailActivity::class.java)`、
 *   `AndroidManifest.xml:113` `.ui.main.library.ArtifactDetailActivity` 逐字一致；
 * - 目录模式由发现页「名物」条目直接打开；带 `artifactId` 直达条目详情，
 *   带 `registrationId` / `taxonomy` 直达指定类目（深链参数从 Intent 读取）。
 *
 * 数据装配收口在 [ArtifactCatalog]；本件只做宿主与深链解析，不持内核索引。
 */
class ArtifactDetailActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val artifactId = intent.getStringExtra(EXTRA_ARTIFACT_ID).orEmpty().trim()
        val registrationId = intent.getStringExtra(EXTRA_REGISTRATION_ID).orEmpty().trim()
        val taxonomyWire = intent.getStringExtra(EXTRA_TAXONOMY_WIRE).orEmpty().trim()

        setContentView(ComposeView(this).apply {
            setContent {
                ArtifactAtlasScreen(
                    initialArtifactId = artifactId,
                    initialRegistrationId = registrationId,
                    initialTaxonomyWire = taxonomyWire,
                    onBack = { finish() },
                )
            }
        })
    }

    companion object {
        /** 深链 extra：条目主键（带则直达详情）。 */
        const val EXTRA_ARTIFACT_ID = "artifactId"

        /** 深链 extra：注册表登记 id（直达指定类目）。 */
        const val EXTRA_REGISTRATION_ID = "registrationId"

        /** 深链 extra：类目中文主名（Taxonomy wire，与 registrationId 二选一收口）。 */
        const val EXTRA_TAXONOMY_WIRE = "taxonomy"
    }
}
