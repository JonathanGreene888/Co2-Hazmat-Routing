package com.example.hazmatloadboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.hazmatloadboard.ui.theme.HazmatLoadBoardTheme
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.mapbox.geojson.Point
import com.mapbox.maps.dsl.cameraOptions
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Room database initialization verification
        lifecycleScope.launch {
            try {
                val db = AppDatabase.getDatabase(applicationContext)
                val dao = db.locationDao()
                val testPoint = LocationRecord(
                    latitude = 39.7392,
                    longitude = -104.9903,
                    timestamp = System.currentTimeMillis()
                )
                dao.insertLocation(testPoint)
                Log.d("HazmatDbTest", "Success: Test coordinate inserted into Room safely!")
                val unsyncedList = dao.getUnsyncedLocations()
                Log.d("HazmatDbTest", "Success: Retrieved ${unsyncedList.size} offline location record(s) from Room!")
            } catch (e: Exception) {
                Log.e("HazmatDbTest", "Database Setup Failed: ${e.message}", e)
            }
        }

        setContent {
            HazmatLoadBoardTheme {
                MainScreenContainer()
            }
        }
    }
}

@Composable
fun MainScreenContainer() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // State to hold coordinates for both text readout and Mapbox camera
    var locationText by remember { mutableStateOf("Location: Not Requested Yet") }
    var currentLat by remember { mutableDoubleStateOf(39.86804) }
    var currentLng by remember { mutableDoubleStateOf(-104.9719233) }

    // Mapbox viewport state centered on Thornton/Denver metro by default
    val mapViewportState = rememberMapViewportState {
        setCameraOptions {
            center(Point.fromLngLat(currentLng, currentLat))
            zoom(11.5)
        }
    }

    // Fly map camera whenever live GPS coordinates update
    LaunchedEffect(currentLat, currentLng) {
        if (currentLat != 0.0 || currentLng != 0.0) {
            mapViewportState.flyTo(
                cameraOptions {
                    center(Point.fromLngLat(currentLng, currentLat))
                    zoom(13.5)
                }
            )
        }
    }

    // Helper to update UI state and persist the GPS point to Room offline storage
    val handleLocationUpdate: (Double, Double) -> Unit = { lat, lng ->
        locationText = "Lat: $lat\nLng: $lng"
        if (lat != 0.0 || lng != 0.0) {
            currentLat = lat
            currentLng = lng
            coroutineScope.launch {
                val db = AppDatabase.getDatabase(context.applicationContext)
                db.locationDao().insertLocation(
                    LocationRecord(
                        latitude = lat,
                        longitude = lng,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    // Modern Compose permission launcher handler
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (fineGranted || coarseGranted) {
            locationText = "Permission Granted! Fetching GPS..."
            fetchCurrentGpsLocation(context, handleLocationUpdate)
        } else {
            locationText = "Permission Denied. Cannot track load matching."
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Full-screen Mapbox Map
            MapboxMap(
                modifier = Modifier.fillMaxSize(),
                mapViewportState = mapViewportState
            )

            // Floating GPS Control Card at the bottom
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Bulk CO2 Hazmat Routing Active",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = locationText)
                    Spacer(modifier = Modifier.height(12.dp))

                    Button(onClick = {
                        val fineCheck = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                        val coarseCheck = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )

                        if (fineCheck == PackageManager.PERMISSION_GRANTED || coarseCheck == PackageManager.PERMISSION_GRANTED) {
                            locationText = "Fetching live GPS..."
                            fetchCurrentGpsLocation(context, handleLocationUpdate)
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }) {
                        Text(text = "Get Current Location")
                    }
                }
            }
        }
    }
}

// Separate logic helper function to talk to Google Play Services API
@SuppressLint("MissingPermission")
fun fetchCurrentGpsLocation(context: Context, onLocationReceived: (Double, Double) -> Unit) {
    val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {

        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            null
        ).addOnSuccessListener { location ->
            if (location != null) {
                Log.d("HazmatGps", "Live GPS Coordinates Found: ${location.latitude}, ${location.longitude}")
                onLocationReceived(location.latitude, location.longitude)
            } else {
                Log.w("HazmatGps", "GPS returned null location profile.")
                onLocationReceived(0.0, 0.0)
            }
        }.addOnFailureListener { exception ->
            Log.e("HazmatGps", "Failed to communicate with Location Engine: ${exception.message}")
        }
    }
}
