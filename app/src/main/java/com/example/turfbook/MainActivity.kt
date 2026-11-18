package com.example.turfbook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.turfbook.data.Repo
import com.example.turfbook.data.TurfConfig
import com.example.turfbook.data.UserState
import com.example.turfbook.ui.AdminApp
import com.example.turfbook.ui.AuthScreen
import com.example.turfbook.ui.Bg
import com.example.turfbook.ui.CustomerApp
import com.example.turfbook.ui.TurfTheme
import com.example.turfbook.ui.WaitingScreen
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            TurfTheme {
                Box(Modifier.fillMaxSize().background(Bg)) { AppRoot() }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val config by remember { Repo.configFlow() }.collectAsState(initial = TurfConfig())

    val currentUid = uid
    if (currentUid == null) {
        AuthScreen()
    } else {
        SignedInRoot(currentUid, config)
    }
}

@Composable
private fun SignedInRoot(uid: String, config: TurfConfig) {
    val state by remember(uid) { Repo.userFlow(uid) }.collectAsState(initial = UserState.Loading)

    when (val s = state) {
        UserState.Loading -> WaitingScreen("Loading…", "Please wait.", showSpinner = true)
        UserState.Missing -> WaitingScreen(
            "Setting up your profile…",
            "If this takes more than a few seconds, log out and try again.",
            showSpinner = true,
        )
        is UserState.Ready -> {
            val user = s.user
            when {
                user.role == "admin" -> AdminApp(user, config)
                user.status == "approved" -> CustomerApp(user, config)
                user.status == "blocked" -> WaitingScreen(
                    "Account blocked",
                    "Please contact the admin.",
                )
                else -> WaitingScreen(
                    "Waiting for approval",
                    "Hi ${user.name}! The admin is checking your phone and NID. You'll get access here as soon as you are approved.",
                    showSpinner = true,
                )
            }
        }
    }
}
