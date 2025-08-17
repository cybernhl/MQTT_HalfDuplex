package idv.neo.mqtt.half.swing

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.hivemq.client.mqtt.datatypes.MqttQos
import kotlinx.coroutines.swing.Swing
import idv.neo.mqtt.half.duplex.ui.MainIntent
import idv.neo.mqtt.half.duplex.ui.MainUiState
import idv.neo.protocol.communication.MqttConfig
import idv.neo.protocol.communication.MqttManager
import idv.neo.protocol.communication.Role
import idv.neo.utils.log.Log

class SwingMqttViewModel {
    private val mqttManager by lazy { MqttManager() }
    private val viewModelScope = CoroutineScope(Dispatchers.Swing + SupervisorJob())
    // Or, if you need more background work and then update UI:
    // private val serviceJob = SupervisorJob()
    // private val backgroundScope = CoroutineScope(Dispatchers.Default + serviceJob)
    // private val uiScope = CoroutineScope(Dispatchers.Swing + serviceJob) // Shares the same job for cancellation

    private val _uiState = MutableStateFlow(MainUiState()) // Reuse MainUiState
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var currentSubscriptionJob: Job? = null
    private var collectMqttStatsJob: Job? = null
    private var currentMqttConfig: MqttConfig? = null // Store the config

    init {
        // Initialize like in MainViewModel
        updateDisplayTopics(_uiState.value.selectedRole, _uiState.value.baseTopic, _uiState.value.isBaseTopicConfirmed)
        observeMqttConnectionState()
        observeMqttTrafficStats()
    }

    fun setMqttConfig(config: MqttConfig) {
        currentMqttConfig = config
        _uiState.update { it.copy(mqttConfig = config) }
        if (_uiState.value.isConnected) {
            viewModelScope.launch { // Use viewModelScope (which is Dispatchers.Swing here)
                Log.i( "MqttConfig changed. Disconnecting.")
                // MqttManager operations are suspend functions, they should be fine
                // but ensure they don't block the Swing EDT for too long if they are not
                // truly async internally or if their immediate operations are heavy.
                // If mqttManager.disconnect() is a long operation, consider:
                // withContext(Dispatchers.IO) { mqttManager.disconnect() }
                mqttManager.disconnect()
            }
        }
    }

    private fun observeMqttConnectionState() {
        viewModelScope.launch { // Collect on viewModelScope (Swing EDT)
            mqttManager.connectionState.collect { isConnected ->
                // This will run on Dispatchers.Swing, so UI updates are safe
                _uiState.update { currentState ->
                    val newState = currentState.copy(
                        isConnected = isConnected,
                        connectionStatusText = if (isConnected) "Connected" else "Disconnected",
                        isLoading = false
                    )
                    if (!isConnected) {
                        currentSubscriptionJob?.cancel()
                        currentSubscriptionJob = null
                        newState.copy(
                            isBaseTopicConfirmed = false,
                            activeSubscribedTopic = "",
                            subscribeTopicDisplay = "",
                            publishTopicDisplay = "",
                            operationErrorText = if (currentState.isConnected && currentState.operationErrorText == null) "Disconnected from broker" else currentState.operationErrorText
                        ).also {
                            updateDisplayTopics(it.selectedRole, it.baseTopic, it.isBaseTopicConfirmed)
                        }
                    } else {
                        if (currentState.isBaseTopicConfirmed) {
                            updateDisplayTopics(currentState.selectedRole, currentState.baseTopic, true)
                        }
                        newState
                    }
                }
            }
        }
    }

    private fun observeMqttTrafficStats() {
        collectMqttStatsJob?.cancel()
        // Launching on viewModelScope (Swing EDT) is fine for collect
        // as StateFlow updates are typically lightweight.
        collectMqttStatsJob = viewModelScope.launch {
            launch {
                mqttManager.totalBytesSentFormatted.collect { formatted ->
                    _uiState.update { it.copy(totalSentFormatted = formatted) }
                }
            }
            launch {
                mqttManager.totalBytesReceivedFormatted.collect { formatted ->
                    _uiState.update { it.copy(totalReceivedFormatted = formatted) }
                }
            }
        }
    }

    // Adapt processIntent and its handlers from MainViewModel
    // Ensure that any long-running operations triggered by intents
    // are run on a background dispatcher (e.g., Dispatchers.IO or Dispatchers.Default)
    // and then update the _uiState (which will automatically update UI if collected on Swing dispatcher).

