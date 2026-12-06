package com.splayer.android.util

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object TvUtil {
    /**
     * 仅 Debug 生效的 TV 回归开关：
     *   adb shell setprop debug.splayer.force_tv 1
     * 可以在普通手机/模拟器上强制走 TV 分支，验证遥控器焦点与描边逻辑。
     * Release 构建中该分支恒为 false，不会增加任何线上行为。
     */
    private val forceTvForTest: Boolean by lazy {
        if (!com.splayer.android.BuildConfig.DEBUG) false else runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val get = cls.getDeclaredMethod("get", String::class.java, String::class.java)
            get.isAccessible = true
            get.invoke(null, "debug.splayer.force_tv", "0") == "1"
        }.getOrDefault(false)
    }

    fun isTv(context: Context): Boolean {
        if (forceTvForTest) return true
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
        return context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION
    }

    /** TV 上卡片宽高按遥控器观看距离放大。 */
    fun cardSize(base: Int, context: Context): Int =
        if (isTv(context)) (base * 1.35f).toInt() else base
}

/**
 * TV 遥控器适配：让控件可获得焦点，并在聚焦时绘制明显的紫色描边。
 * 手机端保持原样，不影响触摸体验。
 */
@Composable
fun Modifier.tvFocusable(
    enabled: Boolean = true,
    requester: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {}
): Modifier = composed {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    var modifier = this
    if (isTv && enabled) {
        if (requester != null) modifier = modifier.focusRequester(requester)
        modifier = modifier
            .onFocusChanged { state ->
                focused = state.isFocused
                onFocus(state.isFocused)
            }
            .focusable(true)
            .drawWithContent {
                drawContent()
                if (focused) {
                    val stroke = 3.dp.toPx()
                    drawRect(
                        color = Color(0xFF7C4DFF),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, size.height),
                        style = Stroke(stroke)
                    )
                }
            }
    }
    modifier
}

/**
 * TV 适配版 clickable，签名与 foundation.clickable 的常用形式一致。
 *
 * 页面只需把 `import androidx.compose.foundation.clickable`
 * 改成 `import com.splayer.android.util.clickable`，调用代码不用动。
 * 手机端行为与原生 clickable 完全相同；TV 上额外获得遥控器焦点与紫色描边。
 */
@Composable
fun Modifier.clickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val context = LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    var result = this.foundationClickable(enabled = enabled, onClick = onClick)
    if (isTv && enabled) {
        result = result
            .onFocusChanged { focused = it.isFocused }
            .focusable(true)
            .drawWithContent {
                drawContent()
                if (focused) {
                    val stroke = 3.dp.toPx()
                    drawRect(
                        color = Color(0xFF7C4DFF),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, size.height),
                        style = Stroke(stroke)
                    )
                }
            }
    }
    result
}
