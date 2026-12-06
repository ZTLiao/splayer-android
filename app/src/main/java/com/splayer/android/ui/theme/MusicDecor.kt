package com.splayer.android.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.splayer.android.util.TvUtil
import com.splayer.android.util.tvFocusable
import kotlin.math.abs
import kotlin.math.sin

/**
 * TV 焦点描边。用主题紫的 3dp 描边告诉遥控器用户"现在选中了这里"。
 * 抽成共享函数，让 musicPress / MusicIconButton 与 TvUtil.tvFocusable 视觉一致。
 */
private fun Modifier.tvFocusRing(focused: Boolean): Modifier =
    if (focused) {
        // 用 border + background 而不是 drawBehind/drawWithContent：
        // Material3 IconButton 内部会 clip 并绘制自己的 background，
        // 自定义 draw 阶段的内容会被盖掉；border/background 走标准绘制链，焦点可见。
        this
            .background(Color(0xFF7C4DFF).copy(alpha = 0.22f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .border(2.5.dp, Color(0xFF7C4DFF), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
    } else this

/**
 * 音乐化视觉装饰组件库。
 *
 * 音乐人视角：界面应当像一张唱片的内页 —— 有沟槽、有波形、有唱针的温度，
 * 而不是一块块平坦的 Material 卡片。这里的组件都保持"克制"：
 * 透明度低、不抢夺内容焦点，只在细节处透露音乐的身份。
 */

/**
 * 带弹性按压反馈的点击修饰：按下轻微缩放 + 主题色涟漪，让每次触碰都有"回弹"的手感。
 *
 * TV 适配：所有走 musicPress 的控件（歌曲行、卡片、快捷入口等）自动获得遥控器焦点，
 * 聚焦时显示主题紫描边并轻微放大，无需每个屏幕单独加 tvFocusable。
 */
@Composable
fun Modifier.musicPress(
    onClick: () -> Unit,
    enabled: Boolean = true,
    pressScale: Float = 0.965f
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if ((pressed || (isTv && focused)) && enabled) {
            if (isTv && focused && !pressed) 1.02f else pressScale
        } else 1f,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessHigh
        ),
        label = "music-press-scale"
    )
    var result = this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(
            interactionSource = interaction,
            indication = androidx.compose.material3.ripple(
                bounded = true,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            ),
            enabled = enabled,
            onClick = onClick
        )
    if (isTv && enabled) {
        // onFocusChanged 必须在 focusable 之前，否则观察不到焦点变化。
        result = result
            .onFocusChanged { focused = it.isFocused }
            .focusable(true)
            .tvFocusRing(focused)
    }
    return result
}

/**
 * 带弹性按压反馈的图标按钮。
 * 注意：IconButton 自带 onClick，不能再叠加 musicPress（会产生两层 clickable、
 * 双份涟漪与按钮缩放错位）。这里让 IconButton 独占点击，只把缩放动画通过
 * 同一个 interactionSource 施加到图标上，保留回弹手感又只有一层点击。
 */
@Composable
fun MusicIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if ((pressed || (isTv && focused)) && enabled) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessHigh
        ),
        label = "music-icon-press"
    )
    var btnModifier = modifier
    if (isTv && enabled) {
        btnModifier = btnModifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(true)
            .tvFocusRing(focused)
    }
    IconButton(
        onClick = onClick,
        modifier = btnModifier,
        enabled = enabled,
        interactionSource = interaction
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        })
    }
}

/**
 * 黑胶沟槽纹理：右上方一圈低透明度同心圆，像唱片露出一角的沟槽。
 * 铺在页面/卡片底层，增加材质感而不干扰内容。
 */
