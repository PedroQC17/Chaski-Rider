package com.example.chaskirider.feature.orders.ui.components

import androidx.compose.runtime.*
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.chaskirider.R
import com.example.chaskirider.feature.orders.domain.EvidenceIssue
import com.example.chaskirider.feature.orders.ui.viewmodel.OrdersUiState
import java.util.Locale

data class OrderActions(
    val onAccept: () -> Unit,
    val onReject: () -> Unit,
    val onArriveCustomer: () -> Unit,
    val onArriveMerchant: () -> Unit,
    val onReportNotReady: () -> Unit,
    val onPickup: () -> Unit,
    val isDemo: Boolean, val onOffer: () -> Unit,
    val onDeliver: (com.example.chaskirider.feature.orders.domain.FoodCollection?) -> Unit,
    val onClearEvidencePhoto: () -> Unit,
    val onTakeEvidencePhoto: () -> Unit,
    val onUpdateDeliveryNote: (String) -> Unit,
    val onUpdatePin: (String) -> Unit,
    val onReset: () -> Unit,
)

@Composable
internal fun OrderActionControls(
    state: OrdersUiState,
    actionsEnabled: Boolean,
    actions: OrderActions,
) {
    val isDemo = actions.isDemo
    val snapshot = state.snapshot
    val offer = snapshot?.offer
    val quote = offer?.quote ?: snapshot?.batch

    if (offer != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = actions.onReject,
                enabled = actionsEnabled && state.secondsLeft > 0 && state.isAvailable,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.orders_reject)) }

            Button(
                onClick = actions.onAccept,
                enabled = actionsEnabled && state.secondsLeft > 0 && state.isAvailable,
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.orders_accept)) }
        }
    } else if (quote != null) {
        val isCompleted = snapshot?.isCompleted == true
        val isPickedUp = snapshot?.pickedUp == true

        if (isCompleted) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        if (snapshot?.completedUnsuccessfullyAt != null) "Completado · Entrega no exitosa · Cliente ausente"
                        else "El pedido fue entregado al cliente.",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (snapshot?.completedUnsuccessfullyAt != null)
                            "Recibes el pago de la ruta sin propina. Puedes continuar repartiendo."
                        else "Listo para recibir otro pedido.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Button(
                onClick = actions.onReset,
                enabled = actionsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Siguiente Pedido")
            }
        } else if (isPickedUp) {
            val distCustomer = state.distanceToCustomerMeters
            if (distCustomer != null) {
                Text(
                    text = String.format(Locale.getDefault(), "Distancia al cliente: %.1f km", distCustomer / 1000.0),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (!state.isNearCustomer) Text(
                stringResource(if (distCustomer == null) R.string.orders_checking_location else R.string.orders_near_delivery),
                style = MaterialTheme.typography.bodySmall)

            if (!isDemo) {
                snapshot?.recipientName?.takeIf { it.isNotBlank() }?.let { Text("Entregar a $it") }
                quote.stops.singleOrNull()?.zone?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (snapshot?.customerArrived != true) {
                    Button(onClick = actions.onArriveCustomer, enabled = actionsEnabled && state.isNearCustomer,
                        modifier = Modifier.fillMaxWidth()) { Text("Llegué al cliente") }
                    return
                }
            }
            if (snapshot?.paidByCustomer == true) {
                Text("Pedido pagado · Solicita al cliente su PIN de 4 dígitos")
                if (!state.sync.online) Text(stringResource(R.string.orders_pin_connection), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = state.deliveryPin, onValueChange = actions.onUpdatePin,
                    label = { Text("PIN del cliente") }, singleLine = true, enabled = actionsEnabled,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth())
            } else Text("")

            val expected = snapshot?.expectedCollectionMinor
            val id = quote.stops.singleOrNull()?.orderId
            var method by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
            var received by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
            val amount = received.replace(',', '.').takeIf { it.matches(Regex("[0-9]{1,6}(\\.[0-9]{1,2})?")) }
                ?.toBigDecimalOrNull()?.movePointRight(2)?.toInt()?.takeIf { it in 1..10_000_000 }
            if (!isDemo && expected != null) {
                Text("Cobrar al cliente: S/ " + java.math.BigDecimal.valueOf(expected.toLong(), 2).toPlainString(),
                    fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("CASH" to "Efectivo", "YAPE" to "Yape", "PLIN" to "Plin").forEach { (key, label) ->
                        FilterChip(selected = method == key, onClick = { method = key }, label = { Text(label) })
                    }
                }
                OutlinedTextField(value = received, onValueChange = { received = it }, singleLine = true,
                    label = { Text("Importe recibido (S/)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth())
                if (amount != null && amount != expected) Text("El importe difiere del esperado. Se registrará para revisión.")
            }

            // nota opcional para verificacion de entrega
            OutlinedTextField(
                value = state.deliveryNote ?: "",
                onValueChange = actions.onUpdateDeliveryNote,
                label = { Text("Nota de entrega (opcional)") },
                placeholder = { Text("Ej: Dejado en recepción") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            EvidenceSection(
                state = state,
                actionsEnabled = actionsEnabled,
                actions = actions
            )

            Button(
                onClick = { actions.onDeliver(if (!isDemo && amount != null) com.example.chaskirider.feature.orders.domain.FoodCollection(method, amount) else null) },
                enabled = actionsEnabled && (isDemo || (expected != null && method.isNotEmpty() && amount != null)) && !state.isAnalyzingEvidence &&
                    state.evidenceQuality?.sufficient != false &&
                    state.isNearCustomer &&
                    (snapshot?.paidByCustomer != true ||
                        (state.deliveryPin.length == 4 && state.sync.online)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Confirmar entrega")
            }

        } else {
            val arrived = snapshot?.arrivedAt != null
            if (!state.isWithinGeofence) Text(
                stringResource(if (state.distanceToMerchantMeters == null) R.string.orders_checking_location else R.string.orders_near_pickup),
                style = MaterialTheme.typography.bodySmall)

            if (!arrived) {
                val dist = state.distanceToMerchantMeters
                if (dist != null) {
                    Text(
                        text = "Distancia al establecimiento: $dist m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Button(
                    onClick = actions.onArriveMerchant,
                    enabled = actionsEnabled && state.isWithinGeofence,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Llegué al local"
                    )
                }
            } else {
                if (!isDemo) {
                    Text(when {
                        snapshot.pickupLocked -> "Recojo bloqueado. Comunícate con soporte."
                        snapshot.pickupVerified -> "Código verificado por el local"
                        snapshot.pickupCode != null -> "Muestra este código al local: ${snapshot.pickupCode}"
                        else -> "Esperando verificación del local"
                    }, fontWeight = FontWeight.Bold)
                }
                val notReady = snapshot.isNotReadyReported
                if (!notReady) {
                    OutlinedButton(
                        onClick = actions.onReportNotReady,
                        enabled = actionsEnabled && state.isWithinGeofence,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reportar: Pedido no está listo")
                    }
                } else {
                    val mins = state.elapsedWaitSeconds / 60
                    val secs = state.elapsedWaitSeconds % 60
                    val timeStr = String.format(Locale.getDefault(), "%02d:%02d", mins, secs)

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                text = "⏱ Tiempo de espera: $timeStr min",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (state.elapsedWaitSeconds > 300) {
                                val extraMins = (state.elapsedWaitSeconds - 300 + 59) / 60
                                val compSol = (extraMins * 20) / 100.0
                                Text(
                                    text = String.format(Locale.getDefault(), "Compensación acumulada: S/ %.2f", compSol),
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = actions.onPickup,
                    enabled = actionsEnabled && state.isWithinGeofence && (isDemo || snapshot.pickupVerified),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Confirmar recojo")
                }
            }
        }
    } else if (isDemo) {
        Button(onClick = actions.onOffer, enabled = actionsEnabled && state.isAvailable && snapshot != null) { Text(stringResource(R.string.orders_generate)) }
    } else {
        Text(
            "Esperando ofertas de pedidos en tiempo real...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun EvidenceSection(
    state: OrdersUiState,
    actionsEnabled: Boolean,
    actions: OrderActions
) {
    val quality = state.evidenceQuality
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Evidencia de entrega", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))

            when {
                state.isAnalyzingEvidence -> {
                    Text("Analizando foto...", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                quality?.sufficient == true -> {
                    Text(
                        "Foto verificada: buena calidad.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                quality != null -> {
                    Text(
                        "La foto no es suficiente:",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    quality.issues.forEach { issue ->
                        Text("• ${issueLabel(issue)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                state.evidencePhotoUri == null -> {
                    Text("Agrega una foto para respaldar la entrega.", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = actions.onTakeEvidencePhoto,
                    enabled = actionsEnabled && !state.isAnalyzingEvidence
                ) {
                    Text(if (state.evidencePhotoUri == null) "Tomar foto" else "Volver a tomar")
                }
                if (state.evidencePhotoUri != null) {
                    TextButton(
                        onClick = actions.onClearEvidencePhoto,
                        enabled = actionsEnabled && !state.isAnalyzingEvidence
                    ) {
                        Text("Quitar")
                    }
                }
            }
        }
    }
}

private fun issueLabel(issue: EvidenceIssue): String = when (issue) {
    EvidenceIssue.BLURRY -> "La foto está borrosa."
    EvidenceIssue.TOO_DARK -> "La foto está muy oscura."
    EvidenceIssue.LOW_RESOLUTION -> "La imagen tiene poca resolución."
    EvidenceIssue.UNREADABLE -> "No se pudo leer la imagen."
}
