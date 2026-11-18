package com.example.turfbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.turfbook.data.Repo
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.launch

private fun friendlyError(e: Exception): String = when (e) {
    is FirebaseAuthUserCollisionException -> "This phone number is already registered. Please log in."
    is FirebaseAuthInvalidUserException -> "No account found for this phone number."
    is FirebaseAuthInvalidCredentialsException -> "Wrong phone number or password."
    else -> e.localizedMessage ?: "Something went wrong. Check your internet and try again."
}

@Composable
fun AuthScreen() {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var nid by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("⚽", fontSize = 56.sp)
        Text("TurfBook", color = Green, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            if (register) "Create your account to book turf slots." else "Log in to book your slot.",
            color = Muted,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(8.dp))

        if (register) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
        }
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
            label = { Text("Phone number (01XXXXXXXXX)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )
        if (register) {
            OutlinedTextField(
                value = nid,
                onValueChange = { nid = it.filter { c -> c.isDigit() }.take(17) },
                label = { Text("NID number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
        }
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password (min 6 characters)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        )

        if (register) {
            Text(
                "Your account will be checked by the admin using your phone and NID before you can book.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        error?.let { Text(it, color = Danger, fontSize = 14.sp) }

        BigButton(
            text = if (register) "Create account" else "Log in",
            busy = busy,
            onClick = {
                error = null
                val problem = when {
                    register && name.trim().length < 2 -> "Enter your full name."
                    !Regex("^01[3-9][0-9]{8}$").matches(phone) -> "Enter a valid 11-digit phone number starting with 01."
                    register && nid.length !in listOf(10, 13, 17) -> "NID must be 10, 13 or 17 digits."
                    password.length < 6 -> "Password must be at least 6 characters."
                    else -> null
                }
                if (problem != null) {
                    error = problem
                } else {
                    scope.launch {
                        busy = true
                        try {
                            if (register) Repo.register(name.trim(), phone, nid, password)
                            else Repo.login(phone, password)
                        } catch (e: Exception) {
                            error = friendlyError(e)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
        TextButton(
            onClick = { register = !register; error = null },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (register) "Already have an account? Log in" else "New here? Create an account",
                color = Green,
            )
        }
    }
}

/** Shown while the admin has not approved the account yet (or it is blocked / still loading). */
@Composable
fun WaitingScreen(title: String, message: String, showSpinner: Boolean = false) {
    val ctx = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (showSpinner) "⏳" else "🔒", fontSize = 56.sp)
        Spacer(Modifier.height(16.dp))
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = { Repo.logout() }, shape = RoundedCornerShape(14.dp)) {
            Text("Log out", color = Color.White)
        }
    }
}
