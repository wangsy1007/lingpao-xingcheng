package app.lingpao.xingcheng.ble

/**
 * Public sources describe how to turn the car setting on and use the official app.
 * They do not publish the wire-level Bluetooth digital-key handshake. Without that,
 * this app must not claim lock or unlock succeeded.
 */
object BleProtocolGap {
    const val TITLE = "蓝牙数字钥匙暂不可用"

    const val SUMMARY =
        "公开资料只写了车机「允许App蓝牙解闭锁」和官方 App 的使用步骤，" +
            "没有公开可用的 GATT 服务 UUID、广播过滤规则、证书/密钥下发格式，以及解闭锁报文。" +
            "本应用不会编造握手，也不会假装已经解闭锁。"

    val MISSING = listOf(
        "车端数字钥匙的 BLE 广播身份（扫描过滤条件）",
        "GATT 服务与特征 UUID，以及读写/通知用法",
        "手机端密钥或证书如何从零跑中国区云端签发到本机",
        "挑战应答或会话认证的字节格式",
        "上锁 / 解锁命令帧与结果确认方式",
    )

    const val PUBLIC_SETUP =
        "车机：车辆控制 → 智能互联 → 打开「允许App蓝牙解闭锁」。" +
            "官方 App：爱车 → 车辆 → 数字钥匙 → 添加蓝牙钥匙。" +
            "手机与车机蓝牙打开后，官方说明的有效距离大约 10 米。"
}
