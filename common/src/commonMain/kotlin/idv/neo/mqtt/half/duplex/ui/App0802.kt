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
fun  App0802 () {
    val mqttManager = remember { MqttManager() }
    val coroutineScope = rememberCoroutineScope()


    var connectionStatus by remember { mutableStateOf("Disconnected") }

    val isConnected by mqttManager.connectionState.collectAsState()

    // UI 状态，可以根据 isConnected 派生，或者保持独立然后同步
    var uiConnectionStatusText by remember { mutableStateOf("Disconnected") }

    val totalSentFormatted by mqttManager.totalBytesSentFormatted.collectAsState()
    val totalReceivedFormatted by mqttManager.totalBytesReceivedFormatted.collectAsState()


    var topicToSubscribe by remember { mutableStateOf("getDebugSubscribeTopic()") }
    var messageToSend by remember { mutableStateOf("") }
    val receivedMessages = remember { mutableStateListOf<String>() }

    LaunchedEffect(mqttManager) {
        mqttManager.connectionState.collect { isConnected ->
            connectionStatus = if (isConnected) "Connected" else "Disconnected"
        }
        uiConnectionStatusText = if (isConnected) "Connected" else "Disconnected"
        if (!isConnected) {
            // receivedMessages.clear() // 可选
        }
    }

    LaunchedEffect(connectionStatus, topicToSubscribe) {
        if (connectionStatus == "Connected" && topicToSubscribe.isNotBlank()) {
            coroutineScope.launch {
                try {
                    receivedMessages.clear()
                    mqttManager.subscribe(topicToSubscribe, MqttQos.AT_LEAST_ONCE)
                        .collect { message ->
                            receivedMessages.add(0, "[${topicToSubscribe}]: $message")
                            if (receivedMessages.size > 100) {
                                // 使用 removeAt 和 size 来移除最后一个元素
                                if (receivedMessages.isNotEmpty()) { // 再次检查以防并发问题（虽然在此处可能性较小）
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
                "Status: $connectionStatus",
                color = if (connectionStatus == "Connected") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )

            Button(onClick = {
                coroutineScope.launch {
                    if (mqttManager.connectionState.value) {
                        connectionStatus = "Disconnecting..."
                        mqttManager.disconnect()
                    } else {
                        connectionStatus = "Connecting..."
                        val success = mqttManager.connect() // 假设 MqttManager 有默认配置
                        if (!success) {
                            connectionStatus = "Failed to connect"
                        }
                    }
                }
            }) {
                Text(if (mqttManager.connectionState.value) "Disconnect" else "Connect")
            }

            OutlinedTextField(
                value = topicToSubscribe,
                onValueChange = { topicToSubscribe = it },
                label = { Text("Topic to Subscribe/Publish") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !mqttManager.connectionState.value
            )

            OutlinedTextField(
                value = messageToSend,
                onValueChange = { messageToSend = it },
                label = { Text("Message to Send") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (topicToSubscribe.isNotBlank() && messageToSend.isNotBlank() && mqttManager.connectionState.value) {
                        coroutineScope.launch {
                            try {
                                mqttManager.publish(topicToSubscribe, messageToSend, MqttQos.AT_LEAST_ONCE)
                                receivedMessages.add(0, "[SENT to ${topicToSubscribe}]: $messageToSend")
                                // messageToSend = "" // 可选: 清除输入
                            } catch (e: Exception) {
                                receivedMessages.add(0, "[ERROR PUBLISHING]: ${e.message}")
                            }
                        }
                    }
                },
                enabled = topicToSubscribe.isNotBlank() && messageToSend.isNotBlank() && mqttManager.connectionState.value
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