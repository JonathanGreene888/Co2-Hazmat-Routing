package com.example.hazmatloadboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapbox.geojson.Point

//colors
import androidx.compose.ui.graphics.Color

data class ManifestStop(
    val stopNumber: Int,
    val customerName: String,
    val address: String,
    val estimatedLbs: Int,
    val point: Point? = null,
    val isCompleted: Boolean = false,
    val deliveredLbs: Int? = null
)

@Composable
fun ManifestScreenDrawer(
    driverId: String,
    truckId: String,
    stops: List<ManifestStop>,
    onRouteStopSelected: (ManifestStop) -> Unit,
    onCloseDrawer: () -> Unit = {}
) {
    ModalDrawerSheet(
        modifier = Modifier.width(320.dp)
    ) {
        // Header Card matching MainActivity UI style
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Daily Load Manifest",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Driver: $driverId • Truck: $truckId",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                FilledTonalButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Click to Close")
                }
            }
        }

        HorizontalDivider()

        // Scrollable list of stops inside the hamburger menu
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            items(stops) { stop ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (stop.isCompleted) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (stop.isCompleted) "Stop #${stop.stopNumber} • ✓ Completed" else "Stop #${stop.stopNumber}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (stop.isCompleted) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${stop.estimatedLbs} lb CO2",
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (stop.isCompleted && stop.deliveredLbs != null) {
                                Text(
                                    text = "Delivered: ${stop.deliveredLbs} lbs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stop.customerName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stop.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = { onRouteStopSelected(stop) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !stop.isCompleted
                        ) {
                            Text(if (stop.isCompleted) "Completed" else "Route")
                        }
                    }
                }
            }
        }
    }
}