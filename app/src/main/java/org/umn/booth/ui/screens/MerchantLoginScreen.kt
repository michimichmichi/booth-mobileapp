package org.umn.booth.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.repository.AuthRepository
import org.umn.booth.data.model.MerchantBusinessType
import org.umn.booth.ui.theme.BoothPrimary
import org.umn.booth.ui.theme.BoothSuccess

data class MerchantAccount(
    val venueId: String,
    val name: String,
    val location: String,
    val defaultEmail: String,
    val imageRes: Int
)

@Composable
fun MerchantLoginScreen(
    onNavigateBack: () -> Unit,
    onLoginSuccess: (org.umn.booth.data.network.MerchantAccountInfo?) -> Unit
) {
    val context = LocalContext.current
    val authRepository = remember { AuthRepository() }
    var emailInput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var fullNameInput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var businessType by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(MerchantBusinessType.RESTAURANT.storageValue) }
    var isSignUp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var formMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Merchant Portal",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = if (isSignUp) "Create merchant account" else "Merchant sign in",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 24.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Manage tables, reservations, check-ins, and your menu from one place.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (isSignUp) {
                OutlinedTextField(
                    value = fullNameInput,
                    onValueChange = { fullNameInput = it },
                    label = { Text("Your name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Business type", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MerchantBusinessType.entries.forEach { option ->
                        val selected = businessType == option.storageValue
                        OutlinedButton(
                            onClick = { businessType = option.storageValue },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        ) { Text(if (option == MerchantBusinessType.SPORTS) "Sports venue" else "Restaurant / café", fontSize = 12.sp) }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                label = { Text("Merchant email") },
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            formMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)) }

            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    formMessage = null
                    val signup = isSignUp
                    scope.launch {
                        try {
                            val email = emailInput.trim()
                            if (!org.umn.booth.data.model.isValidEmail(email) || passwordInput.length < 6 || passwordInput.isBlank() || (signup && fullNameInput.isBlank())) {
                                formMessage = "Enter your name, a valid email, and a password of at least 6 characters."
                                return@launch
                            }
                            authRepository.signOut()
                            val valid = if (signup) {
                                authRepository.signUp(email, passwordInput, fullNameInput, "")
                            } else {
                                authRepository.signIn(email, passwordInput)
                            }
                            if (valid) {
                                if (!authRepository.isAuthenticated()) {
                                    formMessage = "Account created. Check your email to verify it, then sign in."
                                    isSignUp = false
                                    return@launch
                                }
                                val merchantAccount = if (signup) {
                                    val venueId = authRepository.createMerchantVenue(fullNameInput, businessType) ?: ""
                                    val selectedType = MerchantBusinessType.entries.firstOrNull { it.storageValue == businessType }
                                        ?: MerchantBusinessType.RESTAURANT
                                    if (venueId.isBlank()) null else org.umn.booth.data.network.MerchantAccountInfo(venueId, selectedType)
                                } else {
                                    authRepository.getMerchantAccount()
                                }
                                if (signup && merchantAccount == null) {
                                    authRepository.signOut()
                                    formMessage = "No unassigned branch is available yet."
                                } else if (!signup || merchantAccount != null) {
                                    onLoginSuccess(merchantAccount)
                                } else {
                                    authRepository.signOut()
                                    formMessage = "This account could not be identified."
                                }
                            } else {
                                val authError = authRepository.lastAuthError.orEmpty()
                                if (signup && (authError.contains("rate", ignoreCase = true) || authError.contains("too many", ignoreCase = true) || authError.contains("exceeded", ignoreCase = true))) {
                                    isSignUp = false
                                    formMessage = "Signup email limit reached. Try signing in with this email, or wait before creating another account."
                                } else {
                                    formMessage = authError.takeIf { it.isNotBlank() }
                                        ?: if (signup) "Couldn’t create your account. Check your details." else "Incorrect email or password."
                                }
                            }
                        } finally {
                            isSubmitting = false
                        }
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = if (isSubmitting) "Please wait…" else if (isSignUp) "Create account" else "Sign in to dashboard →",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (isSignUp) "Already have an account? Sign in" else "New merchant? Create an account",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(enabled = !isSubmitting) {
                        isSignUp = !isSignUp
                        formMessage = null
                    }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
