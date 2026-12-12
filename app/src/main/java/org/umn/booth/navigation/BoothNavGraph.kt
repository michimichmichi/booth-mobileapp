package org.umn.booth.navigation

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
    var registeredUserInitials by remember { mutableStateOf("?") }
    var registeredUserName by remember { mutableStateOf("Your profile") }
    var registeredUserEmail by remember { mutableStateOf("") }
    var userProfileBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingInviteCode by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val repository = remember { BoothRepository(context) }

    LaunchedEffect(Unit) {
        SupabaseClient.refreshSession()
        repository.syncPendingChanges()
        SupabaseClient.getCurrentProfile()?.let { profile ->
            if (profile.first.isNotBlank()) {
                registeredUserName = profile.first
                registeredUserInitials = profile.first.trim().split(" ").filter { it.isNotBlank() }
                    .map { it.first().uppercase() }.take(2).joinToString("")
            }
            if (profile.second.isNotBlank()) registeredUserEmail = profile.second
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route
    ) {

        composable(Screen.Splash.route) {
            SplashScreen(
                onTimeout = {
                    scope.launch {
                        val nextRoute = if (SupabaseClient.isAuthenticated()) {
                            val avatar = SupabaseClient.getCurrentProfileAvatarUrl()
                            val merchantVenue = SupabaseClient.getLinkedMerchantVenue()
                            when {
                                merchantVenue != null -> Screen.MerchantDashboard.createRoute(merchantVenue)
                                avatar.isNullOrBlank() -> Screen.ProfilePicture.route
                                SupabaseClient.getCurrentProfileFaceVerified() == false -> Screen.FaceVerification.route
                                else -> Screen.Explore.route
                            }
                        } else Screen.RoleSelection.route
                        navController.navigate(nextRoute) { popUpTo(Screen.Splash.route) { inclusive = true } }
                    }
                }
            )
        }

        composable(Screen.RoleSelection.route) {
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
                onNavigateBack = { navController.popBackStack() },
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
                    scope.launch {
                        val ok = SupabaseClient.signUp(email, password, name, phone)
                        if (ok && SupabaseClient.isAuthenticated()) {
                            navController.navigate(Screen.ProfilePicture.route)
                        } else if (ok) {
                            Toast.makeText(context, "Account created. Verify your email, then sign in.", Toast.LENGTH_LONG).show()
                            navController.navigate(Screen.CustomerLogin.route) {
                                popUpTo(Screen.Registration.route) { inclusive = true }
                            }
                        } else {
                            Toast.makeText(context, SupabaseClient.lastAuthError ?: "Could not create the account.", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onLoginClick = {
                    navController.navigate(Screen.CustomerLogin.route)
                }
            )
        }

        composable(Screen.CustomerLogin.route) {
            CustomerLoginScreen(
                onNavigateBack = { navController.popBackStack() },
                onCreateAccount = { navController.navigate(Screen.Registration.route) },
                onLoginSuccess = {
                    scope.launch {
                        SupabaseClient.getCurrentProfile()?.let { profile ->
                            if (profile.first.isNotBlank()) {
                                registeredUserName = profile.first
                                registeredUserInitials = profile.first.trim().split(" ").filter { it.isNotBlank() }
                                    .map { it.first().uppercase() }.take(2).joinToString("")
                            }
                            if (profile.second.isNotBlank()) registeredUserEmail = profile.second
                        }
                        val avatarUrl = SupabaseClient.getCurrentProfileAvatarUrl()
                        userProfileBitmap = avatarUrl?.let { SupabaseClient.downloadImageBitmap(it) }
                        if (userProfileBitmap == null) {
                            Toast.makeText(context, "Add a profile photo to complete your account.", Toast.LENGTH_LONG).show()
                            navController.navigate(Screen.ProfilePicture.route) {
                                popUpTo(Screen.CustomerLogin.route) { inclusive = true }
                            }
                        } else if (SupabaseClient.getCurrentProfileFaceVerified() == false) {
                            navController.navigate(Screen.FaceVerification.route) {
                                popUpTo(Screen.CustomerLogin.route) { inclusive = true }
                            }
                        } else {
                            navController.navigate(Screen.Explore.route) {
                                popUpTo(Screen.CustomerLogin.route) { inclusive = true }
                            }
                        }
                    }
                }
            )
        }

        composable(Screen.ProfilePicture.route) {
            ProfilePictureScreen(
                userInitials = registeredUserInitials,
                onNavigateBack = { navController.popBackStack() },
                onContinue = { bitmap ->
                    scope.launch {
                        userProfileBitmap = bitmap
                        val captured = bitmap
                        if (captured == null) {
                            Toast.makeText(context, "Capture a profile photo before continuing.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        val imageUrl = SupabaseClient.uploadProfileImage(registeredUserEmail, captured)
                        if (imageUrl == null || !SupabaseClient.saveProfileAvatar(imageUrl)) {
                            Toast.makeText(context, "The profile photo could not be saved. Check your connection and try again.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        navController.navigate(Screen.FaceVerification.route) {
                            popUpTo(Screen.ProfilePicture.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Screen.FaceVerification.route) {
            FaceVerificationScreen(
                profileBitmap = userProfileBitmap,
                userInitials = registeredUserInitials,
                onNavigateBack = { navController.popBackStack() },
                onVerificationSuccess = {
                    navController.navigate(Screen.Explore.route) {
                        popUpTo(Screen.FaceVerification.route) { inclusive = true }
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
                    navController.navigate(Screen.Community.route)
                },
                onReservationsClick = {
                    navController.navigate(Screen.ReservationPass.route)
                },
                onCommunityClick = {
                    navController.navigate(Screen.Community.route)
                },
                onFriendsClick = {
                    navController.navigate(Screen.Friends.route)
                },
                onProfileClick = {
                    navController.navigate(Screen.Profile.route)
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
                    navController.navigate(Screen.ReservationPass.route)
                },
                onCommunityClick = {
                    navController.navigate(Screen.Community.route)
                },
                onFriendsClick = {
                    navController.navigate(Screen.Friends.route)
                },
                onProfileClick = {
                    navController.navigate(Screen.Profile.route)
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
                onPaymentSuccess = { navController.navigate(Screen.ReservationPass.route) }
            )
        }

        composable(Screen.ReservationPass.route) {
            ReservationPassScreen(
                onNavigateBack = { navController.popBackStack() },
                onFinishSession = {
                    navController.navigate(Screen.ReviewFeedback.route)
                },
                onExploreClick = {
                    navController.navigate(Screen.Explore.route) {
                        popUpTo(Screen.ReservationPass.route) { inclusive = true }
                    }
                },
                onCommunityClick = { navController.navigate(Screen.Community.route) },
                onFriendsClick = { navController.navigate(Screen.Friends.route) },
                onProfileClick = { navController.navigate(Screen.Profile.route) }
            )
        }

        composable(Screen.ReviewFeedback.route) {
            ReviewFeedbackScreen(
                onNavigateBack = { navController.popBackStack() },
                onSubmitSuccess = {
                    navController.navigate(Screen.Explore.route) {
                        popUpTo(Screen.Explore.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Community.route) {
            CommunityScreen(
                userInitials = registeredUserInitials,
                userEmail = registeredUserEmail,
                initialInviteCode = pendingInviteCode,
                onExploreClick = { navController.navigate(Screen.Explore.route) },
                onReservationsClick = { navController.navigate(Screen.ReservationPass.route) },
                onFriendsClick = { navController.navigate(Screen.Friends.route) },
                onProfileClick = { navController.navigate(Screen.Profile.route) },
                onCommunityTableClick = { venueId ->
                    navController.navigate(Screen.FloorPlan.createRoute(venueId))
                }
            )
        }

        composable(Screen.Friends.route) {
            FriendsScreen(
                userInitials = registeredUserInitials,
                userEmail = registeredUserEmail,
                onExploreClick = { navController.navigate(Screen.Explore.route) },
                onReservationsClick = { navController.navigate(Screen.ReservationPass.route) },
                onCommunityClick = { navController.navigate(Screen.Community.route) },
                onProfileClick = { navController.navigate(Screen.Profile.route) }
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
                onExploreClick = { navController.navigate(Screen.Explore.route) },
                onReservationsClick = { navController.navigate(Screen.ReservationPass.route) },
                onCommunityClick = { navController.navigate(Screen.Community.route) },
                onFriendsClick = { navController.navigate(Screen.Friends.route) },
                onAccountUpdated = { name, email ->
                    registeredUserName = name
                    registeredUserEmail = email
                    registeredUserInitials = name.trim().split(" ").filter { it.isNotBlank() }
                        .map { it.first().uppercase() }.take(2).joinToString("")
                },
                onMerchantModeClick = { navController.navigate(Screen.MerchantLogin.route) },
                onSignOutClick = {
                    repository.clearPrivateCache()
                    SupabaseClient.signOut()
                    registeredUserName = "Your profile"
                    registeredUserEmail = ""
                    registeredUserInitials = "?"
                    userProfileBitmap = null
                    navController.navigate(Screen.RoleSelection.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.MerchantLogin.route) {
            MerchantLoginScreen(
                onNavigateBack = { navController.popBackStack() },
                onLoginSuccess = { venueId ->
                    navController.navigate(Screen.MerchantDashboard.createRoute(venueId))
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
                onNavigateBack = { navController.popBackStack() },
                onSwitchBranch = {
                    navController.navigate(Screen.MerchantLogin.route) {
                        popUpTo(Screen.MerchantLogin.route) { inclusive = true }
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
}

