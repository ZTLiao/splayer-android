package com.splayer.android.ui.screens

import android.widget.Toast
import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.api.commentNew
import com.splayer.android.data.model.Comment
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommentsScreen(
    container: AppContainer,
    type: String,
    id: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val account by container.account.state.collectAsState()

    fun load() {
        loading = true
        scope.launch {
            runCatching { container.api.commentNew(id, typeToInt(type), pageSize = 50, sortType = 1) }
                .onSuccess { comments = it; error = null }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(type, id) { load() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("评论区", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${comments.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { load() }
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                if (comments.isEmpty()) item { EmptyPane("还没有评论，来抢沙发吧") }
                items(comments) { comment -> CommentRow(comment) {
                    scope.launch {
                        val liked = !comment.liked
                        container.api.likeComment(typeToInt(type), comment.id, liked)
                        comments = comments.map { if (it.id == comment.id) it.copy(liked = liked, likedCount = it.likedCount + if (liked) 1 else -1) else it }
                    }
                } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (account.loggedIn) "说点什么…" else "登录后参与评论") },
                enabled = account.loggedIn,
                maxLines = 3
            )
            IconButton(enabled = account.loggedIn && input.isNotBlank() && !sending, onClick = {
                val text = input.trim()
                sending = true
                scope.launch {
                    val ok = container.api.sendComment(typeToInt(type), id, text)
                    sending = false
                    if (ok) {
                        input = ""
                        Toast.makeText(context, "评论已发送", Toast.LENGTH_SHORT).show()
                        load()
                    } else Toast.makeText(context, "发送失败，请检查登录状态", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.AutoMirrored.Filled.Send, "发送") }
        }
    }
}

private fun typeToInt(type: String): Int = when (type) {
    "mv" -> 1
    "playlist" -> 2
    "album" -> 3
    else -> 0
}

@Composable
private fun CommentRow(comment: Comment, onLike: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Cover(comment.avatarUrl, Modifier.size(40.dp), 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(comment.nickname.ifBlank { "匿名用户" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                comment.repliedNickname?.let {
                    Text(" 回复 $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(comment.content, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (comment.time > 0) SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(comment.time)) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onLike, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (comment.liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "点赞", modifier = Modifier.size(16.dp)
                    )
                }
                Text("${comment.likedCount}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}