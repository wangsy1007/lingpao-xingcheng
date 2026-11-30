package app.lingpao.xingcheng.ble

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * On-device preferences for the Bluetooth digital-key UI.
 * No protocol secrets are stored yet: the public documentation does not describe
 * the Leapmotor BLE handshake, so this app does not invent or fetch key material.
 */
class BleKeyStore(context: Context) {
    private val prefs = open(context.applicationContext)
    private val lock = Any()

    fun ownerConfirmed(): Boolean = synchronized(lock) { prefs.getBoolean(KEY_OWNER, false) }

    fun setOwnerConfirmed(value: Boolean) = putBoolean(KEY_OWNER, value)

    fun carSettingConfirmed(): Boolean = synchronized(lock) { prefs.getBoolean(KEY_CAR, false) }

    fun setCarSettingConfirmed(value: Boolean) = putBoolean(KEY_CAR, value)

    fun riskConfirmed(): Boolean = synchronized(lock) { prefs.getBoolean(KEY_RISK, false) }

    fun setRiskConfirmed(value: Boolean) = putBoolean(KEY_RISK, value)

    fun nearFieldEnabled(): Boolean = synchronized(lock) { prefs.getBoolean(KEY_NEAR, false) }

    fun setNearFieldEnabled(value: Boolean) = putBoolean(KEY_NEAR, value)

    fun wizardFinished(): Boolean = synchronized(lock) { prefs.getBoolean(KEY_WIZARD, false) }

    fun setWizardFinished(value: Boolean) = putBoolean(KEY_WIZARD, value)

    fun clearKeyMaterial() {
        // Reserved for future key blobs. Nothing to clear while the handshake is unavailable.
        synchronized(lock) {
            prefs.edit()
                .remove(KEY_NEAR)
                .putBoolean(KEY_WIZARD, false)
                .commit()
        }
    }

    private fun putBoolean(key: String, value: Boolean) {
        synchronized(lock) { prefs.edit().putBoolean(key, value).commit() }
    }

    companion object {
        private const val KEY_OWNER = "owner_only"
        private const val KEY_CAR = "car_ble_setting"
        private const val KEY_RISK = "risk_ack"
        private const val KEY_NEAR = "near_field"
        private const val KEY_WIZARD = "wizard_done"

        private fun open(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    "lingpao_ble",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (_: Exception) {
                context.getSharedPreferences("lingpao_ble_private", Context.MODE_PRIVATE)
            }
        }
    }
}
