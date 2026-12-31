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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable

// drawer
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState

// hamburger
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton

// gps card imports
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider

import androidx.compose.ui.graphics.Color
import com.mapbox.maps.extension.compose.annotation.generated.PolylineAnnotation

// for collapsable cards
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp

import java.util.Locale
// needed to close keybord on enter
import androidx.compose.ui.platform.LocalFocusManager
// imports must be at the top of the file or else it wont read them



data class PlaceSuggestion(
    val name: String,
    val address: String,
    val point: Point
)

data class RouteResult(
    val routePoints: List<Point>,
    val steps: List<String>,
    val distanceMiles: Double,
    val durationMinutes: Int,
    val routeWarnings: List<String> = emptyList()
)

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
                var isLoggedIn by remember { mutableStateOf(false) }
                var activeDriverId by remember { mutableStateOf("") }
                var activeTruckId by remember { mutableStateOf("") }
                var selectedStop by remember { mutableStateOf<ManifestStop?>(null) }

                if (isLoggedIn) {
                    MainScreenContainer(
                        driverId = activeDriverId,
                        truckId = activeTruckId
                    )
                } else {
                    AuthLogin(
                        onAuthSuccess = { driverId, truckId ->
                            activeDriverId = driverId
                            activeTruckId = truckId
                            isLoggedIn = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MainScreenContainer(
    driverId: String = "",
    truckId: String = ""
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    // Hold coordinates for text box and camera
    var locationText by remember { mutableStateOf("Location: Not Requested Yet") }
    var currentLat by remember { mutableDoubleStateOf(39.86804) }
    var currentLng by remember { mutableDoubleStateOf(-104.9719233) }

    // Mapbox start and end points
    var startQuery by remember { mutableStateOf("") }
    var endQuery by remember { mutableStateOf("") }
    var startPoint by remember { mutableStateOf<Point?>(null) }
    var endPoint by remember { mutableStateOf<Point?>(null) }

    // card collapsable flag
    var isTopCardExpanded by remember { mutableStateOf(true) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val manifestStops = remember {
        mutableStateListOf(
            ManifestStop(1, "Jimmy Johns", "123 Main St, Thornton, CO", 150),
            ManifestStop(2, "7-Eleven #402", "456 Washington St, Denver, CO", 200)
        )
    }
    var activeStopNumber by remember { mutableStateOf<Int?>(null) }


    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }

    // keeps track if user is typing in "start" or "end" box
    var activeField by remember { mutableStateOf("start") }

    var currentRoute by remember { mutableStateOf<RouteResult?>(null) }
    var showFillScreen by remember { mutableStateOf(false) }

    // Mapbox viewport centered at Thornton/Denver on  start
    val mapViewportState = rememberMapViewportState {
        setCameraOptions {
            center(Point.fromLngLat(currentLng, currentLat))
            zoom(11.5)
        }
    }

    // Grab possible locations as the user types them
    LaunchedEffect(startQuery, endQuery, activeField) {
        val query = if (activeField == "start") startQuery else endQuery
        val alreadySelected = if (activeField == "start") startPoint != null else endPoint != null

        if (query.length >= 3 && !alreadySelected && !query.startsWith("Current GPS")) {
            delay(300)
            suggestions = searchMapboxPlaces(context, query, currentLng, currentLat)
        } else {
            suggestions = emptyList()
        }
    }

    // move map camera whenever live GPS coordinates update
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

    val handleSelectManifestStop: (ManifestStop) -> Unit = { stop ->
        activeStopNumber = stop.stopNumber
        endQuery = stop.address
        endPoint = stop.point
        activeField = "end"
        coroutineScope.launch { drawerState.close() }
    }

    // Helper to update UI state and keep the GPS point to Room offline storage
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

    // Modern Jetpack Compose permission launcher handler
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
    ModalNavigationDrawer(
        drawerState = drawerState,
        // prevents a bug which caused problems when panning
        gesturesEnabled = false,
        drawerContent = {
            ManifestScreenDrawer(
                driverId = driverId,
                truckId = truckId,
                stops = manifestStops,
                onRouteStopSelected = handleSelectManifestStop,
                onCloseDrawer = {
                    coroutineScope.launch { drawerState.close() }
                }
            )
        }
    ) {

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        if (showFillScreen) {
            Box(modifier = Modifier.padding(innerPadding)) {
                val selectedStop = manifestStops.find { it.stopNumber == activeStopNumber }

                FillScreen(
                    driverId = driverId,
                    truckId = truckId,
                    customerName = selectedStop?.customerName ?: endQuery.ifBlank { "Stop #1 Jimmy Johns" },
                    projectedLbs = selectedStop?.estimatedLbs ?: 0,
                    currentLat = currentLat,
                    currentLng = currentLng,
                    onFillSaved = { actualDeliveredLbs ->
                        activeStopNumber?.let { completedNum ->
                            val index = manifestStops.indexOfFirst { it.stopNumber == completedNum }
                            if (index != -1) {
                                manifestStops[index] = manifestStops[index].copy(
                                    isCompleted = true,
                                    deliveredLbs = actualDeliveredLbs
                                )
                            }
                        }
                        showFillScreen = false
                        coroutineScope.launch { drawerState.open() }
                    },
                    onCancel = {
                        showFillScreen = false
                    }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
            // Full screen Mapbox Map for easy navigation
            MapboxMap(
                modifier = Modifier.fillMaxSize(),
                mapViewportState = mapViewportState
            ) {
                currentRoute?.let { route ->
                    if (route.routePoints.size >= 2) {
                        val isRerouted = route.routeWarnings.any { it.contains("Loveland Pass", ignoreCase = true) }
                        PolylineAnnotation(
                            points = route.routePoints
                        ) {
                            // TODO: Find a better color for rerouted
                            lineColor = if (isRerouted) Color(0xFFD32F2F) else Color(0xFF1E88E5)
                            lineWidth = 6.0
                        }
                    }
                }
            }


                // Start / End Route Card at the top
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Header row with Hamburger Button to open Manifest Drawer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    coroutineScope.launch {
                                        drawerState.open()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Open Load Manifest"
                                )
                            }
                            Text(
                                text = "Manifest & Route",
                                style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { isTopCardExpanded = !isTopCardExpanded }
                            ) {
                                Icon(
                                    imageVector = if (isTopCardExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isTopCardExpanded) "Collapse Route Panel" else "Expand Route Panel"
                                )
                            }
                        }
                        if (isTopCardExpanded) {



                        OutlinedTextField(
                            value = startQuery,
                        onValueChange = {
                            startQuery = it
                            activeField = "start"
                            startPoint = null
                        },
                        label = { Text("Start Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            TextButton(onClick = {
                                startQuery = "Current GPS (${String.format("%.4f", currentLat)}, ${String.format("%.4f", currentLng)})"
                                startPoint = Point.fromLngLat(currentLng, currentLat)
                                suggestions = emptyList()
                            }) {
                                Text("GPS")
                            }
                        }
                    )

                    OutlinedTextField(
                        value = endQuery,
                        onValueChange = {
                            endQuery = it
                            activeField = "end"
                            endPoint = null
                        },
                        label = { Text("End Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )



                    // Autocomplete suggestions dropdown for addresses
                    if (suggestions.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                        ) {
                            items(suggestions) { suggestion ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (activeField == "start") {
                                                startQuery = suggestion.name
                                                startPoint = suggestion.point
                                            } else {
                                                endQuery = suggestion.name
                                                endPoint = suggestion.point
                                            }
                                            suggestions = emptyList()
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = suggestion.name,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (suggestion.address.isNotBlank()) {
                                        Text(
                                            text = suggestion.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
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
                                    locationText = "Fetching GPS Cordiantes"
                                    fetchCurrentGpsLocation(context, handleLocationUpdate)
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },modifier = Modifier.fillMaxWidth()) {
                                Text(text = "Get Current Location")
                            }

                    Button(
                        onClick = { showFillScreen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Arrived")
                    }


                    Button(
                        onClick = {
                            Log.d("HazmatRoute", "Start: $startPoint | End: $endPoint")
                            val start = startPoint
                            val end = endPoint
                            focusManager.clearFocus()
                            if (start != null && end != null) {
                                coroutineScope.launch {
                                    currentRoute = fetchMapboxDirections(context, start, end)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = startPoint != null && endPoint != null
                    ) {
                        Text("Calculate Hazmat Route")
                    }
                        }
                }
            }
                // bottom card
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
                    // Display Step by Step Directions
                    currentRoute?.let { route ->
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = String.format("Route: %.1f mi • %d min", route.distanceMiles, route.durationMinutes),
                            style = MaterialTheme.typography.titleSmall
                        )
                        route.routeWarnings.forEach { notice ->
                            Text(
                                text = notice,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 85.dp)
                                .padding(top = 4.dp)
                        ) {
                            items(route.steps) { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
                }
            }
        }
    }
    }
}





suspend fun searchMapboxPlaces(
    context: Context,
    query: String,
    truckLng: Double,
    truckLat: Double
): List<PlaceSuggestion> = withContext(Dispatchers.IO) {
    try {
        val resId = context.resources.getIdentifier("mapbox_access_token", "string", context.packageName)
        val token = if (resId != 0) context.getString(resId) else ""
        if (token.isBlank()) {
            Log.e("HazmatSearch", "mapbox_access_token in strings.xml is missing")
            return@withContext emptyList()
        }

        val lang = Locale.getDefault().language.ifBlank { "en" }
        val hasValidGps = truckLat != 0.0 && truckLng != 0.0
        val proximityParam = if (hasValidGps) "&proximity=$truckLng,$truckLat" else ""

        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val urlString = "https://api.mapbox.com/search/geocode/v6/forward" +
                "?q=$encodedQuery" +
                proximityParam +
                "&country=us" +
                "&language=$lang" +
                "&limit=5" +
                "&access_token=$token"
        val connection = URL(urlString).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        val responseText = connection.inputStream.bufferedReader().use { it.readText() }
        val features = JSONObject(responseText).getJSONArray("features")
        val results = mutableListOf<PlaceSuggestion>()
        for (i in 0 until features.length()) {
            val feature = features.getJSONObject(i)
            val props = feature.getJSONObject("properties")
            val coords = feature.getJSONObject("geometry").getJSONArray("coordinates")
            val name = props.optString("name", "Unknown Place")
            val fullAddress = props.optString("full_address", "")
            val lng = coords.getDouble(0)
            val lat = coords.getDouble(1)
            results.add(
                PlaceSuggestion(
                    name = name,
                    address = fullAddress,
                    point = Point.fromLngLat(lng, lat)
                )
            )
        }
        results
    } catch (e: Exception) {
        Log.e("HazmatSearch", "failed: ${e.message}", e)
        emptyList()
    }
}

suspend fun fetchMapboxDirections(
    context: Context,
    start: Point,
    end: Point
): RouteResult? = withContext(Dispatchers.IO) {
    try {
        val resId = context.resources.getIdentifier("mapbox_access_token", "string", context.packageName)
        val token = if (resId != 0) context.getString(resId) else ""
        if (token.isBlank()) return@withContext null

        // Mapbox Directions api call
        // Colorado specific bypass reQuired
        // US-6 Loveland Pass coordinates is mandatory hazmat bypass for I-70 Eisenhower Tunnel
        val lovelandPass = Point.fromLngLat(-105.8792, 39.6636)

        // TODO: swap hard values for variables to simplify adding new rules.
        // returns true if start and end are on opposite sides of the Eisenhower Tunnel -105.85 to -105.95
        val crossesEisenhowerTunnel = (start.longitude() > -105.85 && end.longitude() < -105.95) ||
                (start.longitude() < -105.95 && end.longitude() > -105.85)

        // returns true if both points are within the I-70 corridor's north south latitude area 39.4 to 40.1
        val isNearI70Latitude = start.latitude() in 39.4..40.1 && end.latitude() in 39.4..40.1

        val isLovelandDetour = crossesEisenhowerTunnel && isNearI70Latitude

        val waypoints = if (isLovelandDetour) {
            listOf(start, lovelandPass, end)
        } else {
            listOf(start, end)
        }

        // shortened to prevent naming confusion
        val coords = waypoints.joinToString(";") { "${it.longitude()},${it.latitude()}" }

        //val coords = "${start.longitude()},${start.latitude()};${end.longitude()},${end.latitude()}"
        //https://api.mapbox.com/directions/v5/{profile}/{coordinates}
        val urlString = "https://api.mapbox.com/directions/v5/mapbox/driving/" +
                "$coords" +
                "?steps=true" +
                "&alternatives=true" +
                "&geometries=geojson" +
                "&overview=full" +
                "&access_token=$token"

        val connection = URL(urlString).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"

        val responseText = connection.inputStream.bufferedReader().use { it.readText() }
        val routes = JSONObject(responseText).getJSONArray("routes")
        if (routes.length() == 0) return@withContext null

        // Check if a route goes through any roundabouts also known as rotaries
        fun hasRoundabout(routeJson: JSONObject): Boolean {
            val routeLegs = routeJson.getJSONArray("legs")
            for (i in 0 until routeLegs.length()) {
                val routeSteps = routeLegs.getJSONObject(i).getJSONArray("steps")
                for (j in 0 until routeSteps.length()) {
                    val maneuver = routeSteps.getJSONObject(j).getJSONObject("maneuver")
                    val type = maneuver.optString("type", "").lowercase()
                    val instruction = maneuver.optString("instruction", "").lowercase()
                    if (type == "roundabout" || type == "rotary" || instruction.contains("roundabout")) {
                        return true
                    }
                }
            }
            return false
        }

        // Checks if a route JSON object uses major highways/interstates
        fun isHighwayRoute(routeJson: JSONObject): Boolean {
            val routeLegs = routeJson.getJSONArray("legs")
            for (i in 0 until routeLegs.length()) {
                val routeSteps = routeLegs.getJSONObject(i).getJSONArray("steps")
                for (j in 0 until routeSteps.length()) {
                    val roadRef = routeSteps.getJSONObject(j).optString("ref", "")
                    val roadName = routeSteps.getJSONObject(j).optString("name", "")
                    val combined = "$roadRef $roadName".uppercase()
                    // Some possible missing names may need added
                    if (combined.contains("I-") || combined.contains("US-") || combined.contains("HWY") || combined.contains("EXPY")) {
                        return true
                    }
                }
            }
            return false
        }

        // Filter out roundabout routes first and only fall back to all routes only if every option has a roundabout included
        val allRoutes = (0 until routes.length()).map { routes.getJSONObject(it) }
        val noRoundaboutRoutes = allRoutes.filter { !hasRoundabout(it) }
        // Split possible routes into highway vs surface street choices based on turn by turn
        val candidateRoutes = noRoundaboutRoutes.ifEmpty { allRoutes }
        //val candidateRoutes = (0 until routes.length()).map { routes.getJSONObject(it) }
        val shortestRoute = candidateRoutes.minByOrNull { it.getDouble("distance") } ?: routes.getJSONObject(0)
        val highwayRoute = candidateRoutes.filter { isHighwayRoute(it) }.minByOrNull { it.getDouble("distance") }

        // Choose the highway route if it is within 3.0 miles of the shortest street route as that is a reasonable rereoute
        // Converts meters to miles for simplicity
        val maxAllowedGapMeters = 3.0 * 1609.34
        val primaryRoute = if (
            highwayRoute != null &&
            (highwayRoute.getDouble("distance") - shortestRoute.getDouble("distance")) <= maxAllowedGapMeters
        ) {
            highwayRoute
        } else {
            shortestRoute
        }

        // Warning of detour
        val warnings = mutableListOf<String>()
        if (isLovelandDetour) {
            warnings.add("WARNING ⚠ Detoured via US-6 Loveland Pass Eisenhower Tunnel for Hazmat Restriction")
        }
        if (noRoundaboutRoutes.isEmpty() && hasRoundabout(primaryRoute)) {
            warnings.add("WARNING ⚠ Roundabouts Unavoidable")
        }

        val distanceMiles = primaryRoute.getDouble("distance") * 0.000621371
        val durationMinutes = (primaryRoute.getDouble("duration") / 60.0).toInt()

        // Draw the route
        val geometryCoords = primaryRoute.getJSONObject("geometry").getJSONArray("coordinates")
        val routePoints = mutableListOf<Point>()
        for (i in 0 until geometryCoords.length()) {
            val pair = geometryCoords.getJSONArray(i)
            routePoints.add(Point.fromLngLat(pair.getDouble(0), pair.getDouble(1)))
        }

        // Step by step turn directions
        val legs = primaryRoute.getJSONArray("legs")
        val stepsList = mutableListOf<String>()
        for (i in 0 until legs.length()) {
            val stepsArray = legs.getJSONObject(i).getJSONArray("steps")
            for (j in 0 until stepsArray.length()) {
                val maneuver = stepsArray.getJSONObject(j).getJSONObject("maneuver")
                val instruction = maneuver.getString("instruction")
                stepsList.add("${j + 1}. $instruction")
            }
        }

        RouteResult(
            routePoints = routePoints,
            steps = stepsList,
            distanceMiles = distanceMiles,
            durationMinutes = durationMinutes,
            routeWarnings = warnings
        )
    } catch (e: Exception) {
        Log.e("HazmatDirections", "Directions API failed: ${e.message}", e)
        null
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
