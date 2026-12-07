package com.example.chaskirider.feature.chat.ui.components

import com.example.chaskirider.feature.chat.ui.viewmodel.ChatUiState
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chaskirider.feature.chat.domain.ChatChannel
import com.example.chaskirider.feature.chat.domain.ChatMessage
import com.example.chaskirider.feature.chat.domain.ChatSenderRole
import com.example.chaskirider.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ChatDialog(
    state: ChatUiState,
    onClose: () -> Unit,
    onSelectChannel: (ChatChannel) -> Unit,
    onUpdateInputText: (String) -> Unit,
    onSpeechResult: (String) -> Unit,
    onSendMessage: () -> Unit,
    onRetry: () -> Unit = {},
    onSpeechError: (String) -> Unit = {}
) {
    if (!state.isOpen) return

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val recognizedText = matches?.firstOrNull().orEmpty()
            if (recognizedText.isNotBlank()) {
                onSpeechResult(recognizedText)
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ChatDialogContent(
            state = state,
            onClose = onClose,
            onSelectChannel = onSelectChannel,
            onUpdateInputText = onUpdateInputText,
            onStartDictation = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PE")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Dicta tu mensaje para la entrega...")
                }
                runCatching { speechLauncher.launch(intent) }.onFailure { onSpeechError("No se pudo abrir el dictado por voz.") }
            },
            onSendMessage = onSendMessage,
            onRetry = onRetry
        )
    }
}

