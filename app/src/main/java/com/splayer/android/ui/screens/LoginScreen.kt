package com.splayer.android.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 登录页：仅保留 Cookie 导入。
 *
 * 扫码登录与手机号登录受网易云原生层风控限制（验证页要求官方 App 的 MNB 桥接），
 * 第三方客户端无法可靠完成，因此移除这两条不稳定的路径，只保留可用的 Cookie 导入。
 */
@Composable
fun LoginScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var cookie by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            BackButton(onBack)
        }
        Text(
            "账号登录",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
        )
        Text(
            "导入网易云 Cookie 以同步歌单与收藏",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = cookie,
            onValueChange = {
                cookie = it
                message = null
            },
            label = { Text("Cookie") },
            placeholder = { Text("MUSIC_U=…") },
            minLines = 4,
            maxLines = 8,
            enabled = !importing,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                importing = true
                message = null
                val valid = runCatching { container.cookies.setCookieString(cookie) }.isSuccess
                if (!valid) {
                    message = "Cookie 格式不正确，请检查后重试"
                    importing = false
                    return@Button
                }
                scope.launch {
                    runCatching { container.account.refresh() }
                    delay(800)
                    if (container.account.state.value.loggedIn) {
                        onSuccess()
                    } else {
                        message = "Cookie 无效或已过期，请重新获取"
                        importing = false
                    }
                }
            },
            enabled = cookie.isNotBlank() && !importing,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        ) {
            Text(if (importing) "正在验证…" else "导入并登录")
        }

        TextButton(onClick = { showHelp = !showHelp }) {
            Text(if (showHelp) "收起获取说明" else "如何获取 Cookie？")
        }
        if (showHelp) {
            Text(
                "1. 电脑浏览器登录 music.163.com\n" +
                    "2. 按 F12 打开开发者工具，切到 Network（网络）\n" +
                    "3. 刷新页面，点一个 music.163.com 请求\n" +
                    "4. 在 Headers 里找到 Cookie 请求头，复制包含 MUSIC_U= 的整行值\n" +
                    "5. 粘贴到上方输入框\n\n" +
                    "安全提示：Cookie 等同于登录凭证，请勿分享给他人。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
            )
        }

        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}
