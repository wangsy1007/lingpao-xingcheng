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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: TripViewModel, onBack: () -> Unit, onBleKey: () -> Unit) {
    val savedUrl by vm.baseUrl.collectAsState()
    val tokenSaved by vm.tokenSaved.collectAsState()
    var urlDraft by remember(savedUrl) { mutableStateOf(savedUrl) }
    var tokenDraft by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Lime,
        focusedLabelColor = Lime,
        cursorColor = Lime,
        focusedTextColor = Ink,
        unfocusedTextColor = Ink,
    )

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text("Home Assistant") },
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
                "应用直接读取你 NAS 上的 Home Assistant。长期访问令牌只保存在这台手机的加密存储里。",
                color = Muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Home Assistant 地址") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = fieldColors,
            )
            Spacer(Modifier.height(8.dp))
            Text("默认 ${BuildConfig.DEFAULT_BASE_URL}，不要在末尾加 /api。", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("长期访问令牌") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fieldColors,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (tokenSaved) "令牌已保存在本机。留空表示不修改。" else "还没有保存令牌。",
                color = Muted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    try {
                        vm.saveSettings(urlDraft, tokenDraft)
                        tokenDraft = ""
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
                                vm.saveSettings(urlDraft, tokenDraft)
                                if (!vm.tokenSaved.value) {
                                    "请先填写长期访问令牌。"
                                } else {
                                    TripRepository(context).checkConnection()
                                }
                            } catch (error: Exception) {
                                error.message ?: "测试失败"
                            }
                        }
                        if (vm.tokenSaved.value) tokenDraft = ""
                        message = result
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "测试中" else "测试连接") }
            if (tokenSaved) {
                TextButton(
                    onClick = {
                        vm.clearToken()
                        tokenDraft = ""
                        message = "已清除本机令牌"
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("清除令牌") }
            }
            message?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Ink)
            }
            Spacer(Modifier.height(24.dp))
            Text("车辆", color = Ink, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "蓝牙数字钥匙仅限车主本人车辆。公开握手协议未齐备前，解闭锁显示为暂不可用。",
                color = Muted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onBleKey, modifier = Modifier.fillMaxWidth()) {
                Text("蓝牙数字钥匙")
            }
        }
    }
}
