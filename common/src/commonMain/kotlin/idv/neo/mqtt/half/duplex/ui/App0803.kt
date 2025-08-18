package idv.neo.mqtt.half.duplex.ui
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.hivemq.client.mqtt.datatypes.MqttQos
import idv.neo.protocol.communication.MqttManager

@Suppress("StateFlowValueCalledInComposition")
@Composable
@Preview
fun  App0803 () {
    val mqttManager = remember { MqttManager() }
    val coroutineScope = rememberCoroutineScope()
    val isConnected by mqttManager.connectionState.collectAsState()
    var uiConnectionStatusText by remember { mutableStateOf("Disconnected") }

    val totalSentFormatted by mqttManager.totalBytesSentFormatted.collectAsState()
    val totalReceivedFormatted by mqttManager.totalBytesReceivedFormatted.collectAsState()

    var topicToSubscribe by remember { mutableStateOf("getDebugSubscribeTopic()") }
    var messageToSend by remember { mutableStateOf("") }
    val receivedMessages = remember { mutableStateListOf<String>() }

    LaunchedEffect(mqttManager) {
        uiConnectionStatusText = if (isConnected) "Connected" else "Disconnected"
        if (!isConnected) {
            // receivedMessages.clear() // 可选
        }
    }

    LaunchedEffect(isConnected, topicToSubscribe) { // isConnected 替换 connectionStatus
        if (isConnected && topicToSubscribe.isNotBlank()) {
            coroutineScope.launch {
                try {
                    receivedMessages.clear()
                    mqttManager.subscribe(topicToSubscribe, MqttQos.AT_LEAST_ONCE)
                        .collect { message ->
                            receivedMessages.add(0, "[${topicToSubscribe}]: $message")
                            if (receivedMessages.size > 100) {
                                if (receivedMessages.isNotEmpty()) {
                                    receivedMessages.removeAt(receivedMessages.size - 1)
                                }
                            }
                        }
                } catch (e: Exception) {
                    receivedMessages.add(0, "[ERROR SUBSCRIBING]: ${e.message}")
                }
            }
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("MQTT Client Example", style = MaterialTheme.typography.headlineSmall)

            Text(
                "Status: $uiConnectionStatusText", // 使用 UI 状态
                color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Text("Sent: $totalSentFormatted")
                Text("Received: $totalReceivedFormatted")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Button(onClick = {
                    coroutineScope.launch {
                        if (isConnected) { // 直接使用 isConnected (来自 collectAsState)
                            uiConnectionStatusText = "Disconnecting..."
                            mqttManager.disconnect()
                        } else {
                            uiConnectionStatusText = "Connecting..."
//                            val success = mqttManager.connect(getPlatformMqttConfig())
//                            if (!success) {
//                                // isConnected 仍为 false, uiConnectionStatusText 会在 LaunchedEffect 中更新为 "Disconnected"
//                                // 或者你可以立即设置一个更具体的失败消息，但要小心与 LaunchedEffect 的同步
//                                uiConnectionStatusText = "Failed to connect"
//                            }
                        }
                    }
                }) {
                    Text(if (isConnected) "Disconnect" else "Connect")
                }

                Button(onClick = {
                    mqttManager.resetTrafficStats()
                }) {
                    Text("Reset Traffic Stats")
                }
            }

            OutlinedTextField(
                value = topicToSubscribe,
                onValueChange = { topicToSubscribe = it },
                label = { Text("Topic to Subscribe/Publish") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isConnected // 直接使用 isConnected
            )

            OutlinedTextField(
                value = messageToSend,
                onValueChange = { messageToSend = it },
                label = { Text("Message to Send") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
//                    if (getDebugPublishTopic().isNotBlank() && messageToSend.isNotBlank() && isConnected) { // 直接使用 isConnected
//                        coroutineScope.launch {
//                            try {
//                                mqttManager.publish(getDebugPublishTopic(), messageToSend, MqttQos.AT_LEAST_ONCE)
//                                receivedMessages.add(0, "[SENT to ${getDebugPublishTopic()}]: $messageToSend")
//                                // messageToSend = ""
//                            } catch (e: Exception) {
//                                receivedMessages.add(0, "[ERROR PUBLISHING]: ${e.message}")
//                            }
//                        }
//                    }
                },
//                enabled = getDebugPublishTopic().isNotBlank() && messageToSend.isNotBlank() && isConnected // 直接使用 isConnected
            ) {
                Text("Send Message")
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Received Messages:", style = MaterialTheme.typography.titleMedium)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                items(receivedMessages) { msg ->
                    Text(
                        text = msg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Divider()
                }
            }
        }
    }

    // 清理 MqttManager
    DisposableEffect(Unit) {
        onDispose {
            // mqttManager.cleanup() // 如果您的 MqttManager 需要清理 CoroutineScope
            // 考慮到 App 的生命週期，更常見的是在 ViewModel onCleared 中處理
            // 或者如果 MqttManager 是單例，則在應用程式退出時
        }
    }
}