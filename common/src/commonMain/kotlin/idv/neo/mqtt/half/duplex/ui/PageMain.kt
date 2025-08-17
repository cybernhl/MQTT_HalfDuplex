package idv.neo.mqtt.half.duplex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import idv.neo.mqtt.half.duplex.ui.*
import idv.neo.protocol.communication.Role
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageMain(viewModel: MainViewModel) { // Provide a default viewModel instance for preview and ease of use
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.operationErrorText) {
        uiState.operationErrorText?.let { errorMessage ->
            snackbarHostState.showSnackbar(
                message = errorMessage,
                duration = SnackbarDuration.Short
            )
            viewModel.processIntent(MainIntent.ClearOperationError)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "MQTT Relay (Role: ${uiState.selectedRole.displayName})",
                style = MaterialTheme.typography.headlineSmall
            )

            // Connection Status & General Loading
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Status: ${uiState.connectionStatusText}",
                    color = if (uiState.isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                if (uiState.isLoading) { // General loading indicator
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            // Traffic Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Text("Sent: ${uiState.totalSentFormatted}")
                Text("Received: ${uiState.totalReceivedFormatted}")
            }

            // Connect/Disconnect, Reset Stats Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { viewModel.processIntent(MainIntent.ConnectOrDisconnect) },
                    enabled = !uiState.isLoading || uiState.isConnected // Allow disconnect even if loading for other reasons
                ) {
                    Text(if (uiState.isConnected) "Disconnect" else "Connect")
                }
                Button(onClick = { viewModel.processIntent(MainIntent.ResetTrafficStats) }) {
                    Text("Reset Stats")
                }
            }

            // Line 1: Base Topic Input and Confirm Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.baseTopic,
                    onValueChange = { viewModel.processIntent(MainIntent.UpdateBaseTopic(it)) },
                    label = { Text("Base Topic") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = uiState.isConnected && !uiState.isBaseTopicConfirmed && !uiState.isLoading,
                    colors = OutlinedTextFieldDefaults.colors( // Provide visual cue when disabled
                        disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                )
                Button(
                    onClick = { viewModel.processIntent(MainIntent.ConfirmBaseTopic) },
                    enabled = uiState.isConnected && uiState.baseTopic.isNotBlank() && !uiState.isBaseTopicConfirmed && !uiState.isLoading
                ) {
                    Text("Confirm")
                }
            }

            // Line 2: Role Selector and Subscribe Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Role Selector Dropdown
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { viewModel.processIntent(MainIntent.ToggleRoleDropdown) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = uiState.isConnected && uiState.isBaseTopicConfirmed && !uiState.isLoading,
//                        colors = ButtonDefaults.outlinedButtonColors(
//                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
//                            disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
//                        )
                    ) {
                        Text("Role: ${uiState.selectedRole.displayName}", modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Role")
                    }
                    DropdownMenu(
                        expanded = uiState.roleDropdownExpanded,
                        onDismissRequest = { viewModel.processIntent(MainIntent.DismissRoleDropdown) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Role.entries.forEach { role ->
                            DropdownMenuItem(
                                text = { Text(role.displayName) },
                                onClick = { viewModel.processIntent(MainIntent.SelectRole(role)) }
                            )
                        }
                    }
                }

                // Subscribe Button
                Button(
                    onClick = { viewModel.processIntent(MainIntent.SubscribeToTopic) },
                    enabled = uiState.isConnected &&
                            uiState.isBaseTopicConfirmed &&
                            uiState.subscribeTopicDisplay.isNotBlank() &&
                            (uiState.activeSubscribedTopic != uiState.subscribeTopicDisplay) &&
                            !uiState.isLoading
                ) {
                    Text(
                        if (uiState.activeSubscribedTopic == uiState.subscribeTopicDisplay && uiState.subscribeTopicDisplay.isNotBlank()) "Subscribed"
                        else "Subscribe"
                    )
                }
            }

