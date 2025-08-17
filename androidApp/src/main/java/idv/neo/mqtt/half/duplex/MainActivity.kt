package idv.neo.mqtt.half.duplex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import idv.neo.mqtt.half.duplex.ui.App
import idv.neo.protocol.communication.MqttConfig

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            App(getPlatformMqttConfig())
        }
    }
}

//FIXME use DI
fun getPlatformMqttConfig(): MqttConfig {
    return MqttConfig(
        host = "a4773b5e72ae4f9fa90ae9b8fe8cf34e.s1.eu.hivemq.cloud",
        port = 8883,
        username = "SDK_DEMO_TH_2",
        password = "m7W\$4530@uVy".toByteArray(),
        clientIdPrefix = "android-kmp-client",
        useSsl = true
    )
}

@Preview
@Composable
fun AppAndroidPreview() {
//    App(getPlatformMqttConfig())
}
