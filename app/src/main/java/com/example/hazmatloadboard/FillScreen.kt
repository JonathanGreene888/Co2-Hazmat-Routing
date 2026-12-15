package com.example.hazmatloadboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// defaults
@Composable
fun FillScreen(
    driverId: String,
    truckId: String,
    customerName: String = "Stop #1 jimmy johns",
    defaultCapacity: String = "90",
    currentLat: Double = 0.0,
    currentLng: Double = 0.0,
    onFillSaved: (Int) -> Unit,
    projectedLbs: Int = 0,
    onCancel: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var capacityText by remember { mutableStateOf(defaultCapacity) }
    var deliveredText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val capacity = capacityText.toDoubleOrNull() ?: 0.0
    val delivered = deliveredText.toDoubleOrNull() ?: 0.0
    val exceedsCapacity = capacity > 0.0 && delivered > capacity

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "CO2 Delivery Log: $customerName",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = capacityText,
            onValueChange = { capacityText = it },
            label = { Text("Total Tank Capacity (lbs)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = deliveredText,
            onValueChange = { deliveredText = it },
            label = { Text("Fill Delivered (lbs)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Live summary card
        if (exceedsCapacity) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Warning: Exceeds tank capacity!",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedTextField(
            value = notesText,
            onValueChange = { notesText = it },
            label = { Text("Fill Port / Site Notes (Optional)") },
            modifier = Modifier.fillMaxWidth()
        )

        errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = {
                if (capacity <= 0.0 || delivered <= 0.0) {
                    errorMessage = "Enter valid tank capacity and delivered amount"
                    return@Button
                }

                coroutineScope.launch {
                    val dao = AppDatabase.getDatabase(context.applicationContext).fillDao()
                    dao.insertFill(
                        DeliveryFill(
                            driverId = driverId,
                            truckId = truckId,
                            customerName = customerName,
                            tankCapacityLbs = capacity,
                            deliveredLbs = delivered,
                            notes = notesText.trim(),
                            latitude = currentLat,
                            longitude = currentLng,
                            isSynced = false
                        )
                    )
                    onFillSaved(delivered.toInt())
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Delivery Offline")
        }
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Go Back")
        }
    }
}