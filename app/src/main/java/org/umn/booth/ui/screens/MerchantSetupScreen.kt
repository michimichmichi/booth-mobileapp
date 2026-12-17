package org.umn.booth.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.umn.booth.data.model.MerchantBusinessType
import org.umn.booth.data.model.Venue
import org.umn.booth.data.model.formatOperatingHours
import org.umn.booth.data.model.isMerchantSetupComplete
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.repository.BoothRepository

@Composable
fun MerchantSetupScreen(
    venueId: String,
    onBack: () -> Unit,
    onSetupComplete: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember { BoothRepository(context) }
    val scope = rememberCoroutineScope()
    var venue by remember { mutableStateOf<Venue?>(null) }
    var businessType by remember { mutableStateOf(MerchantBusinessType.RESTAURANT) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("08:00") }
    var closing by remember { mutableStateOf("22:00") }
    var priceRange by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(venueId) {
        businessType = SupabaseClient.getLinkedMerchantAccount()?.businessType ?: MerchantBusinessType.RESTAURANT
        repository.getVenues()
        repository.getVenueById(venueId)?.let { current ->
            venue = current
            name = current.name
            category = current.category
            address = current.address
            priceRange = current.priceRange
            val hours = org.umn.booth.data.model.parseOperatingHours(current.operatingHours)
            if (hours.first.isNotBlank()) opening = hours.first
            if (hours.second.isNotBlank()) closing = hours.second
        }
    }

    val categories = if (businessType == MerchantBusinessType.SPORTS) {
        listOf("Badminton", "Padel", "Tennis", "Sports venue")
    } else {
        listOf("Restaurant", "Cafe")
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text("Set up your venue", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Finish these details before opening the dashboard", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Business type", fontWeight = FontWeight.SemiBold)
            Text(
                if (businessType == MerchantBusinessType.SPORTS) "Sports venue" else "Restaurant or café",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
            )
            OutlinedTextField(name, { name = it }, label = { Text("Venue name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Category", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                categories.forEach { option ->
                    val selected = category == option
                    OutlinedButton(
                        onClick = { category = option },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    ) { Text(option, fontSize = 11.sp) }
                }
            }
            OutlinedTextField(address, { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(opening, { opening = it }, label = { Text("Opening") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(closing, { closing = it }, label = { Text("Closing") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(priceRange, { priceRange = it }, label = { Text("Price range") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    if (saving) return@Button
                    val current = venue
                    if (current == null || name.isBlank() || category.isBlank() || address.isBlank() || opening.isBlank() || closing.isBlank() || priceRange.isBlank()) {
                        error = "Complete every venue field before continuing."
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        val updated = current.copy(
                            name = name.trim(),
                            category = category.trim(),
                            address = address.trim(),
                            operatingHours = formatOperatingHours(opening.trim(), closing.trim()),
                            priceRange = priceRange.trim()
                        )
                        val saved = repository.updateVenueProfile(updated)
                        if (saved && isMerchantSetupComplete(updated)) onSetupComplete()
                        else error = "Could not save the venue yet. Check your connection and try again."
                        saving = false
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (saving) "Saving…" else "Save and open dashboard") }
        }
    }
}
