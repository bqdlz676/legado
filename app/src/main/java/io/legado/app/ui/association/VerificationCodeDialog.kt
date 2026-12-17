package io.legado.app.ui.association

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.help.source.SourceVerificationHelp
import io.legado.app.model.ImageProvider
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.showDialogFragment

/**
 * 图片验证码对话框（Compose 自绘壳，C5 重写）。
 * 验证结果通过本次请求的 verificationResultKey 返回给等待线程；旧 Toolbar / Binding 移除。
 */
class VerificationCodeDialog() : DialogFragment() {

    constructor(
        imageUrl: String,
        sourceOrigin: String? = null,
        sourceName: String? = null,
        sourceType: Int,
        verificationResultKey: String? = null,
    ) : this() {
        arguments = Bundle().apply {
            putString("imageUrl", imageUrl)
            putString("sourceOrigin", sourceOrigin)
            putString("sourceName", sourceName)
            putInt("sourceType", sourceType)
            putString("verificationResultKey", verificationResultKey)
        }
    }

    val viewModel by viewModels<VerificationCodeViewModel>()

    private var sourceOrigin: String? = null
    private val verificationResultKey: String?
        get() = arguments?.getString("verificationResultKey")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val arguments = arguments ?: return ComposeView(requireContext())
        viewModel.initData(arguments)
        sourceOrigin = arguments.getString("sourceOrigin")
        val imageUrl = arguments.getString("imageUrl").orEmpty()
        return ComposeView(requireContext()).apply {
            setContent {
                val context = LocalContext.current
                var bitmap by remember(imageUrl) { mutableStateOf<Bitmap?>(null) }
                var failed by remember(imageUrl) { mutableStateOf(false) }
                var code by remember { mutableStateOf("") }
                var confirmDelete by remember { mutableStateOf(false) }

                if (imageUrl.isNotBlank()) {
                    DisposableEffect(imageUrl, sourceOrigin) {
                        ImageProvider.remove(imageUrl)
                        val target = object : CustomTarget<Bitmap>() {
                            override fun onResourceReady(
                                resource: Bitmap,
                                transition: Transition<in Bitmap>?
                            ) {
                                val copy = resource.copy(resource.config ?: Bitmap.Config.ARGB_8888, true)
                                bitmap = copy
                                failed = false
                                ImageProvider.put(imageUrl, copy) // 传给 PhotoDialog
                            }

                            override fun onLoadCleared(placeholder: Drawable?) {
                                bitmap = null
                            }

                            override fun onLoadFailed(errorDrawable: Drawable?) {
                                failed = true
                            }
                        }
                        val request = ImageLoader.loadBitmap(context, imageUrl).apply {
                            sourceOrigin?.let {
                                apply(RequestOptions().set(OkHttpModelLoader.sourceOriginOption, it))
                            }
                        }
                        request.error(R.drawable.image_loading_error)
                            .diskCacheStrategy(DiskCacheStrategy.NONE)
                            .skipMemoryCache(true)
                            .into(target)
                        onDispose { Glide.with(context).clear(target) }
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            arguments.getString("sourceName").orEmpty().ifBlank { "验证码" },
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        InkButton(
                            "禁用来源",
                            { viewModel.disableSource { dismiss() } },
                            variant = InkButtonVariant.GHOST,
                        )
                        Spacer(Modifier.width(4.dp))
                        InkButton(
                            "删除来源",
                            { confirmDelete = true },
                            variant = InkButtonVariant.GHOST,
                        )
                    }

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                            .background(ComponentTokens.bgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        val current = bitmap
                        when {
                            current != null -> Image(
                                bitmap = current.asImageBitmap(),
                                contentDescription = "验证码图片",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        showDialogFragment(PhotoDialog(imageUrl, sourceOrigin))
                                    },
                            )

                            failed -> BasicText(
                                "图片加载失败，可长按重试",
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 13.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )

                            else -> BasicText(
                                "验证码加载中…",
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 13.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                    }

                    BasicTextField(
                        value = code,
                        onValueChange = { code = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ComponentTokens.bgSurface)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (confirmDelete) {
                            InkButton(
                                "取消",
                                { confirmDelete = false },
                                variant = InkButtonVariant.GHOST,
                            )
                            Spacer(Modifier.width(8.dp))
                            InkButton(
                                "确认删除",
                                { viewModel.deleteSource { dismiss() } },
                                variant = InkButtonVariant.PRIMARY,
                            )
                        } else {
                            InkButton(
                                "确定",
                                {
                                    SourceVerificationHelp.setResult(verificationResultKey, code)
                                    dismiss()
                                },
                                variant = InkButtonVariant.PRIMARY,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        SourceVerificationHelp.checkResult(verificationResultKey)
        super.onDestroy()
        activity?.finish()
    }
}