    fun processIntent(intent: MainIntent) { // Or a Swing-specific sealed class for intents
        Log.d("SwingMqttViewModel", "Processing Intent: $intent")
        // Decide the scope based on the nature of the handler
        // For quick state updates or UI logic, viewModelScope (Dispatchers.Swing) is fine
        // For I/O or CPU-bound tasks, switch context
        viewModelScope.launch { // Default to viewModelScope, switch context inside handlers if needed
            when (intent) {
                is MainIntent.ConnectOrDisconnect -> handleConnectOrDisconnect()
                is MainIntent.ResetTrafficStats -> handleResetTrafficStats()
                is MainIntent.UpdateBaseTopic -> handleUpdateBaseTopic(intent.message)
                is MainIntent.ConfirmBaseTopic -> handleConfirmBaseTopic()
                is MainIntent.SelectRole -> handleSelectRole(intent.role) // Ensure this is safe for Swing EDT
                is MainIntent.SubscribeToTopic -> handleSubscribeToTopic()
                is MainIntent.UpdateMessageToSend -> _uiState.update { it.copy(messageToSend = intent.message) } // Quick update
                is MainIntent.SendMessage -> handleSendMessage()
                // UI specific intents like ToggleRoleDropdown might be handled directly in UI or here
                is MainIntent.ToggleRoleDropdown -> { /* This might be better handled in Swing UI directly or no-op if UI manages its own state */ }
                is MainIntent.DismissRoleDropdown -> { /* ditto */ }
                is MainIntent.ClearOperationError -> _uiState.update { it.copy(operationErrorText = null) } // Quick update
            }
        }
    }


    // --- Handler Functions (Adapted from MainViewModel) ---
    // Ensure these are safe to be called or launched from viewModelScope (Dispatchers.Swing)
    // If they call suspend functions from MqttManager that are IO-bound, those are fine.
    // If the handlers themselves do significant work before calling MqttManager,
    // consider wrapping that work in withContext(Dispatchers.IO) or similar.

    private fun handleUpdateBaseTopic(newBaseTopic: String) {
        // This logic is mostly state manipulation, safe for Swing EDT
        val trimmedTopic = newBaseTopic.trim()
        _uiState.update { currentState ->
            currentState.copy(
                baseTopic = trimmedTopic,
                isBaseTopicConfirmed = false,
                activeSubscribedTopic = "",
                subscribeTopicDisplay = "",
                publishTopicDisplay = ""
            )
        }
        currentSubscriptionJob?.cancel()
        currentSubscriptionJob = null
        updateDisplayTopics(_uiState.value.selectedRole, trimmedTopic, false)
    }

    private fun handleConfirmBaseTopic() {
        // State updates, safe for Swing EDT
        val currentState = _uiState.value
        if (!currentState.isConnected) {
            _uiState.update { it.copy(operationErrorText = "Connect before confirming base topic.") }
            return
        }
        if (currentState.baseTopic.isBlank()) {
            _uiState.update { it.copy(operationErrorText = "Base Topic cannot be empty.") }
            return
        }
        _uiState.update { it.copy(isBaseTopicConfirmed = true, operationErrorText = null) }
        updateDisplayTopics(currentState.selectedRole, currentState.baseTopic, true)
    }

