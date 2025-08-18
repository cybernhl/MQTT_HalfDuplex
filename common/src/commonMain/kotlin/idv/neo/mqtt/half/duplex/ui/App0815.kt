package idv.neo.mqtt.half.duplex.ui

import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.hivemq.client.mqtt.datatypes.MqttQos
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import idv.neo.protocol.communication.MqttConfig
import idv.neo.protocol.communication.MqttManager
import idv.neo.protocol.communication.Role
import kotlinx.coroutines.Job

@Suppress("StateFlowValueCalledInComposition")
@Preview
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun  App0815() {
    val mqttManager = remember { MqttManager() }
    val coroutineScope = rememberCoroutineScope()

    val isConnected by mqttManager.connectionState.collectAsState()
    var uiConnectionStatusText by remember { mutableStateOf("Disconnected") }

    val totalSentFormatted by mqttManager.totalBytesSentFormatted.collectAsState()
    val totalReceivedFormatted by mqttManager.totalBytesReceivedFormatted.collectAsState()

    val baseTopic = remember { "payment" } // 从平台获取基础主题

    // UI 控制的角色状态
    var selectedRole by remember { mutableStateOf(Role.ENDPOINT_ONE) } // 默认角色
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    // 订阅和发布主题现在依赖于 isConnected 和 selectedRole
    val (subscribeTopic, publishTopic) = remember(isConnected, selectedRole, baseTopic) {
        if (!isConnected) {
            Pair("", "") // 未连接时不定义主题
        } else {
            when (selectedRole) {
                Role.ENDPOINT_ONE -> Pair(
                    "$baseTopic/${Role.ENDPOINT_ONE.value}", // Endpoint One 订阅自己的频道
                    "$baseTopic/${Role.ENDPOINT_TWO.value}"  // Endpoint One 发布到 Endpoint Two 的频道
                )
                Role.ENDPOINT_TWO -> Pair(
                    "$baseTopic/${Role.ENDPOINT_TWO.value}", // Endpoint Two 订阅自己的频道
                    "$baseTopic/${Role.ENDPOINT_ONE.value}"  // Endpoint Two 发布到 Endpoint One 的频道
                )
                // Role.UNKNOWN or other cases could be handled here if you had them
            }
        }
    }

    var messageToSend by remember { mutableStateOf("") }
    val sentMessagesByTopic = remember { mutableStateMapOf<String, List<String>>() }
    val receivedMessagesByTopic = remember { mutableStateMapOf<String, List<String>>() }

    // 用于管理当前订阅的 Job
    var currentSubscriptionJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(isConnected) {
        uiConnectionStatusText = if (isConnected) "Connected" else {
            currentSubscriptionJob?.cancel() // 断开连接时取消现有订阅
            currentSubscriptionJob = null
            "Disconnected"
        }
        if (!isConnected) {
            // 清理消息，如果需要
            // receivedMessagesByTopic.clear()
            // sentMessagesByTopic.clear() // 可选
        }
    }

    // 当连接状态、选择的角色或基础主题变化时，处理订阅逻辑
    LaunchedEffect(isConnected, selectedRole, baseTopic) {
        currentSubscriptionJob?.cancel() // 取消之前的订阅 Job

        if (isConnected && subscribeTopic.isNotBlank()) {
            currentSubscriptionJob = coroutineScope.launch {
                // Log.i("App", "Attempting to subscribe to: $subscribeTopic with role: ${selectedRole.displayName}")
                try {
                    mqttManager.subscribe(subscribeTopic, MqttQos.AT_LEAST_ONCE)
                        .collect { message ->
                            // Log.d("App", "Message received on $subscribeTopic: $message")
                            val currentList = receivedMessagesByTopic[subscribeTopic] ?: emptyList()
                            var newList = listOf(message) + currentList
                            if (newList.size > 50) newList = newList.take(50)
                            receivedMessagesByTopic[subscribeTopic] = newList
                        }
                } catch (e: Exception) {
                    // Log.e("App", "Subscription error for $subscribeTopic: ${e.message}", e)
                    val errorKey = "ERROR SUBSCRIBING ($subscribeTopic)"
                    val currentErrors = receivedMessagesByTopic[errorKey] ?: emptyList()
                    var newErrors = listOf(e.message ?: "Unknown subscription error") + currentErrors
                    if (newErrors.size > 10) newErrors = newErrors.take(10)
                    receivedMessagesByTopic[errorKey] = newErrors
                }
            }
        } else {
            // Log.i("App", "Not subscribing: isConnected=$isConnected, subscribeTopic='$subscribeTopic'")
        }
    }


    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "MQTT Relay (Role: ${selectedRole.displayName})", // 显示当前选定的角色
                style = MaterialTheme.typography.headlineSmall
            )

            // UI 用于选择角色 (DropdownMenu)
            Box {
                OutlinedButton(
                    onClick = { roleDropdownExpanded = true },
                    enabled = isConnected // 仅在连接后允许更改角色（或在连接前，但订阅将在连接后进行）
                    // 如果希望在连接前也能选，则移除 enabled 条件，但订阅逻辑已处理
                ) {
                    Text("Role: ${selectedRole.displayName}")
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Role")
                }
                DropdownMenu(
                    expanded = roleDropdownExpanded,
                    onDismissRequest = { roleDropdownExpanded = false }
                ) {
                    Role.entries.forEach { role -> // 使用 .entries (Kotlin 1.9+) 或 values()
                        DropdownMenuItem(
                            text = { Text(role.displayName) },
                            onClick = {
                                if (selectedRole != role) {
                                    // Log.i("App", "Role changed from ${selectedRole.displayName} to ${role.displayName}")
                                    // 清除旧角色的接收消息，如果需要
                                    // receivedMessagesByTopic.clear() // 或者更精细地清除特定旧主题的消息
                                    selectedRole = role
                                }
                                roleDropdownExpanded = false
                            }
                        )
                    }
                }
            }


            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Text(
                    "Status: $uiConnectionStatusText",
                    color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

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
                            // Log.i("App", "Disconnecting MQTT...")
                            mqttManager.disconnect() // disconnect 会触发 isConnected 变为 false
                        } else {
                            // Log.i("App", "Connecting MQTT...")
                            val success = mqttManager.connect(getPlatformMqttConfig())
                            if (!success) {
                                uiConnectionStatusText = "Failed to connect"
                                // Log.w("App", "Failed to connect to MQTT.")
                            } else {
                                // Log.i("App", "Successfully initiated MQTT connection.")
                                // 连接成功后，LaunchedEffect(isConnected, selectedRole, baseTopic) 会自动处理订阅
                            }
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

            // 显示当前订阅的主题 (自动，不可编辑)
            OutlinedTextField(
                value = if (subscribeTopic.isNotBlank()) subscribeTopic else "N/A (Not Connected or Role not set for subscription)",
                onValueChange = { /* 不可编辑 */ },
                label = { Text("Subscribing to (auto)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = false
            )

            OutlinedTextField(
                value = messageToSend,
                onValueChange = { messageToSend = it },
                label = { Text("Message to Send") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (publishTopic.isNotBlank() && messageToSend.isNotBlank() && isConnected) {
                        coroutineScope.launch {
                            try {
                                // Log.d("App", "Publishing to $publishTopic: $messageToSend")
                                mqttManager.publish(publishTopic, messageToSend, MqttQos.AT_LEAST_ONCE)
                                val currentSent = sentMessagesByTopic[publishTopic] ?: emptyList()
                                var newSent = listOf(messageToSend) + currentSent
                                if (newSent.size > 50) newSent = newSent.take(50)
                                sentMessagesByTopic[publishTopic] = newSent
                            } catch (e: Exception) {
                                // Log.e("App", "Publish error for $publishTopic: ${e.message}", e)
                                val errorKey = "ERROR PUBLISHING ($publishTopic)"
                                val currentErrors = sentMessagesByTopic[errorKey] ?: emptyList()
                                var newErrors = listOf(e.message ?: "Unknown publish error") + currentErrors
                                if (newErrors.size > 10) newErrors = newErrors.take(10)
                                sentMessagesByTopic[errorKey] = newErrors
                            }
                        }
                    } else {
                        // Log.w("App", "Cannot publish: topic='$publishTopic', messageBlank=${messageToSend.isBlank()}, connected=$isConnected")
                    }
                },
                enabled = publishTopic.isNotBlank() && messageToSend.isNotBlank() && isConnected
            ) {
                Text(if (publishTopic.isNotBlank()) "Send Message (to $publishTopic)" else "Send Message (N/A)")
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sent Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(messagesByTopic = sentMessagesByTopic, modifier = Modifier.fillMaxSize())
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Received Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(messagesByTopic = receivedMessagesByTopic, modifier = Modifier.fillMaxSize())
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

private fun getPlatformMqttConfig(): MqttConfig {
    return MqttConfig(
        host = "a4773b5e72ae4f9fa90ae9b8fe8cf34e.s1.eu.hivemq.cloud",
        port = 8883,
        username = "SDK_DEMO_TH_2",
        password = "m7W\$4530@uVy".toByteArray(),
        clientIdPrefix = "android-kmp-client",
        useSsl = true
    )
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
//                        modifier = Modifier.padding(
//                            start = 16.dp,
//                            top = 4.dp,
//                            bottom = 8.dp,
//                            end = 16.dp
//                        ),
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
//                                Divider(
//                                    thickness = 0.5.dp,
//                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
//                                )
//                            }
//                        }
//                    }
//                }
//            }
//        }
//    }
//}