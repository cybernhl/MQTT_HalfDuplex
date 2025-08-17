package idv.neo.mqtt.half.duplex.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hivemq.client.mqtt.datatypes.MqttQos
import idv.neo.protocol.communication.MqttConfig
import idv.neo.protocol.communication.MqttManager
import idv.neo.protocol.communication.Role
import idv.neo.utils.log.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public class MainViewModel() : ViewModel() {
    private val mqttManager by lazy { MqttManager() }
    private var currentMqttConfig: MqttConfig? = null
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var currentSubscriptionJob: Job? = null
    private var collectMqttStatsJob: Job? = null

    init {
        updateDisplayTopics(_uiState.value.selectedRole, _uiState.value.baseTopic, _uiState.value.isBaseTopicConfirmed)
        observeMqttConnectionState()
        observeMqttTrafficStats()
    }

    fun setMqttConfig(config: MqttConfig) {
        currentMqttConfig = config
        _uiState.update { it.copy(mqttConfig = config) }
        if (_uiState.value.isConnected) {
            viewModelScope.launch {
                Log.i("MqttConfig changed. Disconnecting.")
                mqttManager.disconnect()
            }
        }
    }

    private fun observeMqttConnectionState() {
        viewModelScope.launch {
            mqttManager.connectionState.collect { isConnected ->
                _uiState.update { currentState ->
                    val newState = currentState.copy(
                        isConnected = isConnected,
                        connectionStatusText = if (isConnected) "Connected" else "Disconnected",
                        isLoading = false // 連線狀態確定後，停止通用 loading
                    )
                    if (!isConnected) {
                        currentSubscriptionJob?.cancel()
                        currentSubscriptionJob = null
                        // 重置與連線和訂閱相關的狀態
                        newState.copy(
                            isBaseTopicConfirmed = false,
                            activeSubscribedTopic = "",
                            subscribeTopicDisplay = "",
                            publishTopicDisplay = "",
                            // 如果之前是連線狀態，斷線時可以顯示一個提示
                            operationErrorText = if (currentState.isConnected && currentState.operationErrorText == null) "Disconnected from broker" else currentState.operationErrorText
                        ).also {
                            // 確保在斷線時，根據重置的 isBaseTopicConfirmed 更新主題顯示
                            updateDisplayTopics(it.selectedRole, it.baseTopic, it.isBaseTopicConfirmed)
                        }
                    } else {
                        // 連線成功後，如果 base topic 已確認，則更新主題顯示
                        if(currentState.isBaseTopicConfirmed) {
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

    fun processIntent(intent: MainIntent) {
        Log.d("MainViewModel", "Processing Intent: $intent")
        viewModelScope.launch { // 確保所有處理都在 viewModelScope 中
            when (intent) {
                is MainIntent.ConnectOrDisconnect -> handleConnectOrDisconnect()
                is MainIntent.ResetTrafficStats -> handleResetTrafficStats()
                is MainIntent.UpdateBaseTopic -> handleUpdateBaseTopic(intent.message)
                is MainIntent.ConfirmBaseTopic -> handleConfirmBaseTopic()
                is MainIntent.SelectRole -> handleSelectRole(intent.role)
                is MainIntent.SubscribeToTopic -> handleSubscribeToTopic()
                is MainIntent.UpdateMessageToSend -> _uiState.update { it.copy(messageToSend = intent.message) }
                is MainIntent.SendMessage -> handleSendMessage()
                is MainIntent.ToggleRoleDropdown -> _uiState.update { it.copy(roleDropdownExpanded = !it.roleDropdownExpanded) }
                is MainIntent.DismissRoleDropdown -> _uiState.update { it.copy(roleDropdownExpanded = false) }
                is MainIntent.ClearOperationError -> _uiState.update { it.copy(operationErrorText = null) }
            }
        }
    }

    private fun handleUpdateBaseTopic(newBaseTopic: String) {
        val trimmedTopic = newBaseTopic.trim()
        _uiState.update { currentState ->
            currentState.copy(
                baseTopic = trimmedTopic,
                isBaseTopicConfirmed = false, // 修改 base topic 需要重新確認
                activeSubscribedTopic = "",   // 清空活動訂閱
                subscribeTopicDisplay = "",   // 清空待訂閱主題顯示
                publishTopicDisplay = ""      // 清空待發布主題顯示
            )
        }
        currentSubscriptionJob?.cancel() // 如果基礎主題改變，取消當前的訂閱任務
        currentSubscriptionJob = null
        // 主題顯示將在確認基礎主題或選擇角色時更新
        // 或者，如果希望在輸入時就預覽，可以在這裡調用 updateDisplayTopics，但 isBaseTopicConfirmed 會是 false
        updateDisplayTopics(_uiState.value.selectedRole, trimmedTopic, false)
    }

    private fun handleConfirmBaseTopic() {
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
        // 確認後，使用當前選擇的角色和已確認的 base topic 更新主題顯示
        updateDisplayTopics(currentState.selectedRole, currentState.baseTopic, true)
    }

    private suspend fun handleConnectOrDisconnect() {
        val currentState = _uiState.value
        val configToUse = currentMqttConfig

        if (configToUse == null && !currentState.isConnected) { // 僅在未連接且無配置時報錯
            _uiState.update { it.copy(isLoading = false, operationErrorText = "MQTT configuration is not set.") }
            return
        }

        if (currentState.isLoading && !currentState.isConnected) return // 如果正在連接中，防止重複操作

        _uiState.update { it.copy(isLoading = true, operationErrorText = null) }

        if (currentState.isConnected) {
            mqttManager.disconnect()
            // connectionState observer 將處理 isConnected = false, isLoading = false, 以及重置相關狀態
        } else {
            if (configToUse == null) { // 理論上不應該發生，因為前面有檢查
                _uiState.update { it.copy(isLoading = false, operationErrorText = "MQTT configuration is missing for connection.") }
                return
            }
            val success = mqttManager.connect(configToUse)
            if (!success) { // 如果 connect 方法能同步返回連接失敗
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        operationErrorText = "Failed to initiate connection to MQTT broker."
                    )
                }
            }
            // 如果 connect 是異步的，connectionState observer 會處理 isLoading = false
        }
    }

    private fun handleResetTrafficStats() {
        mqttManager.resetTrafficStats()
        _uiState.update {
            it.copy(
                sentMessagesByTopic = emptyMap(),
                receivedMessagesByTopic = emptyMap(),
                totalSentFormatted = "0 Bytes", // 手動重置顯示的統計數據
                totalReceivedFormatted = "0 Bytes",
                operationErrorText = null
            )
        }
    }

    private fun handleSelectRole(newRole: Role) {
        val oldRole = _uiState.value.selectedRole
        if (oldRole == newRole) {
            _uiState.update { it.copy(roleDropdownExpanded = false) } // 僅關閉下拉菜單
            return
        }

        _uiState.update { currentState ->
            currentState.copy(
                selectedRole = newRole,
                roleDropdownExpanded = false,
                operationErrorText = null,
                activeSubscribedTopic = "", // 角色改變，清空活動訂閱
                // subscribeTopicDisplay 和 publishTopicDisplay 將由 updateDisplayTopics 更新
            )
        }

        currentSubscriptionJob?.cancel() // 如果角色改變，取消之前的訂閱
        currentSubscriptionJob = null

        // 使用新的角色和已確認的 base topic 更新主題顯示
        updateDisplayTopics(newRole, _uiState.value.baseTopic, _uiState.value.isBaseTopicConfirmed)
    }

    private fun updateDisplayTopics(role: Role, baseTopic: String, isBaseTopicConfirmed: Boolean) {
        if (!isBaseTopicConfirmed || baseTopic.isBlank()) {
            _uiState.update { it.copy(subscribeTopicDisplay = "", publishTopicDisplay = "", activeSubscribedTopic = "") }
            return
        }
        // ENDPOINT_ONE 發布到 baseTopic/endpoint_one_to_endpoint_two, 訂閱 baseTopic/endpoint_two_to_endpoint_one
        // ENDPOINT_TWO 發布到 baseTopic/endpoint_two_to_endpoint_one, 訂閱 baseTopic/endpoint_one_to_endpoint_two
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

    // ==================== 修改後的 handleSubscribeToTopic ====================
    private fun handleSubscribeToTopic() {
        currentSubscriptionJob?.cancel() // 先取消可能存在的舊訂閱任務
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
        // 允許重新訂閱，即使 activeSubscribedTopic == topicToSubscribe，以處理可能的訂閱丟失情況
        // 但UI按鈕的啟用邏輯可以阻止用戶在已訂閱時重複點擊，若不需要此行為則移除下方if判斷
        // if (currentState.activeSubscribedTopic == topicToSubscribe && !topicToSubscribe.isBlank()) {
        //     _uiState.update { it.copy(operationErrorText = "Already actively subscribed to this topic.") }
        //     return
        // }

        _uiState.update { it.copy(isLoading = true, operationErrorText = null) } // 開始訂閱，設置isLoading

        currentSubscriptionJob = viewModelScope.launch {
            var subscriptionSetupSuccessful = false
            try {
                Log.i("MainViewModel", "Attempting to subscribe to: $topicToSubscribe")

                // **核心修改點：假設訂閱請求發送成功，立即更新UI狀態**
                // 這裡的假設是 MqttManager.subscribe() 本身如果無法發起訂閱（例如參數錯誤），會拋出異常。
                // 實際的MQTT訂閱成功確認（SUBACK）是由底層庫處理的。
                // 更新UI，讓用戶知道操作已提交，並且可以進行後續操作。
                _uiState.update {
                    it.copy(
                        activeSubscribedTopic = topicToSubscribe, // 樂觀地設置活動訂閱主題
                        isLoading = false // !!! 立即設置isLoading為false !!!
                    )
                }
                subscriptionSetupSuccessful = true // 標記訂閱設置已嘗試

                // 開始收集消息
                mqttManager.subscribe(topicToSubscribe, MqttQos.AT_LEAST_ONCE)
                    .distinctUntilChanged() // 避免重複處理相同的消息對象
                    .catch { e -> // Flow 收集過程中的錯誤
                        Log.e("Subscription flow error for $topicToSubscribe: ${e.message}", e)
                        _uiState.update {
                            it.copy(
                                operationErrorText = "Subscription error: ${e.message ?: "Unknown error"}",
                                // isLoading 已在前面設置為 false，或者由 finally 處理
                                // 如果錯誤發生在樂觀設置 activeSubscribedTopic 之後，則清除它
                                activeSubscribedTopic = if (it.activeSubscribedTopic == topicToSubscribe) "" else it.activeSubscribedTopic
                            )
                        }
                    }
                    .collect { message -> // 成功收到消息
                        Log.d("MainViewModel", "Message received on $topicToSubscribe: $message from ${Thread.currentThread().name}")
                        _uiState.update { current ->
                            val currentList = current.receivedMessagesByTopic[topicToSubscribe] ?: emptyList()
                            val newList = (listOf(message) + currentList).take(50) // 新消息加到列表頭部
                            val updatedMap = current.receivedMessagesByTopic.toMutableMap()
                            updatedMap[topicToSubscribe] = newList
                            current.copy(
                                receivedMessagesByTopic = updatedMap
                                // activeSubscribedTopic 和 isLoading 已在前面或 collect 之前設置
                            )
                        }
                    }
            } catch (e: Exception) { // MqttManager.subscribe() 或其他同步代碼塊拋出的異常
                Log.e( "Error initiating subscription to $topicToSubscribe: ${e.message}", e)
                _uiState.update {
                    it.copy(
                        isLoading = false, // 確保isLoading為false
                        operationErrorText = "Failed to initiate subscription: ${e.message ?: "Unknown error"}",
                        activeSubscribedTopic = "" // 訂閱啟動失敗，清空活動主題
                    )
                }
            } finally {
                // 無論成功失敗，如果 coroutine 結束時 isLoading 仍為 true（理論上不應該，因為前面已設置），則強制設為 false
                if (_uiState.value.isLoading) {
                    Log.w("MainViewModel", "Subscription job for $topicToSubscribe ended (finally), but isLoading was still true. Forcing to false.")
                    _uiState.update { it.copy(isLoading = false) }
                }
                // 如果訂閱設置（非flow收集）失敗，並且 activeSubscribedTopic 被樂觀設置了，則清除它
                if (!subscriptionSetupSuccessful && _uiState.value.activeSubscribedTopic == topicToSubscribe) {
                    _uiState.update { it.copy(activeSubscribedTopic = "") }
                }
                Log.d("MainViewModel", "Subscription job for $topicToSubscribe finished.")
            }
        }
    }
    // =====================================================================

    private suspend fun handleSendMessage() {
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
            _uiState.update { it.copy(operationErrorText = "Publish topic not set. Configure Role and Base Topic.") }
            return
        }
        if (currentState.messageToSend.isBlank()) {
            _uiState.update { it.copy(operationErrorText = "Message is empty.") }
            return
        }
        // **重要**：發送消息前，確認 activeSubscribedTopic 是否為空。
        // 這是一個業務邏輯，如果應用允許在未訂閱任何東西時發送消息，可以移除此判斷。
        // 但通常情況下，用戶會期望在訂閱後才能與對方通信。
        if (currentState.activeSubscribedTopic.isBlank() && currentState.subscribeTopicDisplay.isNotBlank()) {
            _uiState.update { it.copy(operationErrorText = "Not actively subscribed. Please subscribe first.") }
            return
        }


        // _uiState.update { it.copy(isLoading = true) } // 如果發送消息是耗時操作，可以考慮單獨的loading狀態

        try {
            Log.d("MainViewModel", "Sending message: '${currentState.messageToSend}' to topic '$topicToPublish'")
            mqttManager.publish(topicToPublish, currentState.messageToSend, MqttQos.AT_LEAST_ONCE)
            _uiState.update { current ->
                val currentSentList = current.sentMessagesByTopic[topicToPublish] ?: emptyList()
                val newSentList = (listOf(currentState.messageToSend) + currentSentList).take(50)
                val updatedSentMap = current.sentMessagesByTopic.toMutableMap()
                updatedSentMap[topicToPublish] = newSentList
                current.copy(
                    messageToSend = "", // 清空已發送的消息輸入框
                    sentMessagesByTopic = updatedSentMap,
                    // isLoading = false, // 如果為發送消息設置了isLoading
                    operationErrorText = null
                )
            }
        } catch (e: Exception) {
            Log.e("Send message error to topic $topicToPublish: ${e.message}", e)
            _uiState.update {
                it.copy(
                    // isLoading = false, // 如果為發送消息設置了isLoading
                    operationErrorText = "Failed to send message: ${e.message}"
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        Log.d("MainViewModel", "onCleared called, cleaning up MqttManager.")
        collectMqttStatsJob?.cancel()
        currentSubscriptionJob?.cancel()
        mqttManager.cleanup() // 確保 MqttManager 的資源得到釋放
    }
}