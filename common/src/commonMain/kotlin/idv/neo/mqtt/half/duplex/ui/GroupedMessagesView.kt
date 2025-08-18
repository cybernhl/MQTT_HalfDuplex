package idv.neo.mqtt.half.duplex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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