    // For handleConnectOrDisconnect, MqttManager.connect/disconnect are suspend functions
    // and should be offloading their work. Launching from viewModelScope is okay.
    private suspend fun handleConnectOrDisconnect() { // Make it suspend if it calls other suspend functions directly
        val currentState = _uiState.value
        val configToUse = currentMqttConfig ?: getDefaultMqttConfigFromSomewhere() // Ensure you have a config

        if (configToUse == null && !currentState.isConnected) {
            _uiState.update { it.copy(isLoading = false, operationErrorText = "MQTT configuration is not set.") }
            return
        }
        if (currentState.isLoading && !currentState.isConnected) return

        _uiState.update { it.copy(isLoading = true, operationErrorText = null) }

        if (currentState.isConnected) {
            // mqttManager.disconnect() is suspend
            mqttManager.disconnect()
        } else {
            if (configToUse == null) {
                _uiState.update { it.copy(isLoading = false, operationErrorText = "MQTT configuration is missing.") }
                return
            }
            // mqttManager.connect() is suspend
            val success = mqttManager.connect(configToUse)
            if (!success) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        operationErrorText = "Failed to initiate connection to MQTT broker."
                    )
                }
            }
        }
        // isLoading should be set to false by the connectionState collector
    }
    // You'll need a way to get the default config if currentMqttConfig is null
    private fun getDefaultMqttConfigFromSomewhere(): MqttConfig? {
        // Maybe load from a file, or have a hardcoded default for Swing
        // For now, let's assume it's provided or handled
        Log.w("SwingMqttViewModel", "Default MQTT config requested but not implemented yet.")
        // You might want to return the one from MqttManager if it has one accessible
        // Or define one specifically for the Swing app.
        // For example, if getPlatformMqttConfig() from your Application.kt is relevant:
        // return getPlatformMqttConfig() // This function would need to be accessible here
        return null // Placeholder
    }


    private fun handleResetTrafficStats() {
        // mqttManager.resetTrafficStats() is a normal function, but if it were slow, you'd use withContext
        mqttManager.resetTrafficStats()
        _uiState.update {
            it.copy(
                sentMessagesByTopic = emptyMap(),
                receivedMessagesByTopic = emptyMap(),
                totalSentFormatted = "0 Bytes",
                totalReceivedFormatted = "0 Bytes",
                operationErrorText = null
            )
        }
    }

    private fun handleSelectRole(newRole: Role) {
        val oldRole = _uiState.value.selectedRole
        if (oldRole == newRole) {
            // _uiState.update { it.copy(roleDropdownExpanded = false) } // Swing manages dropdown visibility
            return
        }

        _uiState.update { currentState ->
            currentState.copy(
                selectedRole = newRole,
                // roleDropdownExpanded = false, // Swing handles this
                operationErrorText = null,
                activeSubscribedTopic = "",
            )
        }
        currentSubscriptionJob?.cancel()
        currentSubscriptionJob = null
        updateDisplayTopics(newRole, _uiState.value.baseTopic, _uiState.value.isBaseTopicConfirmed)
    }


    private fun updateDisplayTopics(role: Role, baseTopic: String, isBaseTopicConfirmed: Boolean) {
        // Logic is identical to MainViewModel, safe for Swing EDT
        if (!isBaseTopicConfirmed || baseTopic.isBlank()) {
            _uiState.update { it.copy(subscribeTopicDisplay = "", publishTopicDisplay = "", activeSubscribedTopic = "") }
            return
        }
        val subTopicForThisRole: String
        val pubTopicForThisRole: String
        when (role) {
            Role.ENDPOINT_ONE -> {
                subTopicForThisRole = "${baseTopic.trim()}/${Role.ENDPOINT_TWO.value}_to_${Role.ENDPOINT_ONE.value}"
                pubTopicForThisRole = "${baseTopic.trim()}/${Role.ENDPOINT_ONE.value}_to_${Role.ENDPOINT_TWO.value}"
            }
            Role.ENDPOINT_TWO -> {
                subTopicForThisRole = "${baseTopic.trim()}/${Role.ENDPOINT_ONE.value}_to_${Role.ENDPOINT_TWO.value}"
                pubTopicForThisRole = "${baseTopic.trim()}/${Role.ENDPOINT_TWO.value}_to_${Role.ENDPOINT_ONE.value}"
            }
        }
        _uiState.update { it.copy(subscribeTopicDisplay = subTopicForThisRole, publishTopicDisplay = pubTopicForThisRole) }
    }

    // handleSubscribeToTopic involves launching a new coroutine for message collection.
    // The collection itself should update _uiState.
    private fun handleSubscribeToTopic() {
        currentSubscriptionJob?.cancel()
        currentSubscriptionJob = null

        val currentState = _uiState.value
        val topicToSubscribe = currentState.subscribeTopicDisplay

        if (!currentState.isConnected) {
            _uiState.update { it.copy(operationErrorText = "Not connected. Cannot subscribe.") }
            return
        }
        if (!currentState.isBaseTopicConfirmed || topicToSubscribe.isBlank()) {
            _uiState.update { it.copy(operationErrorText = "Base topic not confirmed or topic is blank.") }
            return
        }

        _uiState.update { it.copy(isLoading = true, operationErrorText = null) }

        // Launch the subscription and collection logic.
        // The flow collection should happen off the Swing EDT if it involves blocking calls,
        // but MqttManager's subscribe Flow is already flowOn(Dispatchers.IO).
        // The .collect part here will run on the viewModelScope (Swing EDT).
        currentSubscriptionJob = viewModelScope.launch {
            var subscriptionSetupSuccessful = false
            try {
                Log.i("SwingMqttViewModel", "Attempting to subscribe to: $topicToSubscribe")
                _uiState.update {
                    it.copy(
                        activeSubscribedTopic = topicToSubscribe,
                        isLoading = false // Optimistically set isLoading to false
                    )
                }
                subscriptionSetupSuccessful = true

                mqttManager.subscribe(topicToSubscribe, MqttQos.AT_LEAST_ONCE)
                    .distinctUntilChanged()
                    .catch { e ->
                        Log.e("Subscription flow error for $topicToSubscribe: ${e.message}", e)
                        _uiState.update {
                            it.copy(
                                operationErrorText = "Subscription error: ${e.message ?: "Unknown error"}",
                                activeSubscribedTopic = if (it.activeSubscribedTopic == topicToSubscribe) "" else it.activeSubscribedTopic
                            )
                        }
                    }
                    .collect { message -> // This collect is on Dispatchers.Swing
                        Log.d("SwingMqttViewModel", "Message received on $topicToSubscribe: $message")
                        _uiState.update { current ->
                            val currentList = current.receivedMessagesByTopic[topicToSubscribe] ?: emptyList()
                            val newList = (listOf(message) + currentList).take(50)
                            val updatedMap = current.receivedMessagesByTopic.toMutableMap()
                            updatedMap[topicToSubscribe] = newList
                            current.copy(receivedMessagesByTopic = updatedMap)
                        }
                    }
            } catch (e: Exception) {
                Log.e( "Error initiating subscription to $topicToSubscribe: ${e.message}", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        operationErrorText = "Failed to initiate subscription: ${e.message ?: "Unknown error"}",
                        activeSubscribedTopic = ""
                    )
                }
            } finally {
                if (_uiState.value.isLoading) { // Should have been handled
                    _uiState.update { it.copy(isLoading = false) }
                }
                if (!subscriptionSetupSuccessful && _uiState.value.activeSubscribedTopic == topicToSubscribe) {
                    _uiState.update { it.copy(activeSubscribedTopic = "") }
                }
                Log.d("SwingMqttViewModel", "Subscription job for $topicToSubscribe finished.")
            }
        }
    }

    private suspend fun handleSendMessage() { // Make it suspend
        val currentState = _uiState.value
        val topicToPublish = currentState.publishTopicDisplay

        if (!currentState.isConnected) {
            _uiState.update { it.copy(operationErrorText = "Not connected. Cannot send.") }
            return
        }
        if (!currentState.isBaseTopicConfirmed) {
            _uiState.update { it.copy(operationErrorText = "Base topic not confirmed. Cannot send.") }
            return
        }
        if (topicToPublish.isBlank()) {
            _uiState.update { it.copy(operationErrorText = "Publish topic is not set.") }
            return
        }
        if (currentState.messageToSend.isBlank()) {
            _uiState.update { it.copy(operationErrorText = "Message is empty.") }
            return
        }

        try {
            // MqttManager.publish is a suspend function
            mqttManager.publish(topicToPublish, currentState.messageToSend, MqttQos.AT_LEAST_ONCE)
            _uiState.update {
                val currentSentList = it.sentMessagesByTopic[topicToPublish] ?: emptyList()
                val newSentList = (listOf(currentState.messageToSend) + currentSentList).take(50)
                val updatedSentMap = it.sentMessagesByTopic.toMutableMap()
                updatedSentMap[topicToPublish] = newSentList
                it.copy(
                    messageToSend = "", // Clear message input after sending
                    sentMessagesByTopic = updatedSentMap,
                    operationErrorText = null
                )
            }
        } catch (e: Exception) {
            Log.e("Error sending message to $topicToPublish: ${e.message}", e)
            _uiState.update { it.copy(operationErrorText = "Failed to send message: ${e.message}") }
        }
    }


    fun onCleanup() {
        // Cancel all coroutines started by this viewModelScope
        viewModelScope.cancel()
        // And if you had a separate serviceJob for background tasks:
        // serviceJob.cancel()
        mqttManager.cleanup() // Assuming MqttManager has a cleanup method
        Log.i("SwingMqttViewModel", "Cleaned up.")
    }
}