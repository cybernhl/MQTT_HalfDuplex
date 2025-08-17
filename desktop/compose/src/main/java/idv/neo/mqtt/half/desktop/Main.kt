package idv.neo.mqtt.half.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import idv.neo.mqtt.half.duplex.ui.App
import idv.neo.protocol.communication.MqttConfig

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "MQTT_Client",
    ) {
        App(getPlatformMqttConfig())
    }
}

fun getPlatformMqttConfig(): MqttConfig {
    return MqttConfig(
        host = "a4773b5e72ae4f9fa90ae9b8fe8cf34e.s1.eu.hivemq.cloud",
        port = 8883,
        username = "SDK_DEMO_TH_2",
        password = "m7W\$4530@uVy".toByteArray(),
        clientIdPrefix = "jvm-kmp-client",
        useSsl = true
    )
}