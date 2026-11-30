package app.lingpao.xingcheng.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lingpao.xingcheng.ble.BleKeyViewModel
import app.lingpao.xingcheng.ble.BlePermissions
import app.lingpao.xingcheng.ble.BleProtocolGap

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleKeyScreen(
    onBack: () -> Unit,
    viewModel: BleKeyViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context as? Activity

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refresh()
    }
    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refresh()
    }

    LaunchedEffect(Unit) { viewModel.refresh() }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        viewModel.clearMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("蓝牙数字钥匙") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusBanner(available = state.handshakeAvailable)

            when {
                !state.wizardFinished -> WizardSteps(
                    step = state.step,
                    ownerConfirmed = state.ownerConfirmed,
                    carSettingConfirmed = state.carSettingConfirmed,
                    riskConfirmed = state.riskConfirmed,
                    bluetoothOn = state.bluetoothOn,
                    missingPermissions = state.missingPermissions,
                    batteryExempt = state.batteryExempt,
                    onStep = viewModel::setStep,
                    onOwner = viewModel::setOwnerConfirmed,
                    onCar = viewModel::setCarSettingConfirmed,
                    onRisk = viewModel::setRiskConfirmed,
                    onRequestPermissions = {
                        permissionLauncher.launch(BlePermissions.required())
                    },
                    onOpenBluetooth = {
                        context.startActivity(BlePermissions.openBluetoothSettings())
                    },
                    onOpenAppSettings = {
                        context.startActivity(BlePermissions.openAppSettings(context))
                    },
                    onBattery = {
                        if (activity != null) {
                            batteryLauncher.launch(BlePermissions.openBatterySettings(context))
                        }
                    },
                    onFinish = viewModel::finishWizard,
                )
                else -> KeyPanel(
                    nearFieldEnabled = state.nearFieldEnabled,
                    bluetoothOn = state.bluetoothOn,
                    missingPermissions = state.missingPermissions,
                    batteryExempt = state.batteryExempt,
                    onNearField = viewModel::setNearFieldEnabled,
                    onUnlock = viewModel::unlock,
                    onLock = viewModel::lock,
                    onRequestPermissions = {
                        permissionLauncher.launch(BlePermissions.required())
                    },
                    onOpenBluetooth = {
                        context.startActivity(BlePermissions.openBluetoothSettings())
                    },
                    onBattery = {
                        if (activity != null) {
                            batteryLauncher.launch(BlePermissions.openBatterySettings(context))
                        }
                    },
                    onRedoWizard = viewModel::reopenWizard,
                )
            }

            ProtocolGapCard()
        }
    }
}

