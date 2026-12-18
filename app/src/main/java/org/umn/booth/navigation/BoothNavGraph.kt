package org.umn.booth.navigation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.umn.booth.ui.screens.CommunityScreen
import org.umn.booth.ui.screens.CustomerLoginScreen
import org.umn.booth.ui.screens.ExploreScreen
import org.umn.booth.ui.screens.FaceVerificationScreen
import org.umn.booth.ui.screens.FriendsScreen
import org.umn.booth.ui.screens.FloorPlanScreen
import org.umn.booth.ui.screens.MerchantDashboardScreen
import org.umn.booth.ui.screens.MerchantLoginScreen
import org.umn.booth.ui.screens.PreOrderScreen
import org.umn.booth.ui.screens.ProfilePictureScreen
import org.umn.booth.ui.screens.PaymentScreen
import org.umn.booth.ui.screens.ProfileScreen
import org.umn.booth.ui.screens.RegistrationScreen
import org.umn.booth.ui.screens.ReservationPassScreen
import org.umn.booth.ui.screens.ReviewFeedbackScreen
import org.umn.booth.ui.screens.RoleSelectionScreen
import org.umn.booth.ui.screens.SplashScreen
import org.umn.booth.ui.screens.UserRole
import org.umn.booth.ui.screens.VenueDetailScreen
import org.umn.booth.data.network.SupabaseClient
import org.umn.booth.data.repository.BoothRepository
import org.umn.booth.data.model.isMerchantSetupComplete

sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object RoleSelection : Screen("role_selection")
    data object Registration : Screen("registration")
    data object CustomerLogin : Screen("customer_login")
    data object ProfilePicture : Screen("profile_picture")
    data object FaceVerification : Screen("face_verification")
    data object Explore : Screen("explore")
    data object VenueDetail : Screen("venue_detail/{venueId}") {
        fun createRoute(venueId: String) = "venue_detail/$venueId"
    }
    data object FloorPlan : Screen("floor_plan/{venueId}") {
        fun createRoute(venueId: String) = "floor_plan/$venueId"
    }
    data object PreOrder : Screen("pre_order/{tableId}") {
        fun createRoute(tableId: String) = "pre_order/$tableId"
    }
    data object Payment : Screen("payment/{tableId}/{amount}/{itemsSummary}") {
        fun createRoute(tableId: String, amount: Int, itemsSummary: String) =
            "payment/$tableId/$amount/${Uri.encode(itemsSummary)}"
    }
    data object ReservationPass : Screen("reservation_pass")
    data object ReviewFeedback : Screen("review_feedback")
    data object Community : Screen("community")
    data object Friends : Screen("friends")
    data object Profile : Screen("profile")
    data object MerchantLogin : Screen("merchant_login")
    data object MerchantSetup : Screen("merchant_setup/{venueId}") {
        fun createRoute(venueId: String) = "merchant_setup/$venueId"
    }
    data object MerchantDashboard : Screen("merchant_dashboard/{venueId}") {
        fun createRoute(venueId: String) = "merchant_dashboard/$venueId"
    }
}

