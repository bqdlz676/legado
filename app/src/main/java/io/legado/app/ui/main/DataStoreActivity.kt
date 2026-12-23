package io.legado.app.ui.main

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.ui2.datapage.DataStoreScreen

/**
 * 数据馆（数据包管理页）宿主。
 *
 * 由 [PackAutoPilotConnector] 订阅 `OPEN_DATA_STORE` 事件后拉起；Intent extra：
 * - [EXTRA_FOCUS_PACK_ID]：定向定位的片（阅读页缺语料提示跳来），null 表示普通进入；
 * - [EXTRA_REASON]：可读说明，随页保留供排查，不参与匹配判定。
 *
 * 页面本体 [DataStoreScreen] 已自带四态（加载 / 就绪 / 空 / 失败）与重试触点；
 * 本宿主只做 Intent 接参与返回壳，不复制清单 / 下载 / 导入逻辑。
 */
class DataStoreActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val focusPackId = intent.getStringExtra(EXTRA_FOCUS_PACK_ID)
        setContent {
            DataStoreScreen(
                onBack = { finish() },
                focusPackId = focusPackId,
            )
        }
    }

    companion object {
        const val EXTRA_FOCUS_PACK_ID = "focusPackId"
        const val EXTRA_REASON = "reason"

        /** 拉起数据馆；[packId] 为 null 时页面展示全量清单。 */
        fun start(context: Context, packId: String?, reason: String?) {
            val intent = Intent(context, DataStoreActivity::class.java).apply {
                putExtra(EXTRA_FOCUS_PACK_ID, packId)
                putExtra(EXTRA_REASON, reason)
            }
            context.startActivity(intent)
        }
    }
}