@Composable
fun VinylGrooves(
    modifier: Modifier = Modifier,
    alpha: Float = 0.045f,
    rings: Int = 16,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Canvas(modifier) {
        val cx = size.width * 0.86f
        val cy = size.height * 0.14f
        val maxR = maxOf(size.width, size.height) * 1.15f
        for (i in 1..rings) {
            drawCircle(
                color = color.copy(alpha = alpha * (1f - i.toFloat() / rings * 0.4f)),
                radius = maxR * i / rings,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }
        // 中心标签盘
        drawCircle(
            color = color.copy(alpha = alpha * 1.6f),
            radius = maxR * 0.09f,
            center = Offset(cx, cy)
        )
    }
}

/** 波形分隔线：一节确定性波形，作为区块之间的"过门"。 */
@Composable
fun WaveDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    alpha: Float = 0.28f,
    seed: Int = 7
) {
    val c = color.copy(alpha = alpha)
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val bars = 56
        val slot = size.width / bars
        for (i in 0 until bars) {
            val t = i / bars.toFloat()
            val envelope = 0.35f + 0.65f * sin(t * kotlin.math.PI).toFloat()
            val v = (0.22f + 0.78f * abs(sin(i * 1.31f + seed))) * envelope
            val h = size.height * v
            drawRoundRect(
                color = c,
                topLeft = Offset(i * slot + slot * 0.22f, (size.height - h) / 2f),
                size = Size(slot * 0.56f, h),
                cornerRadius = CornerRadius(slot * 0.28f)
            )
        }
    }
}

/** 迷你波形徽标：一小组跳动的柱子，放在标题旁暗示"正在发声"。 */
@Composable
fun SoundBadge(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    active: Boolean = false
) {
    val c = color.copy(alpha = if (active) 0.95f else 0.5f)
    Canvas(modifier.size(20.dp, 16.dp)) {
        val bars = 4
        val w = size.width / (bars * 2f - 1f)
        val heights = if (active) floatArrayOf(0.5f, 1f, 0.7f, 0.9f) else floatArrayOf(0.35f, 0.7f, 0.5f, 0.8f)
        for (i in 0 until bars) {
            val h = size.height * heights[i]
            drawRoundRect(
                color = c,
                topLeft = Offset(i * w * 2f, (size.height - h) / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f)
            )
        }
    }
}

/**
 * 音乐化空态：唱片圆盘 + 图标 + 标题 + 说明 + 行动按钮。
 * 替代生硬的裸文字，让"这里还没有内容"也保持音乐的情绪与明确的下一步。
 */
@Composable
fun MusicEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val copper = MaterialTheme.colorScheme.tertiary
    val onSurface = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(104.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawCircle(color = primary.copy(alpha = 0.07f), radius = size.minDimension / 2f)
                for (i in 1..4) {
                    drawCircle(
                        color = copper.copy(alpha = 0.16f),
                        radius = size.minDimension * (0.20f + i * 0.075f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
                drawCircle(color = primary.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = Offset(cx, cy))
            }
            Icon(icon, null, tint = primary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = onSurface,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction, modifier = Modifier.tvFocusable()) { Text(actionLabel) }
        }
    }
}

/**
 * TV 适配版 IconButton，签名与 Material3 的 IconButton 保持一致。
 *
 * 各页面只需把 import 从 `androidx.compose.material3.IconButton`
 * 改为 `com.splayer.android.ui.theme.IconButton`，页面代码无需改动，
 * 所有图标按钮即可在 TV 上获得遥控器焦点、紫色描边与聚焦放大。
 * 手机端行为完全不变。
 */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: androidx.compose.material3.IconButtonColors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isTv && enabled && focused) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessHigh
        ),
        label = "tv-icon-focus-scale"
    )
    var btnModifier = modifier
    if (isTv && enabled) {
        btnModifier = btnModifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(true)
            .tvFocusRing(focused)
    }
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = btnModifier.graphicsLayer { scaleX = scale; scaleY = scale },
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        content = content
    )
}

/**
 * TV 适配版 TextButton，签名与 Material3 的 TextButton 保持一致。
 * 对话框与页面里的文字按钮（关闭、取消、确认等）在 TV 上同样需要
 * 明显的焦点反馈；各页面只需替换 import，调用代码不用改。
 */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.material3.ButtonDefaults.TextButtonContentPadding,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember { TvUtil.isTv(context) }
    var focused by remember { mutableStateOf(false) }
    var btnModifier = modifier
    if (isTv && enabled) {
        btnModifier = btnModifier
            .onFocusChanged { focused = it.isFocused }
            .focusable(true)
            .tvFocusRing(focused)
    }
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = btnModifier,
        enabled = enabled,
        contentPadding = contentPadding,
        content = content
    )
}
