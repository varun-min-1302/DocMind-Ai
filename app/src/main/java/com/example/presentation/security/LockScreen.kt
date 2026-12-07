package com.example.presentation.security

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.fragment.app.FragmentActivity
import com.example.data.security.SecurityManager
import com.example.data.security.VaultAuthState
import com.example.ui.theme.SwissArchival

@Composable
fun LockScreen(
    securityManager: SecurityManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val authState by securityManager.authState.collectAsState()
    var pinInput by remember { mutableStateOf("") }

    // Prevent Android Back button from escaping the lock screen.
    // Fails closed by sending the task to background.
    val activity = context as? Activity
    BackHandler {
        activity?.moveTaskToBack(true)
    }

    // Biometric trigger lifecycle: only launch when in BiometricAuthenticating state
    LaunchedEffect(authState) {
        if (authState is VaultAuthState.BiometricAuthenticating && context is FragmentActivity) {
            securityManager.authenticateWithBiometrics(context)
        }
    }

    val swiss = SwissArchival.palette
    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("lock_screen"),
        color = swiss.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Protective Swiss Archival security icon container
            Surface(
                modifier = Modifier.size(72.dp),
                shape = RoundedCornerShape(18.dp),
                color = swiss.paper,
                border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Vault Locked",
                        tint = swiss.accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Unlock DocMind",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Your documents are protected.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Mutually exclusive active authentication UI
            when (val state = authState) {
                is VaultAuthState.BiometricAuthenticating -> {
                    // Biometric-first mode: System prompt is active.
                    // ZERO PIN keypad or textfield is displayed.
                    Text(
                        text = "Use your fingerprint or face to continue.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    OutlinedButton(
                        onClick = {
                            if (context is FragmentActivity) {
                                securityManager.authenticateWithBiometrics(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(0.85f)
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Touch sensor to unlock")
                    }

                    if (securityManager.isPinEnabled()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        TextButton(
                            onClick = {
                                securityManager.requestPinFallback("Use your PIN to unlock DocMind.")
                            }
                        ) {
                            Text("Use PIN instead")
                        }
                    }
                }

                is VaultAuthState.PinRequired, is VaultAuthState.AuthenticatingPin -> {
                    val errorMessage = (state as? VaultAuthState.PinRequired)?.errorMessage
                    val isError = errorMessage != null && errorMessage.contains("Incorrect")

                    Text(
                        text = errorMessage ?: "Enter your PIN",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        fontWeight = if (isError) FontWeight.SemiBold else FontWeight.Normal
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all(Char::isDigit)) {
                                pinInput = input
                                if (input.length == 4) {
                                    val verified = securityManager.verifyPin(input)
                                    if (!verified) {
                                        pinInput = ""
                                    }
                                }
                            }
                        },
                        label = { Text("4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_input_field")
                    )

                    val canRetryBio = (state as? VaultAuthState.PinRequired)?.canRetryBiometric == true
                    if (canRetryBio) {
                        Spacer(modifier = Modifier.height(20.dp))
                        TextButton(
                            onClick = {
                                pinInput = ""
                                securityManager.retryBiometric()
                            }
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Try biometric again")
                        }
                    }
                }

                is VaultAuthState.Locked -> {
                    Text(
                        text = state.message ?: "Biometric verification wasn't completed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )

                    if (securityManager.canAuthenticateWithBiometrics()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { securityManager.retryBiometric() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Try biometric again")
                        }
                    }
                }

                is VaultAuthState.Unlocked -> {
                    // Vault unlocked; transition occurs automatically
                }
            }
        }
    }
}
