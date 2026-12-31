package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LocalTimerCache
import com.example.data.ProductivityRepository
import com.example.notifications.NotificationHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.MainScaffold
import com.example.ui.theme.My2027Theme
import com.example.viewmodel.ProductivityViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var deepLinkTaskId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkTaskId = intent?.getStringExtra(NotificationHelper.EXTRA_START_TASK_DEEP_LINK)
        setContent {
            My2027Root(
                deepLinkTaskId = deepLinkTaskId,
                onDeepLinkConsumed = { deepLinkTaskId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val taskId = intent.getStringExtra(NotificationHelper.EXTRA_START_TASK_DEEP_LINK)
        if (!taskId.isNullOrBlank()) {
            deepLinkTaskId = taskId
        }
    }
}

@Composable
private fun My2027Root(
    deepLinkTaskId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        My2027Theme {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: ProductivityViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        ProductivityViewModel(
                            repository = ProductivityRepository(db),
                            localCache = LocalTimerCache(app.applicationContext),
                            appContext = app.applicationContext,
                            currentUserId = uid
                        )
                    }
                }
            )
            val prefs by viewModel.preferencesState.collectAsStateWithLifecycle()
            My2027Theme(
                themeMode = prefs.themeModeEnum,
                accentColor = prefs.accentColorEnum
            ) {
                MainScaffold(
                    viewModel = viewModel,
                    deepLinkTaskId = deepLinkTaskId,
                    onDeepLinkConsumed = onDeepLinkConsumed
                )
            }
        }
    }
}
