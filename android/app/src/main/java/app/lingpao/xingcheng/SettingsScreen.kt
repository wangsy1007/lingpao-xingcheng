package app.lingpao.xingcheng

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TripViewModel, onBack: () -> Unit) {
    val saved by vm.baseUrl.collectAsState()
    var draft by remember(saved) { mutableStateOf(saved) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text("后端地址") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Lime)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, titleContentColor = Ink),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                "手机只访问这个后端。Home Assistant 的长期访问令牌留在服务器上，不要写进手机。",
                color = Muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("服务根地址") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Lime,
                    focusedLabelColor = Lime,
                    cursorColor = Lime,
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Text("例如 ${BuildConfig.DEFAULT_BASE_URL}，不要在末尾加 /api。", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    try {
                        vm.saveBaseUrl(draft)
                        message = "已保存"
                    } catch (error: ApiException) {
                        message = error.message
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存") }
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = {
                    busy = true
                    message = "正在测试…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            try {
                                vm.saveBaseUrl(draft)
                                TripRepository(context).checkConnection()
                            } catch (error: Exception) {
                                error.message ?: "测试失败"
                            }
                        }
                        message = result
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "测试中" else "测试连接") }
            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Ink)
            }
        }
    }
}