@Composable
private fun StatusBanner(available: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (available) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (available) "蓝牙数字钥匙可用" else BleProtocolGap.TITLE,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = BleProtocolGap.SUMMARY,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun WizardSteps(
    step: Int,
    ownerConfirmed: Boolean,
    carSettingConfirmed: Boolean,
    riskConfirmed: Boolean,
    bluetoothOn: Boolean,
    missingPermissions: List<String>,
    batteryExempt: Boolean,
    onStep: (Int) -> Unit,
    onOwner: (Boolean) -> Unit,
    onCar: (Boolean) -> Unit,
    onRisk: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBattery: () -> Unit,
    onFinish: () -> Unit,
) {
    Text("设置向导（${step + 1}/5）", style = MaterialTheme.typography.titleMedium)

    when (step) {
        0 -> {
            Text("仅限车主本人车辆。请确认你是当前车辆所有人/授权车主，且不会为他人车辆配置钥匙。")
            CheckRow("我确认仅配置本人车辆", ownerConfirmed, onOwner)
        }
        1 -> {
            Text(BleProtocolGap.PUBLIC_SETUP)
            CheckRow("我已在车机打开「允许App蓝牙解闭锁」", carSettingConfirmed, onCar)
        }
        2 -> {
            Text("本功能需要蓝牙扫描/连接权限；Android 12 以下还需要定位权限用于扫描。近场前台服务需要通知权限。")
            if (missingPermissions.isEmpty()) {
                Text("所需权限已授予。", color = MaterialTheme.colorScheme.primary)
            } else {
                missingPermissions.forEach {
                    Text("缺少：${BlePermissions.chineseName(it)}")
                }
                Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("申请权限")
                }
                OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("打开系统应用设置")
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(if (bluetoothOn) "系统蓝牙已开启" else "系统蓝牙未开启")
            if (!bluetoothOn) {
                Button(onClick = onOpenBluetooth, modifier = Modifier.fillMaxWidth()) {
                    Text("打开蓝牙设置")
                }
            }
        }
        3 -> {
            Text(
                "近场解锁若将来可用，需要在后台保持监听。建议关闭对本应用的电池优化限制。" +
                    "当前握手协议尚未公开，即使豁免也不会实际解闭锁。",
            )
            Text(if (batteryExempt) "已忽略电池优化（或系统不要求）" else "仍受电池优化限制")
            if (!batteryExempt) {
                Button(onClick = onBattery, modifier = Modifier.fillMaxWidth()) {
                    Text("请求忽略电池优化")
                }
            }
        }
        else -> {
            Text(
                "风险说明：未经验证的第三方蓝牙钥匙实现可能造成无法开锁、误操作或安全风险。" +
                    "本应用在公开协议补齐前不会发送解闭锁指令，也不会复制未授权的第三方实现。",
            )
            CheckRow("我已了解，并接受当前仅可完成准备流程", riskConfirmed, onRisk)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (step > 0) {
            OutlinedButton(onClick = { onStep(step - 1) }, modifier = Modifier.weight(1f)) {
                Text("上一步")
            }
        }
        if (step < 4) {
            Button(
                onClick = { onStep(step + 1) },
                enabled = when (step) {
                    0 -> ownerConfirmed
                    1 -> carSettingConfirmed
                    else -> true
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("下一步")
            }
        } else {
            Button(
                onClick = onFinish,
                enabled = ownerConfirmed && carSettingConfirmed && riskConfirmed,
                modifier = Modifier.weight(1f),
            ) {
                Text("完成设置")
            }
        }
    }
}

@Composable
private fun KeyPanel(
    nearFieldEnabled: Boolean,
    bluetoothOn: Boolean,
    missingPermissions: List<String>,
    batteryExempt: Boolean,
    onNearField: (Boolean) -> Unit,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onBattery: () -> Unit,
    onRedoWizard: () -> Unit,
) {
    Text("手动解闭锁", style = MaterialTheme.typography.titleMedium)
    Text("按钮会返回「暂不可用」，不会假装成功。")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(onClick = onUnlock, modifier = Modifier.weight(1f)) { Text("解锁") }
        OutlinedButton(onClick = onLock, modifier = Modifier.weight(1f)) { Text("上锁") }
    }

    HorizontalDivider()

    Text("近场自动解锁", style = MaterialTheme.typography.titleMedium)
    Text("默认关闭。开启后仅显示前台提示，不会扫描或解闭锁。")
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("近场解锁（默认关）")
        Switch(checked = nearFieldEnabled, onCheckedChange = onNearField)
    }

    if (missingPermissions.isNotEmpty()) {
        Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
            Text("补齐权限")
        }
    }
    if (!bluetoothOn) {
        Button(onClick = onOpenBluetooth, modifier = Modifier.fillMaxWidth()) {
            Text("打开蓝牙设置")
        }
    }
    if (!batteryExempt) {
        OutlinedButton(onClick = onBattery, modifier = Modifier.fillMaxWidth()) {
            Text("忽略电池优化")
        }
    }

    OutlinedButton(onClick = onRedoWizard, modifier = Modifier.fillMaxWidth()) {
        Text("重新查看设置向导")
    }
}

@Composable
private fun ProtocolGapCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("缺失的公开协议要点", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            BleProtocolGap.MISSING.forEachIndexed { index, item ->
                Text("${index + 1}. $item", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Text(label, modifier = Modifier.padding(start = 4.dp))
    }
}
