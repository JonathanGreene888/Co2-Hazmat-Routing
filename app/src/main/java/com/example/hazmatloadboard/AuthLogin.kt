package com.example.hazmatloadboard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun AuthLogin(
    onAuthSuccess: (driverId: String, truckId: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var isRegisterMode by remember { mutableStateOf(false) }
    var driverId by remember { mutableStateOf("") }
    var truckId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isRegisterMode) "Registration" else "CO2 Hazmat Login",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = driverId,
            onValueChange = { driverId = it },
            label = { Text("Driver ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = truckId,
            onValueChange = { truckId = it },
            label = { Text("Truck ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        errorMessage?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val cleanDriverId = driverId.trim()
                val cleanTruckId = truckId.trim()

                if (cleanDriverId.isBlank() || cleanTruckId.isBlank() || password.isBlank()) {
                    errorMessage = "Driver ID, Truck ID, and Password are required"
                    return@Button
                }

                coroutineScope.launch {
                    val dao = AppDatabase.getDatabase(context.applicationContext).loginDao()

                    if (isRegisterMode) {
                        val newUser = User(
                            driverId = cleanDriverId,
                            truckId = cleanTruckId,
                            passwordHash = password,
                            isLoggedIn = true
                        )
                        dao.logoutAll()
                        dao.saveUser(newUser)
                        onAuthSuccess(cleanDriverId, cleanTruckId)
                    } else {
                        val existingUser = dao.getUserById(cleanDriverId)
                        if (existingUser != null && existingUser.passwordHash == password) {
                            dao.logoutAll()
                            dao.saveUser(
                                existingUser.copy(
                                    truckId = cleanTruckId,
                                    isLoggedIn = true,
                                    lastUpdated = System.currentTimeMillis()
                                )
                            )
                            onAuthSuccess(cleanDriverId, cleanTruckId)
                        } else {
                            errorMessage = "Invalid credentials or driver not registered locally"
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isRegisterMode) "Register" else "Log In")
        }

        TextButton(onClick = {
            isRegisterMode = !isRegisterMode
            errorMessage = null
        }) {
            Text(
                if (isRegisterMode) "Already have an account? Log In"
                else "New driver? Register here"
            )
        }
    }
}