//            // Display for Subscription Target
//            OutlinedTextField(
//                value = if (uiState.activeSubscribedTopic.isNotBlank()) "Active Subscription: ${uiState.activeSubscribedTopic}"
//                else if (uiState.subscribeTopicDisplay.isNotBlank()) "Topic to Subscribe: ${uiState.subscribeTopicDisplay}"
//                else "N/A (Connect, Confirm Base Topic, Select Role)",
//                onValueChange = { /* Not editable */ },
//                label = { Text("Subscription Target") },
//                modifier = Modifier.fillMaxWidth(),
//                singleLine = true,
//                readOnly = true,
//                colors = OutlinedTextFieldDefaults.colors(
//                    disabledTextColor = MaterialTheme.colorScheme.onSurface, // Keep text readable
//                    disabledBorderColor = MaterialTheme.colorScheme.outline,
//                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
//                )
//            )
//
//            // Display for Publish Target
//            OutlinedTextField(
//                value = if (uiState.publishTopicDisplay.isNotBlank()) "Topic to Publish: ${uiState.publishTopicDisplay}"
//                else "N/A (Connect, Confirm Base Topic, Select Role)",
//                onValueChange = { /* Not editable */ },
//                label = { Text("Publish Target") },
//                modifier = Modifier.fillMaxWidth(),
//                singleLine = true,
//                readOnly = true,
//                colors = OutlinedTextFieldDefaults.colors(
//                    disabledTextColor = MaterialTheme.colorScheme.onSurface,
//                    disabledBorderColor = MaterialTheme.colorScheme.outline,
//                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
//                )
//            )

            // Message to Send
            OutlinedTextField(
                value = uiState.messageToSend,
                onValueChange = { viewModel.processIntent(MainIntent.UpdateMessageToSend(it)) },
                label = { Text("Message to Send") },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.isConnected && uiState.isBaseTopicConfirmed && uiState.publishTopicDisplay.isNotBlank() && !uiState.isLoading && uiState.activeSubscribedTopic.isNotBlank(), // Also require active subscription to send
                colors = OutlinedTextFieldDefaults.colors(
                    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            )

            // Send Button
            Button(
                onClick = { viewModel.processIntent(MainIntent.SendMessage) },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.isConnected &&
                        uiState.isBaseTopicConfirmed &&
                        uiState.publishTopicDisplay.isNotBlank() &&
                        uiState.messageToSend.isNotBlank() &&
                        !uiState.isLoading &&
                        uiState.activeSubscribedTopic.isNotBlank() // Ensure subscribed before sending
            ) {
                Text(stringResource(Res.string.send_messages) )
            }

            Divider(modifier = Modifier.padding(vertical = 8.dp))

            // Message Display Areas
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sent Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(messagesByTopic = uiState.sentMessagesByTopic, modifier = Modifier.fillMaxSize())
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Received Messages:", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    GroupedMessagesView(messagesByTopic = uiState.receivedMessagesByTopic, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
fun GroupedMessagesView(
    messagesByTopic: Map<String, List<String>>,
    modifier: Modifier = Modifier
) {
    if (messagesByTopic.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Text("No messages", style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(vertical = 4.dp)
    ) {
        messagesByTopic.forEach { (topic, messages) ->
            item(key = topic) {
                ExpandableTopicItem(topic = topic, messages = messages)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandableTopicItem(topic: String, messages: List<String>) {
    var expanded by remember { mutableStateOf(true) }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.clickable { expanded = !expanded }
        ) {
            ListItem(
                headlineContent = { Text(topic, style = MaterialTheme.typography.titleSmall) },
                trailingContent = {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand"
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface) // 使ListItem背景与Surface一致或稍有不同
            )

            if (expanded) {
                if (messages.isEmpty()) {
                    Text(
                        "No messages for this topic",
                        modifier = Modifier.padding(
                            start = 16.dp,
                            top = 4.dp,
                            bottom = 8.dp,
                            end = 16.dp
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                        messages.forEachIndexed { index, msg ->
                            Text(
                                text = msg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (index < messages.size - 1) {
                                Divider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


@Preview
@Composable
fun DefaultPreviewPageMain() {
    val mockViewModel = remember { MainViewModel() }
    // You might want to populate the mockViewModel's uiState with some data for a better preview
    MaterialTheme { // Add MaterialTheme here for the preview to work correctly
        PageMain(viewModel = mockViewModel)
    }
}