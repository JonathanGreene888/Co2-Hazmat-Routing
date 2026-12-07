package com.example.hazmatloadboard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun  AuthLogin(
    onAuthSuccess: (driverId: String, truckId: String) -> Unit
) {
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
                if (driverId.isBlank() || truckId.isBlank() || password.isBlank()) {
                    errorMessage = "Driver ID, Truck ID, and Password are required"
                } else {
                    onAuthSuccess(driverId.trim(), truckId.trim())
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