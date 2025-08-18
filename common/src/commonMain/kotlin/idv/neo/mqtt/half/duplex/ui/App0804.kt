package idv.neo.mqtt.half.duplex.ui
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.*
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
fun App0804() {
    val mqttManager = remember { MqttManager() }
    val coroutineScope = rememberCoroutineScope()
    val isConnected by mqttManager.connectionState.collectAsState()
    var uiConnectionStatusText by remember { mutableStateOf("Disconnected") }
    val totalSentFormatted by mqttManager.totalBytesSentFormatted.collectAsState()
    val totalReceivedFormatted by mqttManager.totalBytesReceivedFormatted.collectAsState()
    var topicToSubscribe by remember { mutableStateOf("getDebugSubscribeTopic()") }
    var messageToSend by remember { mutableStateOf("") }
    val sentMessagesByTopic = remember { mutableStateMapOf<String, List<String>>() }
    val receivedMessagesByTopic = remember { mutableStateMapOf<String, List<String>>() }
    LaunchedEffect(isConnected) {
        uiConnectionStatusText = if (isConnected) "Connected" else "Disconnected"
    }

    LaunchedEffect(isConnected, topicToSubscribe) {
        if (isConnected && topicToSubscribe.isNotBlank()) {
            coroutineScope.launch {
                try {
                    mqttManager.subscribe(topicToSubscribe, MqttQos.AT_LEAST_ONCE)
                        .collect { message ->
                            val currentList = receivedMessagesByTopic[topicToSubscribe] ?: emptyList()
                            // 创建新列表，新消息在前面
                            var newList = listOf(message) + currentList
                            // 限制大小
                            if (newList.size > 50) {
                                newList = newList.take(50) // 保留最新的50条
                            }
                            receivedMessagesByTopic[topicToSubscribe] = newList
                        }
                } catch (e: Exception) {
                    val errorTopic = "ERROR SUBSCRIBING (${topicToSubscribe})"
                    val currentErrorMessages = receivedMessagesByTopic[errorTopic] ?: emptyList()
                    var newErrorList = listOf(e.message ?: "Unknown subscription error") + currentErrorMessages
                    if (newErrorList.size > 10) newErrorList = newErrorList.take(10)
                    receivedMessagesByTopic[errorTopic] = newErrorList
                }
            }
        } else {
            // 如果断开连接或订阅主题为空，可以考虑清除之前的订阅消息
            // receivedMessagesByTopic.clear() // 根据需求决定是否清除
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
                "Status: $uiConnectionStatusText",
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
                        if (isConnected) {
                            uiConnectionStatusText = "Disconnecting..."
                            mqttManager.disconnect()
                        } else {
                            uiConnectionStatusText = "Connecting..."
//                            val success = mqttManager.connect(getPlatformMqttConfig()) // 从Demo.kt 获取
//                            if (!success) {
//                                uiConnectionStatusText = "Failed to connect"
//                            }
                        }
                    }
                }) {
                    Text(if (isConnected) "Disconnect" else "Connect")
                }

                Button(onClick = {
                    mqttManager.resetTrafficStats()
                    sentMessagesByTopic.clear()
                    receivedMessagesByTopic.clear()
                }) {
                    Text("Reset Traffic Stats")
                }
            }

            OutlinedTextField(
                value = topicToSubscribe,
                onValueChange = { topicToSubscribe = it },
                label = { Text("Topic to Subscribe") }, // 明确这是订阅主题
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isConnected
            )

            OutlinedTextField(
                value = messageToSend,
                onValueChange = { messageToSend = it },
                label = { Text("Message to Send") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
//                    val topicToPublish = getDebugPublishTopic()
//                    if (topicToPublish.isNotBlank() && messageToSend.isNotBlank() && isConnected) {
//                        coroutineScope.launch {
//                            try {
//                                mqttManager.publish(topicToPublish, messageToSend, MqttQos.AT_LEAST_ONCE)
//
//                                val currentSentList = sentMessagesByTopic[topicToPublish] ?: emptyList()
//                                var newSentList = listOf(messageToSend) + currentSentList
//                                if (newSentList.size > 50) {
//                                    newSentList = newSentList.take(50)
//                                }
//                                sentMessagesByTopic[topicToPublish] = newSentList
//                            } catch (e: Exception) {
//                                val errorTopic = "ERROR PUBLISHING (${topicToPublish})"
//                                val currentErrorMessages = sentMessagesByTopic[errorTopic] ?: emptyList()
//                                var newErrorList = listOf(e.message ?: "Unknown publishing error") + currentErrorMessages
//                                if (newErrorList.size > 10) newErrorList = newErrorList.take(10)
//                                sentMessagesByTopic[errorTopic] = newErrorList
//                            }
//                        }
//                    }
                },
//                enabled = getDebugPublishTopic().isNotBlank() && messageToSend.isNotBlank() && isConnected
            ) {
//                Text("Send Message (to ${getDebugPublishTopic()})") // 提示发送到哪个主题
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sent Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(
                        messagesByTopic = sentMessagesByTopic,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Received Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(
                        messagesByTopic = receivedMessagesByTopic,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // mqttManager.cleanup() // 如果您的 MqttManager 需要清理 CoroutineScope
            // 考慮到 App 的生命週期，更常見的是在 ViewModel onCleared 中處理
            // 或者如果 MqttManager 是單例，則在應用程式退出時
        }
    }
}

//@Composable
//private fun GroupedMessagesView(
//    messagesByTopic: Map<String, List<String>>,
//    modifier: Modifier = Modifier
//) {
//    if (messagesByTopic.isEmpty()) {
//        Box(
//            modifier = modifier.fillMaxSize()
//                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
//            contentAlignment = Alignment.Center
//        ) {
//            Text("No messages", style = MaterialTheme.typography.bodySmall)
//        }
//        return
//    }
//
//    LazyColumn(
//        modifier = modifier
//            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
//            .padding(vertical = 4.dp)
//    ) {
//        messagesByTopic.forEach { (topic, messages) ->
//            item(key = topic) {
//                ExpandableTopicItem(topic = topic, messages = messages)
//            }
//        }
//    }
//}

//@OptIn(ExperimentalMaterial3Api::class)
//@Composable
//private fun ExpandableTopicItem(topic: String, messages: List<String>) {
//    var expanded by remember { mutableStateOf(true) }
//    Surface(
//        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
//        shape = MaterialTheme.shapes.medium,
//        tonalElevation = 1.dp,
//        shadowElevation = 1.dp
//    ) {
//        Column(
//            modifier = Modifier.clickable { expanded = !expanded }
//        ) {
//            ListItem(
//                headlineContent = { Text(topic, style = MaterialTheme.typography.titleSmall) },
//                trailingContent = {
//                    Icon(
//                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
//                        contentDescription = if (expanded) "Collapse" else "Expand"
//                    )
//                },
//                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface) // 使ListItem背景与Surface一致或稍有不同
//            )
//
//            if (expanded) {
//                if (messages.isEmpty()) {
//                    Text(
//                        "No messages for this topic",
//                        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp, end = 16.dp),
//                        style = MaterialTheme.typography.bodySmall,
//                        color = MaterialTheme.colorScheme.onSurfaceVariant
//                    )
//                } else {
//                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
//                        messages.forEachIndexed { index, msg ->
//                            Text(
//                                text = msg,
//                                modifier = Modifier
//                                    .fillMaxWidth()
//                                    .padding(vertical = 4.dp),
//                                style = MaterialTheme.typography.bodyMedium
//                            )
//                            if (index < messages.size - 1) {
//                                Divider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}