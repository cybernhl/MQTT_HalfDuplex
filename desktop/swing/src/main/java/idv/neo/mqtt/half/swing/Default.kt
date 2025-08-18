package idv.neo.mqtt.half.swing

import java.awt.*
import javax.swing.*
import com.hivemq.client.mqtt.datatypes.MqttQos
import idv.neo.protocol.communication.MqttManager
import idv.neo.protocol.communication.Role
import kotlinx.coroutines.*
import kotlinx.coroutines.swing.Swing
import java.awt.Dimension
import java.awt.event.ItemEvent
import javax.swing.text.DefaultCaret

fun main() = SwingUtilities.invokeLater {
    createAndShowGUI()
}
private fun createAndShowGUI() {
    val frame = JFrame("MQTT Relay - Java Swing")
    frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
    frame.setSize(800, 600)

    val mqttManager = MqttManager() // 来自 shared 模块
    val uiScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Swing + kotlinx.coroutines.SupervisorJob()) // Swing EDT上的协程作用域

    // --- UI Components ---
    val statusLabel = JLabel("Status: Disconnected")
    val roleComboBox = JComboBox(Role.entries.toTypedArray()) // 使用 MqttConfig 中的 Role
    val sentBytesLabel = JLabel("Sent: 0 Bytes")
    val receivedBytesLabel = JLabel("Received: 0 Bytes")
    val connectButton = JButton("Connect")
    val resetButton = JButton("Reset Stats")
    val subscribeTopicField = JTextField("N/A (Not Connected)", 30).apply { isEditable = false }
    val messageToSendField = JTextField(30)
    val sendButton = JButton("Send Message")
    val sentMessagesArea = JTextArea(10, 35).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        (caret as DefaultCaret).updatePolicy = DefaultCaret.ALWAYS_UPDATE // Auto-scroll
    }
    val receivedMessagesArea = JTextArea(10, 35).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        (caret as DefaultCaret).updatePolicy = DefaultCaret.ALWAYS_UPDATE // Auto-scroll
    }

    // --- State Variables (Not Compose State, but traditional variables) ---
    var isConnected = false
    var selectedRole = roleComboBox.selectedItem as Role
    var currentSubscribeTopic = ""
    var currentPublishTopic = ""
    var currentSubscriptionJob: kotlinx.coroutines.Job? = null

    // --- Helper function to update topics based on role and connection ---
    fun updateTopics() {
        if (isConnected) {
            val baseTopic = "payment"
            when (selectedRole) {
                Role.ENDPOINT_ONE -> {
                    currentSubscribeTopic = "$baseTopic/${Role.ENDPOINT_ONE.value}"
                    currentPublishTopic = "$baseTopic/${Role.ENDPOINT_TWO.value}"
                }
                Role.ENDPOINT_TWO -> {
                    currentSubscribeTopic = "$baseTopic/${Role.ENDPOINT_TWO.value}"
                    currentPublishTopic = "$baseTopic/${Role.ENDPOINT_ONE.value}"
                }
            }
            subscribeTopicField.text = currentSubscribeTopic
            sendButton.text = "Send to $currentPublishTopic"
        } else {
            currentSubscribeTopic = "N/A (Not Connected)"
            currentPublishTopic = ""
            subscribeTopicField.text = currentSubscribeTopic
            sendButton.text = "Send Message"
        }
        sendButton.isEnabled = isConnected && messageToSendField.text.isNotBlank() && currentPublishTopic.isNotBlank()
        roleComboBox.isEnabled = isConnected // Or always enabled, with logic to resubscribe
    }


    // --- MQTT Callbacks and UI Updates ---
    uiScope.launch {
        mqttManager.connectionState.collect { connected ->
            isConnected = connected
            statusLabel.text = "Status: ${if (connected) "Connected" else "Disconnected"}"
            connectButton.text = if (connected) "Disconnect" else "Connect"
            updateTopics() // Update topics when connection state changes

            if (connected) {
                // Cancel previous subscription if any
                currentSubscriptionJob?.cancel()
                currentSubscriptionJob = launch { // Launch new subscription
                    if (currentSubscribeTopic.isNotBlank()) {
                        try {
                            mqttManager.subscribe(currentSubscribeTopic, MqttQos.AT_LEAST_ONCE)
                                .collect { message ->
                                    receivedMessagesArea.append("RECV ($currentSubscribeTopic): $message\n")
                                }
                        } catch (e: Exception) {
                            receivedMessagesArea.append("ERROR Subscribing to $currentSubscribeTopic: ${e.message}\n")
                        }
                    }
                }
            } else {
                currentSubscriptionJob?.cancel()
                currentSubscriptionJob = null
                subscribeTopicField.text = "N/A (Not Connected)"
            }
        }
    }

    uiScope.launch {
        mqttManager.totalBytesSentFormatted.collect { sentBytesLabel.text = "Sent: $it" }
    }
    uiScope.launch {
        mqttManager.totalBytesReceivedFormatted.collect { receivedBytesLabel.text = "Received: $it" }
    }


    // --- Event Listeners ---
    roleComboBox.addItemListener { e ->
        if (e.stateChange == ItemEvent.SELECTED) {
            selectedRole = e.item as Role
            // If connected, changing role should trigger re-subscription
            if (isConnected) {
                updateTopics() // This will change currentSubscribeTopic
                currentSubscriptionJob?.cancel() // Cancel old
                currentSubscriptionJob = uiScope.launch { // Start new
                    if (currentSubscribeTopic.isNotBlank()) {
                        try {
                            // Clear previous messages for the old topic if desired
                            // receivedMessagesArea.text = "" // Or more sophisticated clearing
                            mqttManager.subscribe(currentSubscribeTopic, MqttQos.AT_LEAST_ONCE)
                                .collect { message ->
                                    receivedMessagesArea.append("RECV ($currentSubscribeTopic): $message\n")
                                }
                        } catch (ex: Exception) {
                            receivedMessagesArea.append("ERROR Subscribing to $currentSubscribeTopic: ${ex.message}\n")
                        }
                    }
                }
            }
        }
    }

    connectButton.addActionListener {
        uiScope.launch {
            if (isConnected) {
                mqttManager.disconnect()
            } else {
                // Ensure MqttConfig is available for Swing.
                // You might need a getPlatformMqttConfig() for swing or use a default.
                // For simplicity, let's assume getDebugMqttConfig() or similar exists.
                val config = getPlatformMqttConfig() // Needs to be defined
                val success = mqttManager.connect(config)
                if (!success) {
                    statusLabel.text = "Status: Failed to connect"
                }
            }
        }
    }

    resetButton.addActionListener {
        mqttManager.resetTrafficStats()
        sentMessagesArea.text = ""
        receivedMessagesArea.text = ""
        // Log.i() is not available directly, use println or a Swing logger
        println("Swing: Traffic statistics have been reset.")
    }

    sendButton.addActionListener {
        val message = messageToSendField.text
        if (message.isNotBlank() && currentPublishTopic.isNotBlank() && isConnected) {
            uiScope.launch {
                try {
                    mqttManager.publish(currentPublishTopic, message, MqttQos.AT_LEAST_ONCE)
                    sentMessagesArea.append("SENT ($currentPublishTopic): $message\n")
                    messageToSendField.text = "" // Clear after sending
                } catch (e: Exception) {
                    sentMessagesArea.append("ERROR Publishing to $currentPublishTopic: ${e.message}\n")
                }
            }
        }
    }
    sendButton.isEnabled = false // Initially disabled

    messageToSendField.addCaretListener { // Enable send button only if text is present and connected
        sendButton.isEnabled = isConnected && messageToSendField.text.isNotBlank() && currentPublishTopic.isNotBlank()
    }


    // --- Layout ---
    // Top Panel: Status, Role, Connect, Reset
    val topPanel = JPanel(GridLayout(2, 2, 5, 5)) // 2 rows, 2 cols
    val statusRolePanel = JPanel(FlowLayout(FlowLayout.LEFT))
    statusRolePanel.add(statusLabel)
    statusRolePanel.add(JLabel("Role:"))
    statusRolePanel.add(roleComboBox)
    topPanel.add(statusRolePanel)

    val connectResetPanel = JPanel(FlowLayout(FlowLayout.LEFT))
    connectResetPanel.add(connectButton)
    connectResetPanel.add(resetButton)
    topPanel.add(connectResetPanel)


    // Info Panel: Traffic, Subscribe Topic
    val infoPanel = JPanel(GridLayout(1, 2, 5, 5)) // 1 row, 2 cols for broader sections
    val trafficPanel = JPanel(FlowLayout(FlowLayout.LEFT))
    trafficPanel.add(sentBytesLabel)
    trafficPanel.add(Box.createRigidArea(Dimension(20, 0))) // Spacer
    trafficPanel.add(receivedBytesLabel)
    infoPanel.add(trafficPanel)

    val subscribePanel = JPanel(FlowLayout(FlowLayout.LEFT))
    subscribePanel.add(JLabel("Subscribing to:"))
    subscribePanel.add(subscribeTopicField)
    infoPanel.add(subscribePanel)

    topPanel.add(infoPanel) // Add info as a second row in topPanel for better organization

    // Message Input Panel
    val inputPanel = JPanel(FlowLayout(FlowLayout.LEFT))
    inputPanel.add(JLabel("Message:"))
    inputPanel.add(messageToSendField)
    inputPanel.add(sendButton)

    // Messages Display Panel
    val messagesPanel = JPanel(GridLayout(1, 2, 10, 0)) // 1 row, 2 columns for sent/received
    messagesPanel.add(JScrollPane(sentMessagesArea).apply {
        verticalScrollBarPolicy = JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    })
    messagesPanel.add(JScrollPane(receivedMessagesArea).apply {
        verticalScrollBarPolicy = JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    })

    // Main Panel combining all sections
    val mainPanel = JPanel(BorderLayout(0, 10))
    mainPanel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    mainPanel.add(topPanel, BorderLayout.NORTH)
    mainPanel.add(inputPanel, BorderLayout.CENTER)
    mainPanel.add(messagesPanel, BorderLayout.SOUTH)


    frame.contentPane.add(mainPanel)
    frame.pack() // Adjust frame size to fit components
    frame.setLocationRelativeTo(null) // Center on screen
    frame.isVisible = true

    // Initialize UI state
    updateTopics()
}