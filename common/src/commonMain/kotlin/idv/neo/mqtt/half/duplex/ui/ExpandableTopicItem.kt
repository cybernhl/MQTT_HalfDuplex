package idv.neo.mqtt.half.duplex.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandableTopicItem(topic: String, messages: List<String>) {
    var expanded by remember { mutableStateOf(true) } // Default to expanded, or false as needed

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp
    ) {
        Column { // Outer column for the topic header and the message list
            ListItem(
                headlineContent = { Text(topic, style = MaterialTheme.typography.titleSmall) },
                trailingContent = {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand"
                    )
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { expanded = !expanded } // Clickable on the ListItem itself
            )

            // AnimatedVisibility for smoother expand/collapse
            AnimatedVisibility(visible = expanded) {
                if (messages.isEmpty()) {
                    Text(
                        "No messages for this topic",
                        modifier = Modifier
                            .fillMaxWidth() // Ensure it takes width
                            .padding(
                                start = 16.dp,
                                top = 8.dp, // Adjusted padding
                                bottom = 12.dp, // Adjusted padding
                                end = 16.dp
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    // Use LazyColumn for the messages
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            // Set a maximum height for the LazyColumn to prevent it from
                            // taking too much space if one topic has thousands of messages.
                            // Adjust this value based on your UI needs.
                            .heightIn(max = 300.dp) // Example: Max height of 300.dp
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    ) {
                        itemsIndexed(messages, key = { index, _ -> index }) { index, msg ->
                            Text(
                                text = msg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp), // Slightly more padding for readability
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (index < messages.size - 1) {
                                Divider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f) // Softer divider
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}