@Composable
fun ChatDialogContent(
    state: ChatUiState,
    onClose: () -> Unit,
    onSelectChannel: (ChatChannel) -> Unit,
    onUpdateInputText: (String) -> Unit,
    onStartDictation: () -> Unit,
    onSendMessage: () -> Unit,
    onRetry: () -> Unit = {}
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .fillMaxHeight(0.9f)
            .imePadding(),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        color = BackgroundLight,
        border = BorderStroke(1.dp, BorderLight)
    ) {
        Column(Modifier.fillMaxSize()) {
            // Header con diseño limpio alineado a la UI de Perfil / ChaskiRider
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(0.dp, Color.Transparent)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(Orange.copy(alpha = 0.12f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Email,
                                    contentDescription = null,
                                    tint = Orange,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Chat del Pedido",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = "Mensajes del pedido",
                                    fontSize = 12.sp,
                                    color = TextMuted
                                )
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(32.dp)
                                .background(BackgroundLight, CircleShape)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cerrar",
                                tint = TextDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BorderLight)
                }
            }

            // Pestañas del canal (Establecimiento / Cliente)
            Surface(color = Color.White) {
                TabRow(
                    selectedTabIndex = state.activeChannel.ordinal,
                    containerColor = Color.White,
                    contentColor = Orange,
                    divider = { HorizontalDivider(color = BorderLight) }
                ) {
                    Tab(
                        selected = state.activeChannel == ChatChannel.MERCHANT,
                        enabled = !state.busy && !state.loading,
                        onClick = { onSelectChannel(ChatChannel.MERCHANT) },
                        text = {
                            Text(
                                text = "Establecimiento" + if (!state.isMerchantChannelEnabled) " (Lectura)" else "",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                    Tab(
                        selected = state.activeChannel == ChatChannel.CUSTOMER,
                        enabled = !state.busy && !state.loading,
                        onClick = { onSelectChannel(ChatChannel.CUSTOMER) },
                        text = {
                            Text(
                                text = "Cliente" + if (!state.isCustomerChannelEnabled) " (Lectura)" else "",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
                TextButton(onClick = onRetry, enabled = !state.busy) { Text("Reintentar") }
            }
            state.speechError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.fromCache) Text("Mostrando información guardada; esperando actualización.",
                modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            val filteredMessages = remember(state.messages, state.activeChannel) {
                state.messages.filter { it.channel == state.activeChannel }
            }
            val messageList = rememberLazyListState()
            LaunchedEffect(state.activeChannel, filteredMessages.lastOrNull()?.id) {
                if (filteredMessages.isNotEmpty()) messageList.scrollToItem(filteredMessages.lastIndex)
            }

            // Lista de mensajes con fondo limpio
            LazyColumn(
                state = messageList,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredMessages.isEmpty() && !state.loading) item { Text("Todavía no hay mensajes en este canal.") }
                items(filteredMessages, key = { it.id }) { msg ->
                    ChatMessageItem(msg)
                }
            }

            val currentChannelEnabled = state.channelNotice == null && if (state.activeChannel == ChatChannel.MERCHANT) {
                state.isMerchantChannelEnabled
            } else {
                state.isCustomerChannelEnabled
            }

            if (!currentChannelEnabled) {
                Surface(
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Text(
                        text = state.channelNotice ?: if (state.activeChannel == ChatChannel.MERCHANT)
                            "El chat con el establecimiento finalizó al recoger el pedido."
                        else "El chat con el cliente finalizó al entregar el pedido.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                // Barra de entrada inferior estilizada como tarjeta integrada
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Botón para dictado por voz
                        IconButton(
                            onClick = onStartDictation,
                            enabled = !state.busy && !state.loading,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Orange.copy(alpha = 0.12f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Dictar por voz",
                                tint = Orange,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        OutlinedTextField(
                            value = state.inputText,
                            enabled = !state.busy && !state.loading,
                            onValueChange = onUpdateInputText,
                            placeholder = { Text("Escribe o dicta un mensaje...", fontSize = 13.sp, color = TextMuted) },
                            modifier = Modifier.weight(1f).testTag("order_chat_input"),
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Orange,
                                unfocusedBorderColor = BorderLight,
                                focusedContainerColor = BackgroundLight,
                                unfocusedContainerColor = BackgroundLight
                            )
                        )

                        // Botón enviar
                        IconButton(
                            onClick = onSendMessage,
                            enabled = state.inputText.isNotBlank() && !state.busy && !state.loading,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.inputText.isNotBlank()) Orange
                                    else BorderLight
                                )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Enviar",
                                tint = if (state.inputText.isNotBlank()) Color.White else TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(message: ChatMessage) {
    val isRider = message.senderRole == ChatSenderRole.RIDER
    val alignment = if (isRider) Alignment.End else Alignment.Start
    val bubbleColor = if (isRider) Orange else Color.White
    val textColor = if (isRider) Color.White else TextDark

    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeStr = remember(message.timestamp) { if (message.timestamp > 0) timeFormatter.format(Date(message.timestamp)) else "Confirmando hora" }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Text(
            text = "${message.senderName} • $timeStr",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )

        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isRider) 16.dp else 4.dp,
                bottomEnd = if (isRider) 4.dp else 16.dp
            ),
            border = if (!isRider) BorderStroke(1.dp, BorderLight) else null,
            shadowElevation = 1.dp
        ) {
            Text(
                text = message.text,
                color = textColor,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 380, heightDp = 600)
@Composable
fun ChatDialogPreview() {
    val sampleState = ChatUiState(
        isOpen = true,
        activeChannel = ChatChannel.MERCHANT,
        inputText = "Estoy afuera del establecimiento, ya casi llego.",
        messages = listOf(
            ChatMessage(
                id = "1",
                orderId = "order_123",
                channel = ChatChannel.MERCHANT,
                senderName = "Restaurante Central",
                senderRole = ChatSenderRole.MERCHANT,
                text = "Hola repartidor, tu pedido está casi listo para empaquetar.",
                timestamp = System.currentTimeMillis() - 300_000
            ),
            ChatMessage(
                id = "2",
                orderId = "order_123",
                channel = ChatChannel.MERCHANT,
                senderName = "Tú (Repartidor)",
                senderRole = ChatSenderRole.RIDER,
                text = "Entendido, estoy a 2 minutos del local.",
                timestamp = System.currentTimeMillis() - 120_000
            )
        )
    )

    ChaskiRiderTheme {
        ChatDialogContent(
            state = sampleState,
            onClose = {},
            onSelectChannel = {},
            onUpdateInputText = {},
            onStartDictation = {},
            onSendMessage = {}
        )
    }
}
