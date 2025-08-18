package idv.neo.mqtt.half.swing

import java.awt.*
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel
import com.hivemq.client.mqtt.datatypes.MqttQos
import idv.neo.protocol.communication.MqttManager
import idv.neo.protocol.communication.Role
import kotlinx.coroutines.*
import kotlinx.coroutines.swing.Swing
import java.awt.Dimension
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.event.ItemEvent
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.tree.DefaultTreeModel

fun main() = SwingUtilities.invokeLater {
    createAndShowGUI()
}

// Helper to keep track of tree nodes for topics
private val sentTopicNodes = mutableMapOf<String, DefaultMutableTreeNode>()
private val receivedTopicNodes = mutableMapOf<String, DefaultMutableTreeNode>()

private fun createAndShowGUI() {
    val frame = JFrame("MQTT Relay") // Initial title
    frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE

    val mqttManager = MqttManager()
    val uiScope = CoroutineScope(Dispatchers.Swing + SupervisorJob())

    // --- UI Components ---
    val statusLabel = JLabel("Status: Disconnected")
    val roleComboBox = JComboBox(Role.entries.toTypedArray()).apply {
        prototypeDisplayValue = Role.ENDPOINT_TWO
    }

    val sentBytesLabel = JLabel("Sent: 0 Bytes")
    val receivedBytesLabel = JLabel("Received: 0 Bytes")
    val connectButton = JButton("Connect")
    val resetButton = JButton("Reset Stats")
    val subscribeTopicField = JTextField("N/A", 25).apply { isEditable = false }
    val messageToSendField = JTextField(30)
    val sendButton = JButton("Send Message")

    // --- Tree for Messages ---
    // Sent Messages Tree
    val sentRootNode = DefaultMutableTreeNode("Sent Messages Log")
    val sentTreeModel = DefaultTreeModel(sentRootNode)
    val sentMessagesTree = JTree(sentTreeModel).apply {
        showsRootHandles = true
        isRootVisible = false // Don't show "Sent Messages Log" itself unless desired
        selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
    }

    // Received Messages Tree
    val receivedRootNode = DefaultMutableTreeNode("Received Messages Log")
    val receivedTreeModel = DefaultTreeModel(receivedRootNode)
    val receivedMessagesTree = JTree(receivedTreeModel).apply {
        showsRootHandles = true
        isRootVisible = false // Don't show "Received Messages Log"
        selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
    }


    // --- State Variables ---
    var isConnected = false
    var selectedRole = roleComboBox.selectedItem as Role
    var currentSubscribeTopic = ""
    var currentPublishTopic = ""
    var currentSubscriptionJob: Job? = null

    fun updateFrameTitle() {
        frame.title = "MQTT Relay (Role: ${selectedRole.displayName})"
    }
    updateFrameTitle() // Initial title set

    fun addMessageToTree(treeModel: DefaultTreeModel, rootNode: DefaultMutableTreeNode, topicNodesMap: MutableMap<String, DefaultMutableTreeNode>, topic: String, message: String, isSent: Boolean) {
        val topicDisplay = topic.takeLast(30) // Shorten topic for display in tree if too long
        val messagePrefix = if (isSent) "SENT" else "RECV"

        val topicNode = topicNodesMap.getOrPut(topic) {
            val newNode = DefaultMutableTreeNode(topicDisplay)
            rootNode.add(newNode)
            treeModel.nodesWereInserted(rootNode, intArrayOf(rootNode.getIndex(newNode)))
            newNode
        }

        val messageNode = DefaultMutableTreeNode("$messagePrefix: $message")
        topicNode.add(messageNode)
        treeModel.nodesWereInserted(topicNode, intArrayOf(topicNode.getIndex(messageNode)))

        // Optionally, expand the topic node when a new message arrives
        val tree = if (isSent) sentMessagesTree else receivedMessagesTree
        tree.expandPath(TreePath(topicNode.path))
        // Scroll to the new message if needed (can be more complex to implement perfectly)
        // tree.scrollPathToVisible(TreePath(messageNode.path))
    }


    fun updateTopics() {
        updateFrameTitle() // Update title when role might have changed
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
            subscribeTopicField.toolTipText = currentSubscribeTopic
            sendButton.text = "Send to ${currentPublishTopic.takeLast(20)}"
            sendButton.toolTipText = "Send to $currentPublishTopic"
        } else {
            currentSubscribeTopic = "N/A (Not Connected)"
            currentPublishTopic = ""
            subscribeTopicField.text = currentSubscribeTopic
            subscribeTopicField.toolTipText = null
            sendButton.text = "Send Message"
            sendButton.toolTipText = null
        }
        sendButton.isEnabled = isConnected && messageToSendField.text.isNotBlank() && currentPublishTopic.isNotBlank()
        roleComboBox.isEnabled = true
    }

    // --- MQTT Callbacks and UI Updates ---
    uiScope.launch {
        mqttManager.connectionState.collect { connected ->
            isConnected = connected
            statusLabel.text = "Status: ${if (connected) "Connected" else "Disconnected"}"
            connectButton.text = if (connected) "Disconnect" else "Connect"
            updateTopics()

            if (connected) {
                currentSubscriptionJob?.cancel()
                currentSubscriptionJob = launch {
                    if (currentSubscribeTopic.isNotBlank()) {
                        try {
                            addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Subscribing to $currentSubscribeTopic...", false)
                            mqttManager.subscribe(currentSubscribeTopic, MqttQos.AT_LEAST_ONCE)
                                .collect { message ->
                                    addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, currentSubscribeTopic, message, false)
                                }
                        } catch (e: Exception) {
                            addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "Error", "Subscribing to $currentSubscribeTopic: ${e.message}", false)
                        }
                    }
                }
            } else {
                currentSubscriptionJob?.cancel()
                currentSubscriptionJob = null
                if (receivedRootNode.childCount > 0) { // Add a disconnected message if there were previous messages
                    addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Disconnected. Subscription stopped.", false)
                }
            }
        }
    }
    uiScope.launch { mqttManager.totalBytesSentFormatted.collect { sentBytesLabel.text = "Sent: $it" } }
    uiScope.launch { mqttManager.totalBytesReceivedFormatted.collect { receivedBytesLabel.text = "Received: $it" } }

    // --- Event Listeners ---
    roleComboBox.addItemListener { e ->
        if (e.stateChange == ItemEvent.SELECTED) {
            val newlySelectedRole = e.item as Role
            if (selectedRole != newlySelectedRole) {
                selectedRole = newlySelectedRole
                updateTopics() // This updates frame title and currentSubscribeTopic

                // Clear old topic nodes if desired, or just let them be (they won't get new messages)
                // For simplicity, we'll let them be. New messages will go to new topic nodes.
                // Or:
                // receivedTopicNodes.clear()
                // receivedRootNode.removeAllChildren()
                // receivedTreeModel.reload()


                if (isConnected) {
                    currentSubscriptionJob?.cancel()
                    currentSubscriptionJob = uiScope.launch {
                        if (currentSubscribeTopic.isNotBlank()) {
                            try {
                                addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Switched Role. Subscribing to $currentSubscribeTopic...", false)
                                mqttManager.subscribe(currentSubscribeTopic, MqttQos.AT_LEAST_ONCE)
                                    .collect { message ->
                                        addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, currentSubscribeTopic, message, false)
                                    }
                            } catch (ex: Exception) {
                                addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "Error", "Subscribing after role switch to $currentSubscribeTopic: ${ex.message}", false)
                            }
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
                val config = getPlatformMqttConfig()
                statusLabel.text = "Status: Connecting..."
                addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Attempting to connect...", false)
                val success = mqttManager.connect(config)
                if (!success) {
                    statusLabel.text = "Status: Failed to connect"
                    addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "Error", "Failed to connect.", false)
                } else {
                    addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Connection successful (pending subscription).", false)
                }
            }
        }
    }

    resetButton.addActionListener {
        uiScope.launch {
            mqttManager.resetTrafficStats()
        }
        // Clear Trees
        sentRootNode.removeAllChildren()
        sentTopicNodes.clear()
        sentTreeModel.reload() // Notifies JTree to refresh from model

        receivedRootNode.removeAllChildren()
        receivedTopicNodes.clear()
        receivedTreeModel.reload()

        println("Swing: Traffic statistics and message trees have been reset.")
        addMessageToTree(receivedTreeModel, receivedRootNode, receivedTopicNodes, "System", "Stats and Logs Cleared.", false)

    }

    sendButton.addActionListener {
        val message = messageToSendField.text
        if (message.isNotBlank() && currentPublishTopic.isNotBlank() && isConnected) {
            uiScope.launch {
                try {
                    mqttManager.publish(currentPublishTopic, message, MqttQos.AT_LEAST_ONCE)
                    addMessageToTree(sentTreeModel, sentRootNode, sentTopicNodes, currentPublishTopic, message, true)
                    messageToSendField.text = ""
                } catch (e: Exception) {
                    addMessageToTree(sentTreeModel, sentRootNode, sentTopicNodes, "Error", "Publishing to $currentPublishTopic: ${e.message}", true)
                }
            }
        }
    }

    messageToSendField.document.addDocumentListener(object : DocumentListener {
        fun update() {
            sendButton.isEnabled = isConnected && messageToSendField.text.isNotBlank() && currentPublishTopic.isNotBlank()
        }
        override fun insertUpdate(e: DocumentEvent?) { update() }
        override fun removeUpdate(e: DocumentEvent?) { update() }
        override fun changedUpdate(e: DocumentEvent?) { update() }
    })

    // --- Layout using GridBagLayout ---
    val mainPanel = JPanel(GridBagLayout())
    val gbc = GridBagConstraints()
    mainPanel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)

    // Row 0: Status and Role
    gbc.gridx = 0; gbc.gridy = 0; gbc.anchor = GridBagConstraints.WEST; gbc.insets = Insets(2, 2, 5, 5)
    mainPanel.add(statusLabel, gbc)
    gbc.gridx = 1; mainPanel.add(roleComboBox, gbc)
    gbc.gridx = 2; gbc.anchor = GridBagConstraints.EAST; gbc.weightx = 0.1; mainPanel.add(connectButton, gbc)
    gbc.gridx = 3; gbc.weightx = 0.0; mainPanel.add(resetButton, gbc)

    // Row 1: Traffic stats
    gbc.gridx = 0; gbc.gridy = 1; gbc.anchor = GridBagConstraints.WEST; gbc.weightx = 0.0
    mainPanel.add(sentBytesLabel, gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; mainPanel.add(receivedBytesLabel, gbc)
    gbc.gridwidth = 1

    // Row 2: Subscribing to
    gbc.gridx = 0; gbc.gridy = 2; gbc.anchor = GridBagConstraints.WEST
    mainPanel.add(JLabel("Subscribing to:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 3; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0
    mainPanel.add(subscribeTopicField, gbc)
    gbc.gridwidth = 1; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0.0

    // Row 3: Message input
    gbc.gridx = 0; gbc.gridy = 3; gbc.anchor = GridBagConstraints.WEST
    mainPanel.add(JLabel("Message:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1.0
    mainPanel.add(messageToSendField, gbc)
    gbc.gridx = 3; gbc.gridwidth = 1; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0.0; gbc.anchor = GridBagConstraints.EAST
    mainPanel.add(sendButton, gbc)

    // Row 4: Message Trees
    // Sent Messages Tree
    gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.BOTH
    gbc.weightx = 0.5; gbc.weighty = 1.0
    mainPanel.add(JScrollPane(sentMessagesTree).apply {
        preferredSize = Dimension(300, 200) // Give trees a preferred size
    }, gbc)

    // Received Messages Tree
    gbc.gridx = 2; gbc.gridwidth = 2
    // fill, weightx, weighty are already set
    mainPanel.add(JScrollPane(receivedMessagesTree).apply {
        preferredSize = Dimension(300, 200) // Give trees a preferred size
    }, gbc)

    frame.contentPane.add(mainPanel)
    frame.pack()
    frame.minimumSize = Dimension(750, 550) // Adjusted minimum size
    frame.setLocationRelativeTo(null)
    frame.isVisible = true

    updateTopics() // Initialize UI state
}