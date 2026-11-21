package com.tripqot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun AiChatScreen(vm: AppViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .imePadding(),
    ) {
        Text(
            text = "tripqot AIアドバイザー",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "行き先と目的を入力すると、AIが旅の提案をします。",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        if (vm.messages.isEmpty()) {
            StartForm(onSubmit = { d, p -> vm.askFirst(d, p) })
        } else {
            Conversation(vm, Modifier.weight(1f))
        }

        vm.chatError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        if (vm.chatBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.width(20.dp))
                Text("AIが考えています…", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (vm.messages.isNotEmpty()) {
            FollowUpInput(enabled = !vm.chatBusy, onSend = { vm.askFollowUp(it) })
            TextButton(onClick = { vm.resetChat() }) { Text("新しい相談を始める") }
        }
    }
}

@Composable
private fun StartForm(onSubmit: (String, String) -> Unit) {
    var destination by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = destination,
            onValueChange = { destination = it },
            label = { Text("行き先（例: 京都）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = purpose,
            onValueChange = { purpose = it },
            label = { Text("目的（例: 紅葉を見たい）") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onSubmit(destination, purpose) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("AIに相談する")
        }
    }
}

@Composable
private fun Conversation(vm: AppViewModel, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) {
            listState.animateScrollToItem(vm.messages.size - 1)
        }
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(vm.messages) { message ->
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = if (message.fromUser) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(0.9f),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (message.fromUser) "あなた" else "AIアドバイザー",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(text = message.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowUpInput(enabled: Boolean, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("続けて質問する") },
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                if (text.isNotBlank()) {
                    onSend(text)
                    text = ""
                }
            },
            enabled = enabled && text.isNotBlank(),
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Icon(Icons.Filled.Send, contentDescription = "送信")
        }
    }
}
