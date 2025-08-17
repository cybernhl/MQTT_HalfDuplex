package idv.neo.mqtt.half.duplex.ui

import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.material3.*
import androidx.compose.runtime.*
import idv.neo.mqtt.half.duplex.theme.MQTTHalfDuplexTheme
import idv.neo.protocol.communication.MqttConfig

@Suppress("StateFlowValueCalledInComposition")
@Preview
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(mqttConfig: MqttConfig) {

    val mainViewModel = remember {
        MainViewModel()
    }

    // 當 mqttConfig 變化時，通知 ViewModel
    LaunchedEffect(mqttConfig) {
        mainViewModel.setMqttConfig(mqttConfig)
    }

    LaunchedEffect(mqttConfig) {
        mainViewModel.setMqttConfig(mqttConfig)
    }

   MQTTHalfDuplexTheme {//  MaterialTheme {
        PageMain(viewModel = mainViewModel)
    }


    DisposableEffect(Unit) {
        onDispose {
            // mqttManager.cleanup() // 如果您的 MqttManager 需要清理 CoroutineScope
            // 考慮到 App 的生命週期，更常見的是在 ViewModel onCleared 中處理
            // 或者如果 MqttManager 是單例，則在應用程式退出時
        }
    }
}

