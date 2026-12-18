package org.umn.booth

import android.Manifest
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.google.firebase.messaging.FirebaseMessaging
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.umn.booth.data.sync.BoothSyncWorker
import java.util.concurrent.TimeUnit
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import org.umn.booth.navigation.BoothNavGraph
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.sync.InvitationNotificationManager
import org.umn.booth.ui.screens.ExploreScreen
import org.umn.booth.ui.screens.FaceVerificationScreen
import org.umn.booth.ui.screens.FloorPlanScreen
import org.umn.booth.ui.screens.PreOrderScreen
import org.umn.booth.ui.screens.RegistrationScreen
import org.umn.booth.ui.screens.ReservationPassScreen
import org.umn.booth.ui.screens.ReviewFeedbackScreen
import org.umn.booth.ui.screens.RoleSelectionScreen
import org.umn.booth.ui.screens.VenueDetailScreen
import org.umn.booth.ui.theme.BOOTHTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SupabaseClient.initialize(this)
        scheduleBackgroundSync()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        lifecycleScope.launch { SupabaseClient.saveFcmToken(task.result) }
                    }
                }
                while (true) {
                    SupabaseClient.refreshSession()
                    InvitationNotificationManager.notifyPending(
                        this@MainActivity,
                        BoothRepository(this@MainActivity).getPendingTableInvitations()
                    )
                    delay(30_000)
                }
            }
        }
        enableEdgeToEdge()
        requestNotificationPermission()
        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkTheme by rememberSaveable { mutableStateOf(systemDark) }
            BOOTHTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BoothNavGraph(
                        darkTheme = darkTheme,
                        onDarkThemeChange = { darkTheme = it }
                    )
                }
            }
        }
    }

    private fun scheduleBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<BoothSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "booth-background-sync",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4202)
        }
    }
}

@Preview(name = "0. Full Interactive App Flow (Clickable)", showBackground = true, showSystemUi = true)
@Composable
fun PreviewFullAppFlow() {
    BOOTHTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            BoothNavGraph()
        }
    }
}

@Preview(name = "0. Splash Screen (Slide 4 Left)", showBackground = true, showSystemUi = true)
@Composable
fun PreviewSplashScreen() {
    BOOTHTheme {
        org.umn.booth.ui.screens.SplashScreen(onTimeout = {})
    }
}

@Preview(name = "1. Role Selection", showBackground = true, showSystemUi = true)
@Composable
fun PreviewRoleSelection() {
    BOOTHTheme {
        RoleSelectionScreen(
            onContinue = {},
            onLoginClick = {}
        )
    }
}

@Preview(name = "2. Registration Form", showBackground = true, showSystemUi = true)
@Composable
fun PreviewRegistration() {
    BOOTHTheme {
        RegistrationScreen(
            onNavigateBack = {},
            onContinue = { _, _, _, _ -> },
            onLoginClick = {}
        )
    }
}

@Preview(name = "2b. Profile Picture Upload", showBackground = true, showSystemUi = true)
@Composable
fun PreviewProfilePicture() {
    BOOTHTheme {
        org.umn.booth.ui.screens.ProfilePictureScreen(
            userInitials = "AR",
            onNavigateBack = {},
            onContinue = {}
        )
    }
}

@Preview(name = "3. Face Verification", showBackground = true, showSystemUi = true)
@Composable
fun PreviewFaceVerification() {
    BOOTHTheme {
        FaceVerificationScreen(
            onNavigateBack = {},
            onVerificationSuccess = {}
        )
    }
}

@Preview(name = "4. Explore Dashboard", showBackground = true, showSystemUi = true)
@Composable
fun PreviewExplore() {
    BOOTHTheme {
        ExploreScreen(
            userInitials = "AR",
            onVenueClick = {},
            onJoinTableWithCode = {},
            onReservationsClick = {},
            onCommunityClick = {},
            onFriendsClick = {},
            onProfileClick = {}
        )
    }
}

@Preview(name = "5. Venue Detail", showBackground = true, showSystemUi = true)
@Composable
fun PreviewVenueDetail() {
    BOOTHTheme {
        VenueDetailScreen(
            venueId = "kopi-nako-serpong",
            onNavigateBack = {},
            onBrowseSeatsClick = {},
            onReservationsClick = {},
            onCommunityClick = {},
            onProfileClick = {}
        )
    }
}

@Preview(name = "6. Floor Plan & Join Table", showBackground = true, showSystemUi = true)
@Composable
fun PreviewFloorPlan() {
    BOOTHTheme {
        FloorPlanScreen(
            venueId = "kopi-nako-serpong",
            onNavigateBack = {},
            onProceedToPreOrder = {}
        )
    }
}

@Preview(name = "7. Pre-Order Menu", showBackground = true, showSystemUi = true)
@Composable
fun PreviewPreOrder() {
    BOOTHTheme {
        PreOrderScreen(
            tableId = "tbl-04",
            onNavigateBack = {},
            onConfirmAndPay = { _, _ -> }
        )
    }
}

@Preview(name = "8. Reservation Pass Ticket", showBackground = true, showSystemUi = true)
@Composable
fun PreviewReservationPass() {
    BOOTHTheme {
        ReservationPassScreen(
            onNavigateBack = {},
            onFinishSession = {}
        )
    }
}

@Preview(name = "9. Review & Feedback", showBackground = true, showSystemUi = true)
@Composable
fun PreviewReviewFeedback() {
    BOOTHTheme {
        ReviewFeedbackScreen(
            onNavigateBack = {},
            onSubmitSuccess = {}
        )
    }
}

@Preview(name = "10. Community & Joined Circles", showBackground = true, showSystemUi = true)
@Composable
fun PreviewCommunity() {
    BOOTHTheme {
        org.umn.booth.ui.screens.CommunityScreen(
            userInitials = "AR",
            onExploreClick = {},
            onReservationsClick = {},
            onFriendsClick = {},
            onProfileClick = {},
            onCommunityTableClick = {}
        )
    }
}

@Preview(name = "11. User Profile", showBackground = true, showSystemUi = true)
@Composable
fun PreviewProfile() {
    BOOTHTheme {
        org.umn.booth.ui.screens.ProfileScreen(
            userInitials = "AR",
            userName = "Your profile",
            userEmail = "",
            onExploreClick = {},
            onReservationsClick = {},
            onCommunityClick = {},
            onSignOutClick = {}
        )
    }
}
