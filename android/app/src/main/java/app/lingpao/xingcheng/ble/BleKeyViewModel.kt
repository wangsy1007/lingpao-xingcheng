package app.lingpao.xingcheng.ble

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BleKeyUiState(
    val step: Int = 0,
    val ownerConfirmed: Boolean = false,
    val carSettingConfirmed: Boolean = false,
    val riskConfirmed: Boolean = false,
    val wizardFinished: Boolean = false,
    val nearFieldEnabled: Boolean = false,
    val bluetoothOn: Boolean = false,
    val missingPermissions: List<String> = emptyList(),
    val batteryExempt: Boolean = true,
    val actionMessage: String? = null,
    val handshakeAvailable: Boolean = false,
)

class BleKeyViewModel(app: Application) : AndroidViewModel(app) {
    private val store = BleKeyStore(app)
    private val _state = MutableStateFlow(BleKeyUiState())
    val state: StateFlow<BleKeyUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val ctx = getApplication<Application>()
        val missing = BlePermissions.missing(ctx)
        val wizard = store.wizardFinished()
        _state.update {
            it.copy(
                ownerConfirmed = store.ownerConfirmed(),
                carSettingConfirmed = store.carSettingConfirmed(),
                riskConfirmed = store.riskConfirmed(),
                wizardFinished = wizard,
                nearFieldEnabled = store.nearFieldEnabled(),
                bluetoothOn = BlePermissions.bluetoothEnabled(ctx),
                missingPermissions = missing,
                batteryExempt = BlePermissions.ignoringBatteryOptimizations(ctx),
                step = if (wizard) WIZARD_DONE else it.step.coerceIn(0, WIZARD_DONE - 1),
                handshakeAvailable = false,
            )
        }
    }

    fun setStep(step: Int) {
        _state.update { it.copy(step = step.coerceIn(0, WIZARD_DONE)) }
    }

    fun setOwnerConfirmed(value: Boolean) {
        store.setOwnerConfirmed(value)
        _state.update { it.copy(ownerConfirmed = value) }
    }

    fun setCarSettingConfirmed(value: Boolean) {
        store.setCarSettingConfirmed(value)
        _state.update { it.copy(carSettingConfirmed = value) }
    }

    fun setRiskConfirmed(value: Boolean) {
        store.setRiskConfirmed(value)
        _state.update { it.copy(riskConfirmed = value) }
    }

    fun finishWizard() {
        val s = _state.value
        if (!s.ownerConfirmed || !s.carSettingConfirmed || !s.riskConfirmed) {
            _state.update { it.copy(actionMessage = "请先完成车主确认、车机设置确认与风险确认。") }
            return
        }
        if (s.missingPermissions.isNotEmpty()) {
            _state.update { it.copy(actionMessage = "请先授予所需权限。") }
            return
        }
        store.setWizardFinished(true)
        _state.update {
            it.copy(
                wizardFinished = true,
                step = WIZARD_DONE,
                actionMessage = "设置已保存。蓝牙握手协议尚未公开，解闭锁仍暂不可用。",
            )
        }
    }

    fun setNearFieldEnabled(enabled: Boolean) {
        if (enabled) {
            if (!_state.value.wizardFinished) {
                _state.update { it.copy(actionMessage = "请先完成数字钥匙设置向导。") }
                return
            }
            if (_state.value.missingPermissions.isNotEmpty()) {
                _state.update { it.copy(actionMessage = "近场解锁需要蓝牙与通知权限。") }
                return
            }
            // Opt-in is remembered, but the service only shows an honest unavailable notice.
            store.setNearFieldEnabled(true)
            NearFieldUnlockService.start(getApplication())
            _state.update {
                it.copy(
                    nearFieldEnabled = true,
                    actionMessage = "近场已开启前台提示，但不会实际解闭锁：${BleProtocolGap.TITLE}。",
                )
            }
        } else {
            store.setNearFieldEnabled(false)
            NearFieldUnlockService.stop(getApplication())
            _state.update { it.copy(nearFieldEnabled = false, actionMessage = "近场解锁已关闭。") }
        }
    }

    fun unlock() {
        val result = BleKeyController.unlock() as BleKeyController.Outcome.Unavailable
        _state.update { it.copy(actionMessage = result.message) }
    }

    fun lock() {
        val result = BleKeyController.lock() as BleKeyController.Outcome.Unavailable
        _state.update { it.copy(actionMessage = result.message) }
    }

    fun clearMessage() {
        _state.update { it.copy(actionMessage = null) }
    }

    fun reopenWizard() {
        store.setWizardFinished(false)
        _state.update { it.copy(wizardFinished = false, step = 0, actionMessage = null) }
    }

    companion object {
        const val WIZARD_DONE = 5
    }
}
