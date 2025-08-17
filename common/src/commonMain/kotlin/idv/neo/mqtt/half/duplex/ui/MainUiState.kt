package idv.neo.mqtt.half.duplex.ui

import idv.neo.protocol.communication.MqttConfig
import idv.neo.protocol.communication.Role

data class MainUiState(
    val connectionStatusText: String = "Disconnected",
    val isConnected: Boolean = false,
    val totalSentFormatted: String = "0 Bytes",
    val totalReceivedFormatted: String = "0 Bytes",
    val selectedRole: Role = Role.ENDPOINT_ONE, // Keep a default, but UI will control enabling
    val roleDropdownExpanded: Boolean = false,
    val subscribeTopicDisplay: String = "", // Topic to display, might not be actively subscribed
    val publishTopicDisplay: String = "",  // Topic to display for publishing
    val activeSubscribedTopic: String = "", // The topic currently being listened to
    val messageToSend: String = "",
    val sentMessagesByTopic: Map<String, List<String>> = emptyMap(),
    val receivedMessagesByTopic: Map<String, List<String>> = emptyMap(),
    val baseTopic: String = "payment",
    val isBaseTopicConfirmed: Boolean = false, // New: Tracks if user has confirmed the base topic
    val isLoading: Boolean = false,
    val operationErrorText: String? = null,
    val mqttConfig: MqttConfig? = null
)
