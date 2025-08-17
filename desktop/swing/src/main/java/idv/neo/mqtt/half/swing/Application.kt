package idv.neo.mqtt.half.swing

import idv.neo.mqtt.half.duplex.ui.MainIntent
import idv.neo.protocol.communication.MqttConfig
import idv.neo.protocol.communication.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.swing.Swing
import java.awt.Color
import java.awt.Dimension
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.awt.event.ItemEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTextField
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.event.DocumentEvent
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel
import kotlinx.coroutines.flow.launchIn
import javax.swing.*

fun main() = SwingUtilities.invokeLater {
    createAndShowGUI()
}


// Helper to keep track of tree nodes for topics
val sentTopicNodes = mutableMapOf<String, DefaultMutableTreeNode>()
val receivedTopicNodes = mutableMapOf<String, DefaultMutableTreeNode>()

private fun createAndShowGUI() {
    val frame = JFrame("MQTT Relay")
    frame.defaultCloseOperation = JFrame.DO_NOTHING_ON_CLOSE // Handle close manually


    val swingViewModel = SwingMqttViewModel()

    // --- UI Components ---
    val connectionStatusTextLabel = JLabel("Disconnected")
    val loadingIndicator = JProgressBar().apply {
        isIndeterminate = false
        isVisible = false
        preferredSize = Dimension(100, 20)
    }

    val totalSentLabel = JLabel("Sent: 0 Bytes")
    val totalReceivedLabel = JLabel("Received: 0 Bytes")

    val connectButton = JButton("Connect")
    val resetStatsButton = JButton("Reset Stats")

    val baseTopicField = JTextField("payment", 20)
    val confirmBaseTopicButton = JButton("Confirm")

    val roleComboBox = JComboBox(Role.entries.toTypedArray()).apply {
        selectedItem = Role.ENDPOINT_ONE
        prototypeDisplayValue = Role.ENDPOINT_TWO // To ensure preferred size is adequate
    }
    val subscribeButton = JButton("Subscribe")

    val subscribeTopicDisplayField = JTextField("N/A", 25).apply { isEditable = false; background = UIManager.getColor("TextField.disabledBackground") }
    val publishTopicDisplayField = JTextField("N/A", 25).apply { isEditable = false; background = UIManager.getColor("TextField.disabledBackground") }
    val activeSubscribedTopicField = JTextField("N/A", 25).apply { isEditable = false; background = UIManager.getColor("TextField.disabledBackground") }


    val messageToSendField = JTextField(30)
    val sendMessageButton = JButton("Send Message")

    // --- Message Display using JTree ---
    val receivedRootNode = DefaultMutableTreeNode("Received Messages")
    val receivedTreeModel = DefaultTreeModel(receivedRootNode)
    val receivedMessagesTree = JTree(receivedTreeModel).apply {
        showsRootHandles = true // To show expand/collapse handles for topics
        isRootVisible = false // Don't show the "Received Messages" root, only topics
        selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION // Optional
    }

    val sentRootNode = DefaultMutableTreeNode("Sent Messages")
    val sentTreeModel = DefaultTreeModel(sentRootNode)
    val sentMessagesTree = JTree(sentTreeModel).apply {
        showsRootHandles = true
        isRootVisible = false
        selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
    }

    // --- Layout ---
    val mainPanel = JPanel(GridBagLayout())
    mainPanel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    val gbc = GridBagConstraints().apply {
        insets = Insets(3, 5, 3, 5)
        anchor = GridBagConstraints.WEST
        fill = GridBagConstraints.HORIZONTAL
        weightx = 0.0
    }

    // Row 0: Status & Loading
    gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(JLabel("Status:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
    mainPanel.add(connectionStatusTextLabel, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE; gbc.anchor = GridBagConstraints.EAST;
    mainPanel.add(loadingIndicator, gbc)
    gbc.anchor = GridBagConstraints.WEST; // Reset anchor

    // Row 1: Traffic Stats
    gbc.gridy++; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.5; gbc.fill = GridBagConstraints.HORIZONTAL;
    mainPanel.add(totalSentLabel, gbc)
    gbc.gridx = 1; gbc.gridwidth = 2;
    mainPanel.add(totalReceivedLabel, gbc)

    // Row 2: Connect/Disconnect, Reset Stats
    gbc.gridy++; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(connectButton, gbc)
    gbc.gridx = 1;
    mainPanel.add(resetStatsButton, gbc)


    // Row 3: Base Topic Input and Confirm Button
    gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(JLabel("Base Topic:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
    mainPanel.add(baseTopicField, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(confirmBaseTopicButton, gbc)


    // Row 4: Role Selector and Subscribe Button
    gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(JLabel("Role:"), gbc)
    gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
    mainPanel.add(roleComboBox, gbc)
    gbc.gridx = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
    mainPanel.add(subscribeButton, gbc)

    // Row 5: Topic Displays
    gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
//    mainPanel.add(JLabel("Subscribing to:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
//    mainPanel.add(subscribeTopicDisplayField, gbc)

    gbc.gridy++; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
//    mainPanel.add(JLabel("Active Subscription:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
//    mainPanel.add(activeSubscribedTopicField, gbc)

    gbc.gridy++; gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE;
//    mainPanel.add(JLabel("Publishing to:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL;
//    mainPanel.add(publishTopicDisplayField, gbc)

    // Row 8: Message to Send
    gbc.gridy++; // Increment row for the message input
    gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE; // Label "Message:"
    mainPanel.add(JLabel("Message:"), gbc)

    gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL; // Message Text Field (should span most of the width)
    mainPanel.add(messageToSendField, gbc)

    gbc.gridx = 2; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE; // Send Message Button
    mainPanel.add(sendMessageButton, gbc)
    // Reset defaults for next rows if necessary
    gbc.weightx = 0.0;
    gbc.gridwidth = 1;

    // Row 9: Labels for Message Trees
    gbc.gridy++; // Increment row for the labels
    gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.5; gbc.fill = GridBagConstraints.HORIZONTAL;
    mainPanel.add(JLabel("Sent Messages:"), gbc)
    gbc.gridx = 1; gbc.gridwidth = 2; // Make sure this spans the remaining columns correctly
    mainPanel.add(JLabel("Received Messages:"), gbc)
    gbc.gridwidth = 1; // Reset gridwidth

    // Row 10: Message Trees (Sent and Received side-by-side)
    gbc.gridy++; // New row for the trees
    gbc.weighty = 1.0; // Give vertical weight to expand
    gbc.fill = GridBagConstraints.BOTH;

    gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 0.5; // Sent messages tree on the left
    mainPanel.add(JScrollPane(sentMessagesTree), gbc)

    // To add a visual separator (Optional)
    // val separator = JSeparator(SwingConstants.VERTICAL)
    // gbc.gridx = 1; gbc.gridwidth = 1; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.VERTICAL;
    // mainPanel.add(separator, gbc)

    gbc.gridx = 1; gbc.gridwidth = 2; gbc.weightx = 0.5; // Received messages tree on the right, spanning 2 logical columns if needed
    mainPanel.add(JScrollPane(receivedMessagesTree), gbc)

    frame.contentPane.add(mainPanel)

    // --- Observe ViewModel State ---
    val uiUpdateScope = CoroutineScope(Dispatchers.Swing + SupervisorJob())

    swingViewModel.uiState
        .onEach { state ->
            frame.title = "MQTT Relay (Role: ${state.selectedRole.displayName})"
            connectionStatusTextLabel.text = state.connectionStatusText
            connectionStatusTextLabel.foreground = if (state.isConnected) Color.BLUE.darker() else Color.RED

            loadingIndicator.isIndeterminate = state.isLoading
            loadingIndicator.isVisible = state.isLoading

            totalSentLabel.text = "Sent: ${state.totalSentFormatted}"
            totalReceivedLabel.text = "Received: ${state.totalReceivedFormatted}"

            connectButton.text = if (state.isConnected) "Disconnect" else "Connect"
            connectButton.isEnabled = (!state.isLoading && state.mqttConfig != null) || state.isConnected

            baseTopicField.isEnabled = state.isConnected && !state.isBaseTopicConfirmed && !state.isLoading
            if (baseTopicField.text != state.baseTopic) baseTopicField.text = state.baseTopic

            confirmBaseTopicButton.isEnabled = state.isConnected && state.baseTopic.isNotBlank() && !state.isBaseTopicConfirmed && !state.isLoading

            roleComboBox.isEnabled = state.isConnected && state.isBaseTopicConfirmed && !state.isLoading
            if (roleComboBox.selectedItem != state.selectedRole) roleComboBox.selectedItem = state.selectedRole

            subscribeTopicDisplayField.text = if (state.subscribeTopicDisplay.isNotBlank()) state.subscribeTopicDisplay else "N/A"
            publishTopicDisplayField.text = if (state.publishTopicDisplay.isNotBlank()) state.publishTopicDisplay else "N/A"
            activeSubscribedTopicField.text = if (state.activeSubscribedTopic.isNotBlank()) "Active: ${state.activeSubscribedTopic}" else "N/A"

            subscribeButton.isEnabled = state.isConnected &&
                    state.isBaseTopicConfirmed &&
                    state.subscribeTopicDisplay.isNotBlank() &&
                    (state.activeSubscribedTopic != state.subscribeTopicDisplay) &&
                    !state.isLoading
            subscribeButton.text = if (state.activeSubscribedTopic == state.subscribeTopicDisplay && state.subscribeTopicDisplay.isNotBlank()) "Subscribed" else "Subscribe"

            messageToSendField.isEnabled = state.isConnected && state.isBaseTopicConfirmed && state.publishTopicDisplay.isNotBlank() && !state.isLoading && state.activeSubscribedTopic.isNotBlank()
            if (messageToSendField.text != state.messageToSend && !messageToSendField.hasFocus()) {
                messageToSendField.text = state.messageToSend
            }

            sendMessageButton.isEnabled = state.isConnected && state.isBaseTopicConfirmed && state.publishTopicDisplay.isNotBlank() && state.messageToSend.isNotBlank() && !state.isLoading && state.activeSubscribedTopic.isNotBlank()

            // --- Update JTree for Received Messages ---
            updateMessageTree(state.receivedMessagesByTopic, receivedRootNode, receivedTreeModel, receivedTopicNodes, receivedMessagesTree)

            // --- Update JTree for Sent Messages ---
            updateMessageTree(state.sentMessagesByTopic, sentRootNode, sentTreeModel, sentTopicNodes, sentMessagesTree)


            state.operationErrorText?.let {
                JOptionPane.showMessageDialog(frame, it, "Error", JOptionPane.ERROR_MESSAGE)
                swingViewModel.processIntent(MainIntent.ClearOperationError)
            }
        }
        .launchIn(uiUpdateScope)

    // --- Event Listeners ---
    connectButton.addActionListener {
        if (!swingViewModel.uiState.value.isConnected && swingViewModel.uiState.value.mqttConfig == null) {
            val platformConfig = getPlatformMqttConfig()
            if (platformConfig != null) {
                swingViewModel.setMqttConfig(platformConfig)
                swingViewModel.processIntent(MainIntent.ConnectOrDisconnect)
            } else {
                JOptionPane.showMessageDialog(frame, "MQTT Configuration is not available. Please check `getPlatformMqttConfig()`.", "Config Error", JOptionPane.ERROR_MESSAGE)
            }
        } else {
            swingViewModel.processIntent(MainIntent.ConnectOrDisconnect)
        }
    }

    resetStatsButton.addActionListener {
        swingViewModel.processIntent(MainIntent.ResetTrafficStats)
        // Also clear the tree nodes maps and refresh trees
        sentTopicNodes.clear()
        receivedTopicNodes.clear()
        sentRootNode.removeAllChildren()
        receivedRootNode.removeAllChildren()
        sentTreeModel.reload()
        receivedTreeModel.reload()
    }

    baseTopicField.document.addDocumentListener(object : SimpleDocumentListener {
        override fun update(e: DocumentEvent?) {
            swingViewModel.processIntent(MainIntent.UpdateBaseTopic(baseTopicField.text))
        }
    })

    confirmBaseTopicButton.addActionListener {
        swingViewModel.processIntent(MainIntent.ConfirmBaseTopic)
    }

    roleComboBox.addItemListener { e ->
        if (e.stateChange == ItemEvent.SELECTED) {
            val selectedRole = e.item as Role
            if (selectedRole != swingViewModel.uiState.value.selectedRole) {
                swingViewModel.processIntent(MainIntent.SelectRole(selectedRole))
            }
        }
    }

    subscribeButton.addActionListener {
        swingViewModel.processIntent(MainIntent.SubscribeToTopic)
    }

    messageToSendField.document.addDocumentListener(object : SimpleDocumentListener {
        override fun update(e: DocumentEvent?) {
            swingViewModel.processIntent(MainIntent.UpdateMessageToSend(messageToSendField.text))
        }
    })

    sendMessageButton.addActionListener {
        swingViewModel.processIntent(MainIntent.SendMessage)
    }


    frame.addWindowListener(object : WindowAdapter() {
        override fun windowClosing(e: WindowEvent?) {
            swingViewModel.onCleanup()
            uiUpdateScope.cancel()
            frame.dispose()
            System.exit(0)
        }
    })

    // --- Finalize Frame ---
    frame.pack()
    // Adjusted minimum size to better accommodate side-by-side trees
    frame.minimumSize = Dimension(850, 700)
    frame.setLocationRelativeTo(null)
    frame.isVisible = true

    if (swingViewModel.uiState.value.mqttConfig == null) {
        getPlatformMqttConfig()?.let { config ->
            swingViewModel.setMqttConfig(config)
        }
    }
}

private fun updateMessageTree(
    messagesByTopic: Map<String, List<String>>,
    rootNode: DefaultMutableTreeNode,
    treeModel: DefaultTreeModel,
    topicNodesMap: MutableMap<String, DefaultMutableTreeNode>,
    tree: JTree
) {
    val expandedPaths = tree.selectionPaths?.toList() ?: emptyList() // Save expanded state (simple version)

    // Efficient update: Only modify nodes if data has changed significantly.
    // A more robust approach would be to diff, but for now, clear and rebuild if structure changes.
    // However, to keep expanded nodes, we'll try to be more surgical.

    val currentTopicsInTree = topicNodesMap.keys.toSet()
    val newTopics = messagesByTopic.keys

    // Remove topics no longer present
    (currentTopicsInTree - newTopics).forEach { topicToRemove ->
        topicNodesMap[topicToRemove]?.let { node ->
            treeModel.removeNodeFromParent(node)
        }
        topicNodesMap.remove(topicToRemove)
    }

    messagesByTopic.forEach { (topic, messages) ->
        val topicNode = topicNodesMap.getOrPut(topic) {
            val newNode = DefaultMutableTreeNode(topic)
            // Insert in sorted order if desired, or just add
            // For simplicity, just add to root for now.
            // Consider maintaining alphabetical order of topic nodes.
            var insertionPoint = rootNode.childCount
            for (i in 0 until rootNode.childCount) {
                val child = rootNode.getChildAt(i) as DefaultMutableTreeNode
                if ((child.userObject as String).compareTo(topic, ignoreCase = true) > 0) {
                    insertionPoint = i
                    break
                }
            }
            treeModel.insertNodeInto(newNode, rootNode, insertionPoint)
            newNode
        }

        // Update messages under this topic node
        // More efficient would be to diff messages, but for now, clear and add
        val existingMessageNodes = topicNode.children().asSequence().map { (it as DefaultMutableTreeNode).userObject as String }.toSet()
        val newMessagesSet = messages.toSet()

        if (existingMessageNodes != newMessagesSet || topicNode.childCount != messages.size) {
            topicNode.removeAllChildren()
            messages.reversed().forEach { msg -> // Add newest first at the top of the topic node
                treeModel.insertNodeInto(DefaultMutableTreeNode(msg), topicNode, 0)
            }
            treeModel.nodeStructureChanged(topicNode) // Notify model of changes to this specific topic
        }
    }
    // treeModel.reload(rootNode) // Broader reload if granular updates are too complex

    // Restore expanded paths (basic attempt, might need refinement for dynamic content)
    expandedPaths.forEach { path ->
        tree.expandPath(path)
    }
    // Ensure newly added topic nodes are visible and potentially expanded
    newTopics.forEach { topic ->
        topicNodesMap[topic]?.let { tree.expandPath(TreePath(it.path)) }
    }
}

fun getPlatformMqttConfig(): MqttConfig {
    return MqttConfig(
        host = "a4773b5e72ae4f9fa90ae9b8fe8cf34e.s1.eu.hivemq.cloud",
        port = 8883,
        username = "SDK_DEMO_TH_2",
        password = "m7W\$4530@uVy".toByteArray(),
        clientIdPrefix = "jvm-kmp-client",
        useSsl = true
    )
}