@Composable
fun BoothNavGraph(
    darkTheme: Boolean = false,
    onDarkThemeChange: (Boolean) -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val session = viewModel<BoothSessionViewModel>()
    val repository = remember { BoothRepository(context) }
    var registeredUserInitials by remember { mutableStateOf("?") }
    var registeredUserName by remember { mutableStateOf("Your profile") }
    var registeredUserEmail by remember { mutableStateOf("") }
    val userProfileBitmap = session.userProfileBitmap
    var pendingInviteCode by remember { mutableStateOf("") }
    var pendingFriendTableSessionId by remember { mutableStateOf<String?>(null) }
    var pendingSignupName by rememberSaveable { mutableStateOf("") }
    var pendingSignupEmail by rememberSaveable { mutableStateOf("") }
    var pendingSignupPhone by rememberSaveable { mutableStateOf("") }
    val pendingSignupPassword = session.pendingSignupPassword
    val pendingSignupPhoto = session.pendingSignupPhoto
    val isCompletingRegistration = session.isCompletingRegistration
    val completionError = session.completionError
    var splashHandled by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        var firstCheck = true
        while (true) {
            val hadPendingChanges = repository.pendingSyncCount() > 0
            if (firstCheck || hadPendingChanges) syncStatus = "Syncing…"
            repository.syncPendingChanges()
            val currentStatus = repository.syncStatusLabel()
            when {
                currentStatus == "Offline" -> syncStatus = "Offline"
                currentStatus.startsWith("Pending") -> syncStatus = currentStatus
                firstCheck -> {
                    syncStatus = "Synced"
                    delay(1_500)
                    syncStatus = null
                }
                else -> syncStatus = null
            }
            firstCheck = false
            delay(5_000)
        }
    }
    val sessionRefresh = remember { CompletableDeferred<Boolean>() }

    fun clearPendingSignup() {
        pendingSignupName = ""
        pendingSignupEmail = ""
        pendingSignupPhone = ""
        session.pendingSignupPassword = ""
        session.pendingSignupPhoto = null
        session.completionError = null
    }

    fun navigateBackToAuth() {
        if (!navController.popBackStack()) {
            navController.navigate(Screen.RoleSelection.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    fun navigateBottomTab(route: String) {
        if (navController.currentDestination?.route == route) return
        if (route == Screen.Explore.route) {
            navController.navigate(route) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        } else {
            navController.navigate(route) {
                popUpTo(Screen.Explore.route) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    fun openMerchantVenue(venueId: String) {
        scope.launch {
            repository.getVenues()
            val setupComplete = repository.getVenueById(venueId)?.let(::isMerchantSetupComplete) == true
            val route = if (setupComplete) Screen.MerchantDashboard.createRoute(venueId) else Screen.MerchantSetup.createRoute(venueId)
            navController.navigate(route) { popUpTo(0) { inclusive = true } }
        }
    }

    LaunchedEffect(Unit) {
        sessionRefresh.complete(SupabaseClient.refreshSession())
        SupabaseClient.getCurrentProfile()?.let { profile ->
            if (profile.first.isNotBlank()) {
                registeredUserName = profile.first
                registeredUserInitials = profile.first.trim().split(" ").filter { it.isNotBlank() }
                    .map { it.first().uppercase() }.take(2).joinToString("")
            }
            if (profile.second.isNotBlank()) registeredUserEmail = profile.second
        }
        if (SupabaseClient.isAuthenticated()) {
            val avatarUrl = SupabaseClient.getCurrentProfileAvatarUrl()
            session.userProfileBitmap = avatarUrl?.let { SupabaseClient.downloadImageBitmap(it) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        modifier = Modifier.fillMaxSize()
    ) {

        composable(Screen.Splash.route) {
            SplashScreen(
                onTimeout = {
                    if (splashHandled) return@SplashScreen
                    splashHandled = true
                    scope.launch {
                        sessionRefresh.await()
                        val nextRoute = if (SupabaseClient.isAuthenticated()) {
                            val avatar = SupabaseClient.getCurrentProfileAvatarUrl()
                            val merchantVenue = SupabaseClient.getLinkedMerchantVenue()
                            val merchantSetupComplete = merchantVenue?.let {
                                repository.getVenues()
                                repository.getVenueById(it)?.let(::isMerchantSetupComplete) == true
                            } == true
                            when {
                                merchantVenue != null -> if (merchantSetupComplete) {
                                    Screen.MerchantDashboard.createRoute(merchantVenue)
                                } else {
                                    Screen.MerchantSetup.createRoute(merchantVenue)
                                }
                                !avatar.isNullOrBlank() && SupabaseClient.getCurrentProfileFaceVerified() != true -> {
                                    if (userProfileBitmap == null) {
                                        session.userProfileBitmap = SupabaseClient.downloadImageBitmap(avatar)
                                    }
                                    if (userProfileBitmap != null) Screen.FaceVerification.route else Screen.Explore.route
                                }
                                else -> Screen.Explore.route
                            }
                        } else Screen.RoleSelection.route
                        navController.navigate(nextRoute) { popUpTo(Screen.Splash.route) { inclusive = true } }
                    }
                }
            )
        }

        composable(Screen.RoleSelection.route) {
            LaunchedEffect(Unit) { clearPendingSignup() }
            RoleSelectionScreen(
                onContinue = { role ->
                    if (role == UserRole.MERCHANT) {
                        navController.navigate(Screen.MerchantLogin.route)
                    } else {
                        navController.navigate(Screen.Registration.route)
                    }
                },
                onLoginClick = {
                    navController.navigate(Screen.CustomerLogin.route)
                }
            )
        }

        composable(Screen.Registration.route) {
            RegistrationScreen(
                onNavigateBack = { navigateBackToAuth() },
                onContinue = { name, email, phone, password ->
                    registeredUserName = name
                    registeredUserEmail = email
                    val initials = name.trim().split(" ")
                        .filter { it.isNotEmpty() }
                        .map { it.first().uppercase() }
                        .take(2)
                        .joinToString("")
                    if (initials.isNotEmpty()) {
                        registeredUserInitials = initials
                    }
                    pendingSignupName = name
                    pendingSignupEmail = email
                    pendingSignupPhone = phone
                    session.pendingSignupPassword = password
                    session.pendingSignupPhoto = null
                    session.completionError = null
                    navController.navigate(Screen.ProfilePicture.route)
                },
                onLoginClick = {
                    navController.navigate(Screen.CustomerLogin.route) {
                        popUpTo(Screen.RoleSelection.route) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.CustomerLogin.route) {
            CustomerLoginScreen(
                onNavigateBack = { navigateBackToAuth() },
                onCreateAccount = {
                    navController.navigate(Screen.Registration.route) {
                        popUpTo(Screen.RoleSelection.route) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onLoginSuccess = { merchantAccount ->
                    clearPendingSignup()
                    if (merchantAccount != null) {
                        if (merchantAccount.venueId.isNotBlank()) {
                            openMerchantVenue(merchantAccount.venueId)
                        } else {
                            Toast.makeText(context, "Merchant setup is incomplete.", Toast.LENGTH_LONG).show()
                            SupabaseClient.signOut()
                        }
                    } else {
                        scope.launch {
                        var profileEmail = registeredUserEmail
                        SupabaseClient.getCurrentProfile()?.let { profile ->
                            if (profile.first.isNotBlank()) {
                                registeredUserName = profile.first
                                registeredUserInitials = profile.first.trim().split(" ").filter { it.isNotBlank() }
                                    .map { it.first().uppercase() }.take(2).joinToString("")
                            }
                            if (profile.second.isNotBlank()) {
                                registeredUserEmail = profile.second
                                profileEmail = profile.second
                            }
                        }
                        val avatarUrl = SupabaseClient.getCurrentProfileAvatarUrl()
                        session.userProfileBitmap = avatarUrl?.let { SupabaseClient.downloadImageBitmap(it) }
                        var verificationSaved = false
                        val pendingPrefs = context.getSharedPreferences("booth_pending_verification", Context.MODE_PRIVATE)
                        val pendingEmail = pendingPrefs.getString("email", null)
                        val pendingFile = java.io.File(context.filesDir, "pending_avatar.jpg")
                        if (!pendingEmail.isNullOrBlank() && pendingEmail.equals(profileEmail, ignoreCase = true) && pendingFile.exists()) {
                            val pendingBitmap = BitmapFactory.decodeFile(pendingFile.absolutePath)
                            if (pendingBitmap != null) {
                                val imageUrl = SupabaseClient.uploadProfileImage(pendingEmail, pendingBitmap)
                                if (imageUrl != null && SupabaseClient.saveProfileAvatar(imageUrl) && SupabaseClient.markFaceVerified()) {
                                    if (session.userProfileBitmap == null) session.userProfileBitmap = pendingBitmap
                                    pendingPrefs.edit().clear().apply()
                                    pendingFile.delete()
                                    verificationSaved = true
                                } else {
                                    session.userProfileBitmap = pendingBitmap
                                }
                            }
                        }
                        val nextRoute = if (!verificationSaved && userProfileBitmap != null && SupabaseClient.getCurrentProfileFaceVerified() != true) {
                            Screen.FaceVerification.route
                        } else {
                            Screen.Explore.route
                        }
                        navController.navigate(nextRoute) {
                            popUpTo(0) { inclusive = true }
                        }
                        }
                    }
                }
            )
        }

        composable(Screen.ProfilePicture.route) {
            ProfilePictureScreen(
                userInitials = registeredUserInitials,
                onNavigateBack = { navigateBackToAuth() },
                onContinue = { bitmap ->
                    if (bitmap == null) {
                        Toast.makeText(context, "Capture a profile photo before continuing.", Toast.LENGTH_LONG).show()
                    } else {
                        session.userProfileBitmap = bitmap
                        session.pendingSignupPhoto = bitmap
                        session.completionError = null
                        navController.navigate(Screen.FaceVerification.route)
                    }
                }
            )
        }

        composable(Screen.FaceVerification.route) {
            FaceVerificationScreen(
                profileBitmap = userProfileBitmap,
                userInitials = registeredUserInitials,
                isCompleting = isCompletingRegistration,
                completionError = completionError,
                onNavigateBack = { navigateBackToAuth() },
                onVerificationSuccess = {
                    if (!isCompletingRegistration) {
                        session.isCompletingRegistration = true
                        session.completionError = null
                        scope.launch {
                            try {
                                if (pendingSignupEmail.isBlank()) {
                                    if (SupabaseClient.markFaceVerified()) {
                                        navController.navigate(Screen.Explore.route) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    } else {
                                        session.completionError = "Couldn’t save face verification. Try again."
                                    }
                                    return@launch
                                }

                                if (!SupabaseClient.isAuthenticated()) {
                                    val ok = SupabaseClient.signUp(pendingSignupEmail, pendingSignupPassword, pendingSignupName, pendingSignupPhone)
                                    if (!ok) {
                                        session.completionError = SupabaseClient.lastAuthError ?: "Couldn’t create your account."
                                        return@launch
                                    }
                                    if (!SupabaseClient.isAuthenticated()) {
                                        pendingSignupPhoto?.let { photo ->
                                            context.getSharedPreferences("booth_pending_verification", Context.MODE_PRIVATE)
                                                .edit().putString("email", pendingSignupEmail.trim()).apply()
                                            runCatching {
                                                context.openFileOutput("pending_avatar.jpg", Context.MODE_PRIVATE).use { out ->
                                                    photo.compress(Bitmap.CompressFormat.JPEG, 88, out)
                                                }
                                            }
                                        }
                                        Toast.makeText(context, "Account created. Verify your email, then sign in.", Toast.LENGTH_LONG).show()
                                        clearPendingSignup()
                                        navController.navigate(Screen.CustomerLogin.route) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                        return@launch
                                    }
                                }

                                val photo = pendingSignupPhoto
                                if (photo == null) {
                                    session.completionError = "Go back to the profile picture step and choose a photo."
                                    return@launch
                                }
                                val imageUrl = SupabaseClient.uploadProfileImage(pendingSignupEmail, photo)
                                if (imageUrl == null || !SupabaseClient.saveProfileAvatar(imageUrl)) {
                                    session.completionError = "Couldn’t save your profile photo. Try again."
                                    return@launch
                                }
                                if (!SupabaseClient.markFaceVerified()) {
                                    session.completionError = "Couldn’t save face verification. Try again."
                                    return@launch
                                }

                                clearPendingSignup()
                                navController.navigate(Screen.Explore.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            } finally {
                                session.isCompletingRegistration = false
                            }
                        }
                    }
                }
            )
        }

        composable(Screen.Explore.route) {
            ExploreScreen(
                userInitials = registeredUserInitials,
                onVenueClick = { venueId ->
                    navController.navigate(Screen.VenueDetail.createRoute(venueId))
                },
                onJoinTableWithCode = { code ->
                    pendingInviteCode = code
                    navigateBottomTab(Screen.Community.route)
                },
                onReservationsClick = {
                    navigateBottomTab(Screen.ReservationPass.route)
                },
                onCommunityClick = {
                    navigateBottomTab(Screen.Community.route)
                },
                onFriendsClick = {
                    navigateBottomTab(Screen.Friends.route)
                },
                onProfileClick = {
                    navigateBottomTab(Screen.Profile.route)
                }
            )
        }

        composable(
            route = Screen.VenueDetail.route,
            arguments = listOf(
                navArgument("venueId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
                val venueId = backStackEntry.arguments?.getString("venueId").orEmpty()
            VenueDetailScreen(
                venueId = venueId,
                onNavigateBack = { navController.popBackStack() },
                onBrowseSeatsClick = { id: String ->
                    navController.navigate(Screen.FloorPlan.createRoute(id))
                },
                onReservationsClick = {
                    navigateBottomTab(Screen.ReservationPass.route)
                },
                onCommunityClick = {
                    navigateBottomTab(Screen.Community.route)
                },
                onFriendsClick = {
                    navigateBottomTab(Screen.Friends.route)
                },
                onProfileClick = {
                    navigateBottomTab(Screen.Profile.route)
                }
            )
        }

        composable(
            route = Screen.FloorPlan.route,
            arguments = listOf(
                navArgument("venueId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val venueId = backStackEntry.arguments?.getString("venueId").orEmpty()
            FloorPlanScreen(
                venueId = venueId,
                userInitials = registeredUserInitials,
                userName = registeredUserName,
                onNavigateBack = { navController.popBackStack() },
                onProceedToPreOrder = { tableId ->
                    navController.navigate(Screen.PreOrder.createRoute(tableId))
                },
                onInviteFriends = { tableSessionId ->
                    pendingFriendTableSessionId = tableSessionId
                    navigateBottomTab(Screen.Friends.route)
                }
            )
        }

        composable(
            route = Screen.PreOrder.route,
            arguments = listOf(
                navArgument("tableId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val tableId = backStackEntry.arguments?.getString("tableId").orEmpty()
            PreOrderScreen(
                tableId = tableId,
                onNavigateBack = { navController.popBackStack() },
                onConfirmAndPay = { amount, summary ->
                    navController.navigate(Screen.Payment.createRoute(tableId, amount, summary))
                }
            )
        }

        composable(
            route = Screen.Payment.route,
            arguments = listOf(
                navArgument("tableId") { type = NavType.StringType },
                navArgument("amount") { type = NavType.IntType },
                navArgument("itemsSummary") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val tableId = backStackEntry.arguments?.getString("tableId").orEmpty()
            val amount = backStackEntry.arguments?.getInt("amount") ?: 0
            val itemsSummary = backStackEntry.arguments?.getString("itemsSummary").orEmpty()
            PaymentScreen(
                tableId = tableId,
                amount = amount,
                itemsSummary = itemsSummary,
                onNavigateBack = { navController.popBackStack() },
                onPaymentSuccess = { navigateBottomTab(Screen.ReservationPass.route) }
            )
        }

        composable(Screen.ReservationPass.route) {
            ReservationPassScreen(
                onNavigateBack = { navController.popBackStack() },
                onFinishSession = {
                    navController.navigate(Screen.ReviewFeedback.route)
                },
                onExploreClick = { navigateBottomTab(Screen.Explore.route) },
                onCommunityClick = { navigateBottomTab(Screen.Community.route) },
                onFriendsClick = { navigateBottomTab(Screen.Friends.route) },
                onProfileClick = { navigateBottomTab(Screen.Profile.route) }
            )
        }

        composable(Screen.ReviewFeedback.route) {
            ReviewFeedbackScreen(
                onNavigateBack = { navController.popBackStack() },
                onSubmitSuccess = { navigateBottomTab(Screen.Explore.route) }
            )
        }

        composable(Screen.Community.route) {
            CommunityScreen(
                userInitials = registeredUserInitials,
                userEmail = registeredUserEmail,
                initialInviteCode = pendingInviteCode,
                onExploreClick = { navigateBottomTab(Screen.Explore.route) },
                onReservationsClick = { navigateBottomTab(Screen.ReservationPass.route) },
                onFriendsClick = { navigateBottomTab(Screen.Friends.route) },
                onProfileClick = { navigateBottomTab(Screen.Profile.route) },
                onCommunityTableClick = { venueId ->
                    navController.navigate(Screen.FloorPlan.createRoute(venueId))
                },
                onInviteCodeConsumed = { pendingInviteCode = "" }
            )
        }

        composable(Screen.Friends.route) {
            FriendsScreen(
                userInitials = registeredUserInitials,
                userName = registeredUserName,
                userEmail = registeredUserEmail,
                onExploreClick = { navigateBottomTab(Screen.Explore.route) },
                onReservationsClick = { navigateBottomTab(Screen.ReservationPass.route) },
                onCommunityClick = { navigateBottomTab(Screen.Community.route) },
                onProfileClick = { navigateBottomTab(Screen.Profile.route) },
                pendingTableSessionId = pendingFriendTableSessionId,
                onTableInvitationAccepted = { tableSessionId ->
                    pendingFriendTableSessionId = null
                    navController.navigate(Screen.FloorPlan.createRoute(tableSessionId))
                }
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                userInitials = registeredUserInitials,
                userName = registeredUserName,
                userEmail = registeredUserEmail,
                profileBitmap = userProfileBitmap,
                darkTheme = darkTheme,
                onDarkThemeChange = onDarkThemeChange,
                onExploreClick = { navigateBottomTab(Screen.Explore.route) },
                onReservationsClick = { navigateBottomTab(Screen.ReservationPass.route) },
                onCommunityClick = { navigateBottomTab(Screen.Community.route) },
                onFriendsClick = { navigateBottomTab(Screen.Friends.route) },
                onSavedVenueClick = { venueId ->
                    navController.navigate(Screen.VenueDetail.createRoute(venueId))
                },
                onAccountUpdated = { name, email ->
                    registeredUserName = name
                    registeredUserEmail = email
                    registeredUserInitials = name.trim().split(" ").filter { it.isNotBlank() }
                        .map { it.first().uppercase() }.take(2).joinToString("")
                },
                onProfilePhotoUpdated = { bitmap -> session.userProfileBitmap = bitmap },
                onSignOutClick = {
                    repository.clearPrivateCache()
                    SupabaseClient.signOut()
                    registeredUserName = "Your profile"
                    registeredUserEmail = ""
                    registeredUserInitials = "?"
                    session.userProfileBitmap = null
                    navController.navigate(Screen.RoleSelection.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.MerchantLogin.route) {
            MerchantLoginScreen(
                onNavigateBack = { navigateBackToAuth() },
                onLoginSuccess = { merchantAccount ->
                    if (merchantAccount != null && merchantAccount.venueId.isNotBlank()) {
                        openMerchantVenue(merchantAccount.venueId)
                    } else if (merchantAccount == null) {
                        navController.navigate(Screen.Explore.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        Toast.makeText(context, "Merchant setup is incomplete.", Toast.LENGTH_LONG).show()
                        SupabaseClient.signOut()
                    }
                }
            )
        }

        composable(
            route = Screen.MerchantSetup.route,
            arguments = listOf(navArgument("venueId") { type = NavType.StringType })
        ) { backStackEntry ->
            val venueId = backStackEntry.arguments?.getString("venueId").orEmpty()
            MerchantDashboardScreen(
                venueId = venueId,
                onNavigateBack = { SupabaseClient.signOut(); navigateBackToAuth() },
                onSwitchToCustomer = { SupabaseClient.signOut(); navigateBackToAuth() },
                onSwitchBranch = { SupabaseClient.signOut(); navigateBackToAuth() },
                onLogout = { SupabaseClient.signOut(); navigateBackToAuth() },
                setupMode = true,
                onSetupComplete = {
                    navController.navigate(Screen.MerchantDashboard.createRoute(venueId)) {
                        popUpTo(Screen.MerchantSetup.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.MerchantDashboard.route,
            arguments = listOf(
                navArgument("venueId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val venueId = backStackEntry.arguments?.getString("venueId").orEmpty()
            MerchantDashboardScreen(
                venueId = venueId,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.RoleSelection.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onSwitchBranch = {
                    navController.navigate(Screen.MerchantLogin.route) {
                        popUpTo(Screen.MerchantLogin.route) { inclusive = true }
                    }
                },
                onLogout = {
                    repository.clearPrivateCache()
                    SupabaseClient.signOut()
                    navController.navigate(Screen.MerchantLogin.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onSwitchToCustomer = {
                    repository.clearPrivateCache()
                    SupabaseClient.signOut()
                    navController.navigate(Screen.RoleSelection.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
    }
    if (SupabaseClient.isAuthenticated() && syncStatus != null) {
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 4.dp),
            color = when {
                syncStatus == "Offline" -> MaterialTheme.colorScheme.errorContainer
                syncStatus?.startsWith("Pending") == true -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            tonalElevation = 2.dp
        ) {
            Text(syncStatus.orEmpty(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
    }
}

