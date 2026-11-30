package app.lingpao.xingcheng.ble

/**
 * Manual BLE lock/unlock entry point.
 * Returns an honest Chinese failure until a public wire protocol exists.
 */
object BleKeyController {
    sealed class Outcome {
        data class Unavailable(val message: String) : Outcome()
    }

    fun unlock(): Outcome = unavailable("解锁")

    fun lock(): Outcome = unavailable("上锁")

    private fun unavailable(action: String): Outcome = Outcome.Unavailable(
        "无法$action：${BleProtocolGap.TITLE}。${BleProtocolGap.SUMMARY}",
    )
}
