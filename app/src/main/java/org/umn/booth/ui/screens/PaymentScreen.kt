package org.umn.booth.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import org.umn.booth.data.model.mergeReservationSummary
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.repository.PendingBookingStore

@Composable
fun PaymentScreen(
    tableId: String,
    amount: Int,
    itemsSummary: String,
    onNavigateBack: () -> Unit,
    onPaymentSuccess: () -> Unit
) {
    val paymentReference = remember { "BOOTH-${UUID.randomUUID().toString().replace("-", "").take(12).uppercase()}" }
    val context = LocalContext.current
    val repository = remember { BoothRepository(context) }
    val scope = rememberCoroutineScope()
    var paymentError by remember { mutableStateOf<String?>(null) }
    var activeTicket by remember { mutableStateOf<org.umn.booth.data.model.ReservationTicket?>(null) }
    var tableNumber by remember { mutableStateOf<String?>(null) }
    var loadingTicket by remember { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }

    LaunchedEffect(tableId) {
        try {
            activeTicket = repository.getActiveReservation() ?: PendingBookingStore.current?.ticket
            tableNumber = repository.getTableSessionById(tableId)?.tableNumber?.takeIf { it.isNotBlank() }
        } finally {
            loadingTicket = false
        }
    }

    val displayTotal = activeTicket?.let { it.totalAmount + amount }
    val displaySummary = activeTicket?.let {
        mergeReservationSummary(it.itemsSummary, amount, itemsSummary)
    } ?: itemsSummary

    Scaffold(
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth().statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("Payment", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Secure QRIS checkout", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                tonalElevation = 8.dp
            ) {
                Button(
                    onClick = {
                        if (isProcessing) return@Button
                        isProcessing = true
                        scope.launch {
                            try {
                                val ticket = activeTicket ?: repository.getActiveReservation() ?: PendingBookingStore.current?.ticket
                                if (ticket == null) {
                                    paymentError = "No active reservation was found for this payment."
                                } else {
                                    paymentError = null
                                    val finalTotal = ticket.totalAmount + amount
                                    val finalSummary = mergeReservationSummary(ticket.itemsSummary, amount, itemsSummary)
                                    val committed = if (PendingBookingStore.current != null) {
                                        PendingBookingStore.commit(repository, ticket.copy(totalAmount = finalTotal, itemsSummary = finalSummary))
                                    } else {
                                        true
                                    }
                                    if (!committed) {
                                        paymentError = "The reservation could not be confirmed. Nothing was charged."
                                    } else {
                                        repository.markReservationPaid(ticket.ticketCode, finalTotal, finalSummary)
                                        repository.getTableSessionById(tableId)?.let { session ->
                                            if (session.isSport) {
                                                val seatNumber = ticket.assignedSeat.filter(Char::isDigit).toIntOrNull()
                                                if (seatNumber != null) repository.markSportsSeatPaid(tableId, seatNumber)
                                            }
                                        }
                                        onPaymentSuccess()
                                    }
                            }
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    enabled = !loadingTicket && !isProcessing,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("I’ve completed payment", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(8.dp))
                        Text("QRIS payment", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Show or scan this reference at the counter (local demo checkout).", fontSize = 13.sp)
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("AMOUNT", fontSize = 11.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                    Text(
                        if (displayTotal == null) "Loading…" else "Rp ${String.format("%,d", displayTotal).replace(',', '.')}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                    Spacer(Modifier.height(14.dp))
                    PaymentQrCode(paymentReference, Modifier.size(220.dp))
                    Spacer(Modifier.height(12.dp))
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = Color(0xFF0F172A))
                    Text(paymentReference, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                }
            }

            Text(tableNumber?.let { "Table $it" } ?: "Table", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(displaySummary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            paymentError?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
            Text("This demo confirms payment locally and creates a unique venue check-in pass.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PaymentQrCode(value: String, modifier: Modifier = Modifier) {
    val bitmap = remember(value) { org.umn.booth.data.qr.generateQrBitmap(value, 512) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Payment reference QR code",
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(Color.White), contentAlignment = Alignment.Center) {
            Text("QR unavailable", color = Color(0xFF0F172A))
        }
    }
}
