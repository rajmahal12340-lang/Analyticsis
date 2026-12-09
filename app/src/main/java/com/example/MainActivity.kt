package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.data.ai.GeminiAssistantRepository
import com.example.data.repository.AdminRepository
import com.example.data.repository.AuthUserRepository
import com.example.data.repository.BillingSupportRepository
import com.example.data.youtube.YouTubeRepository
import com.example.ui.components.AnalyTubeTopHeader
import com.example.ui.screens.AccountSupportScreen
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AnalyticsDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BillingPlansScreen
import com.example.ui.screens.UpiCheckoutScreen
import com.example.ui.theme.AnalyTubeTheme
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.YouTubeRed
import com.example.ui.theme.YouTubeRedBright
import com.example.ui.viewmodel.AdminPanelViewModel
import com.example.ui.viewmodel.AiStudioViewModel
import com.example.ui.viewmodel.BillingSupportViewModel
import com.example.ui.viewmodel.MainDashboardViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_ANALYTICS = "analytics"
const val ROUTE_AI_STUDIO = "ai_studio"
const val ROUTE_PLANS = "plans"
const val ROUTE_UPI_CHECKOUT = "upi_checkout/{planKey}"
const val ROUTE_ADMIN = "admin"
const val ROUTE_ACCOUNT = "account"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE setContent or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AnalyTubeTheme {
                AppNavigationRoot()
            }
        }
    }
}

@Composable
fun AppNavigationRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(
                currentUserId = user.uid,
                userEmail = user.email,
                isEmailVerified = user.isEmailVerified,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    userEmail: String?,
    isEmailVerified: Boolean,
    onSignedOut: () -> Unit
) {
    val dashboardViewModel: MainDashboardViewModel = viewModel(
        key = "dash_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainDashboardViewModel(
                    authUserRepository = AuthUserRepository(db),
                    youTubeRepository = YouTubeRepository(db),
                    currentUserId = currentUserId,
                    userEmail = userEmail,
                    isEmailVerified = isEmailVerified
                )
            }
        }
    )

    val aiViewModel: AiStudioViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AiStudioViewModel(
                    geminiRepo = GeminiAssistantRepository(db),
                    billingSupportRepo = BillingSupportRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val billingViewModel: BillingSupportViewModel = viewModel(
        key = "bill_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                BillingSupportViewModel(
                    repository = BillingSupportRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val subscription by dashboardViewModel.subscription.collectAsStateWithLifecycle()
    val adminRole by dashboardViewModel.adminRole.collectAsStateWithLifecycle()

    val tabs = remember(adminRole) {
        buildList {
            add(NavTab(ROUTE_ANALYTICS, "Analytics", Icons.Filled.Analytics, Icons.Outlined.Analytics))
            add(NavTab(ROUTE_AI_STUDIO, "AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome))
            add(NavTab(ROUTE_PLANS, "Plans", Icons.Filled.CreditCard, Icons.Outlined.CreditCard))
            if (adminRole != null) {
                add(NavTab(ROUTE_ADMIN, "Admin", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings))
            }
            add(NavTab(ROUTE_ACCOUNT, "Account", Icons.Filled.Person, Icons.Outlined.Person))
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_ANALYTICS

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = DeepCharcoal) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = YouTubeRedBright,
                                    selectedTextColor = CrispWhite,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = MutedSlate,
                                    unselectedTextColor = MutedSlate
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = DeepCharcoal,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = YouTubeRedBright,
                                    selectedTextColor = CrispWhite,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = MutedSlate,
                                    unselectedTextColor = MutedSlate
                                ),
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnalyTubeTopHeader(
                        subscription = subscription,
                        adminRole = adminRole
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_ANALYTICS
                        ) {
                            composable(ROUTE_ANALYTICS) {
                                AnalyticsDashboardScreen(
                                    viewModel = dashboardViewModel,
                                    onNavigateToPlans = {
                                        navController.navigate(ROUTE_PLANS) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable(ROUTE_AI_STUDIO) {
                                AiAssistantScreen(
                                    aiViewModel = aiViewModel,
                                    dashboardViewModel = dashboardViewModel
                                )
                            }
                            composable(ROUTE_PLANS) {
                                BillingPlansScreen(
                                    dashboardViewModel = dashboardViewModel,
                                    billingViewModel = billingViewModel,
                                    onOpenCheckout = { selectedPlan ->
                                        billingViewModel.clearFeedback()
                                        navController.navigate("upi_checkout/${selectedPlan.planKey}") {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }
                            composable(ROUTE_UPI_CHECKOUT) { entry ->
                                val planKeyArg = entry.arguments?.getString("planKey") ?: "PRO"
                                val plans by dashboardViewModel.plansCatalog.collectAsStateWithLifecycle()
                                val selectedPlan = plans.firstOrNull {
                                    it.planKey.equals(planKeyArg, ignoreCase = true)
                                } ?: plans.firstOrNull { it.priceUsd > 0.0 } ?: plans.last()
                                UpiCheckoutScreen(
                                    plan = selectedPlan,
                                    billingViewModel = billingViewModel,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }
                            composable(ROUTE_ADMIN) {
                                val activeRole = adminRole
                                if (activeRole != null) {
                                    val adminVm: AdminPanelViewModel = viewModel(
                                        key = "admin_${currentUserId}_${activeRole.name}",
                                        factory = viewModelFactory {
                                            initializer {
                                                val app = checkNotNull(this[APPLICATION_KEY])
                                                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                                AdminPanelViewModel(
                                                    adminRepository = AdminRepository(db),
                                                    role = activeRole
                                                )
                                            }
                                        }
                                    )
                                    AdminConsoleScreen(
                                        role = activeRole,
                                        adminViewModel = adminVm,
                                        dashboardViewModel = dashboardViewModel
                                    )
                                }
                            }
                            composable(ROUTE_ACCOUNT) {
                                AccountSupportScreen(
                                    dashboardViewModel = dashboardViewModel,
                                    billingViewModel = billingViewModel,
                                    adminRole = adminRole,
                                    onSignedOut = onSignedOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
