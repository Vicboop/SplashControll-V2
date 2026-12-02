package com.splashcontroll.v2.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.splashcontroll.v2.data.AppPreferencesStore
import com.splashcontroll.v2.data.SplashViewModel
import com.splashcontroll.v2.ui.screens.*
import com.splashcontroll.v2.ui.theme.SplashTheme

object RoutesV2 {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val EMAIL_VERIFICATION = "email_verification/{email}"
    const val FORGOT_PASSWORD = "forgot_password"
    const val MFA_VERIFY = "mfa_verify/{email}"
    const val MFA_SETUP = "mfa_setup"
    const val CHANGE_PASSWORD = "change_password"
    const val HOME = "home"
    const val PROFILE = "profile"
    const val TEAM_SHARE = "team_share"
    const val CREATE_ATHLETE = "create_athlete"
    const val CREATE_GROUP = "create_group?groupId={groupId}"
    const val COMPARE_ATHLETES = "compare_athletes"
    const val LEADERBOARD = "leaderboard"
    const val RELAYS = "relays"
    const val WORKOUTS = "workouts"
    const val CSS_CONVERTER = "css_converter"
    const val ATHLETE_DETAILS = "athlete_details/{athleteId}?tab={tab}&style={style}&meters={meters}"

    fun emailVerification(email: String) = "email_verification/${Uri.encode(email)}"
    fun mfaVerify(email: String) = "mfa_verify/${Uri.encode(email)}"
    fun editGroup(groupId: String) = "create_group?groupId=${Uri.encode(groupId)}"
    fun athleteDetails(athleteId: String, tab: Int = 0, style: String = "", meters: Int = 0) =
        "athlete_details/${Uri.encode(athleteId)}?tab=$tab&style=${Uri.encode(style)}&meters=$meters"
}

private val FastSlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun NavGraphV2() {
    val navController = rememberNavController()
    val viewModel: SplashViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsState()
    val prefs by AppPreferencesStore.prefs.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showGroupsInAthletesTab by rememberSaveable { mutableStateOf(false) }
    var showPaceCalculator by remember { mutableStateOf(false) }

    AppUpdateAutoCheckerV2(suppressPopup = uiState.isAnyTimerRunning)

    if (showPaceCalculator) {
        PaceCalculatorSheet(
            initialPoolMeters = prefs.defaultPoolMeters,
            onDismiss = { showPaceCalculator = false }
        )
    }

    // Solid theme background + snappy Material 3 Shared-Axis slide transitions (zero white flash!)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashTheme.colors.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = RoutesV2.SPLASH,
            enterTransition = {
                if (initialState.destination.route == RoutesV2.SPLASH) {
                    fadeIn(animationSpec = tween(110, easing = FastSlideEasing))
                } else {
                    fadeIn(animationSpec = tween(110, easing = FastSlideEasing)) +
                        slideInHorizontally(animationSpec = tween(140, easing = FastSlideEasing)) { w -> w / 5 }
                }
            },
            exitTransition = {
                if (initialState.destination.route == RoutesV2.SPLASH) {
                    fadeOut(animationSpec = tween(80, easing = FastOutLinearInEasing))
                } else {
                    fadeOut(animationSpec = tween(85, easing = FastOutLinearInEasing)) +
                        slideOutHorizontally(animationSpec = tween(120, easing = FastSlideEasing)) { w -> -w / 10 }
                }
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(110, easing = FastSlideEasing)) +
                    slideInHorizontally(animationSpec = tween(140, easing = FastSlideEasing)) { w -> -w / 5 }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(85, easing = FastOutLinearInEasing)) +
                    slideOutHorizontally(animationSpec = tween(120, easing = FastSlideEasing)) { w -> w / 10 }
            }
        ) {
        composable(RoutesV2.SPLASH) {
            SplashV2Screen(
                onFinished = {
                    val dest = if (viewModel.currentUser != null) RoutesV2.HOME else RoutesV2.LOGIN
                    navController.navigate(dest) {
                        popUpTo(RoutesV2.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(RoutesV2.LOGIN) {
            LoginV2Screen(
                viewModel = viewModel,
                onNavigateToRegister = { navController.navigate(RoutesV2.REGISTER) },
                onNavigateToHome = {
                    navController.navigate(RoutesV2.HOME) { popUpTo(RoutesV2.LOGIN) { inclusive = true } }
                },
                onNavigateToEmailVerification = { email -> navController.navigate(RoutesV2.emailVerification(email)) },
                onNavigateToMfaVerify = { email -> navController.navigate(RoutesV2.mfaVerify(email)) },
                onNavigateToForgotPassword = { navController.navigate(RoutesV2.FORGOT_PASSWORD) }
            )
        }

        composable(RoutesV2.REGISTER) {
            RegisterV2Screen(
                viewModel = viewModel,
                onNavigateToEmailVerification = { email ->
                    navController.navigate(RoutesV2.emailVerification(email)) {
                        popUpTo(RoutesV2.REGISTER) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = RoutesV2.EMAIL_VERIFICATION,
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { back ->
            EmailVerificationV2Screen(
                email = back.arguments?.getString("email").orEmpty(),
                viewModel = viewModel,
                onNavigateToLogin = {
                    navController.navigate(RoutesV2.LOGIN) { popUpTo(0) { inclusive = true } }
                }
            )
        }

        composable(RoutesV2.FORGOT_PASSWORD) {
            ForgotPasswordV2Screen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(
            route = RoutesV2.MFA_VERIFY,
            arguments = listOf(navArgument("email") { type = NavType.StringType })
        ) { back ->
            MfaVerifyV2Screen(
                email = back.arguments?.getString("email").orEmpty(),
                viewModel = viewModel,
                onNavigateToHome = {
                    navController.navigate(RoutesV2.HOME) { popUpTo(0) { inclusive = true } }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.MFA_SETUP) {
            MfaSetupV2Screen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(RoutesV2.CHANGE_PASSWORD) {
            ChangePasswordV2Screen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(RoutesV2.PROFILE) {
            ProfileV2Screen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToChangePassword = { navController.navigate(RoutesV2.CHANGE_PASSWORD) },
                onNavigateToMfaSetup = { navController.navigate(RoutesV2.MFA_SETUP) }
            )
        }

        composable(RoutesV2.TEAM_SHARE) {
            TeamShareV2Screen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(RoutesV2.CREATE_ATHLETE) {
            CreateAthleteScreenV2(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onCreated = { navController.popBackStack() }
            )
        }

        composable(
            route = RoutesV2.CREATE_GROUP,
            arguments = listOf(navArgument("groupId") { type = NavType.StringType; defaultValue = "" })
        ) { back ->
            CreateOrEditGroupScreenV2(
                groupIdToEdit = back.arguments?.getString("groupId")?.ifBlank { null },
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.COMPARE_ATHLETES) {
            CompareAthletesScreenV2(
                athletes = uiState.athletes,
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.LEADERBOARD) {
            TeamLeaderboardScreenV2(
                athletes = uiState.athletes,
                groups = uiState.groups,
                initialPoolMeters = prefs.defaultPoolMeters,
                onOpenAthleteDetails = { id -> navController.navigate(RoutesV2.athleteDetails(id)) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.RELAYS) {
            RelayBuilderScreenV2(
                athletes = uiState.athletes,
                groups = uiState.groups,
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.WORKOUTS) {
            WorkoutBuilderScreenV2(
                onLaunchInTimer = { plan, blockIdx ->
                    viewModel.startWorkoutInTimer(plan, blockIdx)
                    selectedTab = 2
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.CSS_CONVERTER) {
            CssAndConverterScreenV2(
                athletes = uiState.athletes,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = RoutesV2.ATHLETE_DETAILS,
            arguments = listOf(
                navArgument("athleteId") { type = NavType.StringType },
                navArgument("tab") { type = NavType.IntType; defaultValue = 0 },
                navArgument("style") { type = NavType.StringType; defaultValue = "" },
                navArgument("meters") { type = NavType.IntType; defaultValue = 0 }
            )
        ) { back ->
            AthleteDetailsScreenV2(
                athleteId = back.arguments?.getString("athleteId").orEmpty(),
                viewModel = viewModel,
                initialTab = back.arguments?.getInt("tab") ?: 0,
                highlightStyle = back.arguments?.getString("style").orEmpty(),
                highlightMeters = back.arguments?.getInt("meters") ?: 0,
                onBack = { navController.popBackStack() }
            )
        }

        composable(RoutesV2.HOME) {
            LaunchedEffect(uiState.user?.id) {
                viewModel.loadDashboardData(forceRefresh = false)
            }

            val isCoach = viewModel.isCoach
            Scaffold(
                containerColor = SplashTheme.colors.background,
                bottomBar = {
                    NavigationBar(
                        containerColor = SplashTheme.colors.surface,
                        contentColor = SplashTheme.colors.textPrimary
                    ) {
                        val navItems = listOf(
                            Triple(0, "Início", Icons.Default.Home),
                            Triple(1, "Agenda", Icons.Default.CalendarMonth),
                            Triple(2, "Crono", Icons.Default.Timer),
                            Triple(3, "Equipa", Icons.Default.Groups),
                            Triple(4, "Mais", Icons.Default.Settings)
                        )
                        navItems.forEach { (idx, label, icon) ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { if (selectedTab != idx) selectedTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SplashTheme.colors.brandPrimary,
                                    selectedTextColor = SplashTheme.colors.brandPrimary,
                                    indicatorColor = SplashTheme.colors.brandPrimary.copy(alpha = 0.14f),
                                    unselectedIconColor = SplashTheme.colors.textMuted,
                                    unselectedTextColor = SplashTheme.colors.textMuted
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SplashTheme.colors.background)
                        .padding(innerPadding)
                ) {
                    if (uiState.isInitialLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = SplashTheme.colors.brandPrimary)
                        }
                    } else {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val forward = targetState >= initialState
                                (fadeIn(animationSpec = tween(95, easing = FastSlideEasing)) +
                                    slideInHorizontally(animationSpec = tween(115, easing = FastSlideEasing)) { w ->
                                        if (forward) w / 14 else -w / 14
                                    }) togetherWith
                                    (fadeOut(animationSpec = tween(65, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(animationSpec = tween(85, easing = FastOutLinearInEasing)) { w ->
                                            if (forward) -w / 20 else w / 20
                                        }) using SizeTransform(clip = false)
                            },
                            label = "tabSlide"
                        ) { tab ->
                            when (tab) {
                            0 -> DashboardTabV2(
                                uiState = uiState,
                                isCoach = isCoach,
                                onRefresh = { viewModel.loadDashboardData(forceRefresh = true) },
                                onOpenProfile = { navController.navigate(RoutesV2.PROFILE) },
                                onOpenPaceCalculator = { showPaceCalculator = true },
                                onOpenTimer = { groupId ->
                                    if (groupId != null) viewModel.requestTimerForGroup(groupId)
                                    selectedTab = 2
                                },
                                onOpenAthletes = { showGroups ->
                                    showGroupsInAthletesTab = showGroups
                                    selectedTab = 3
                                },
                                onOpenCreateAthlete = { navController.navigate(RoutesV2.CREATE_ATHLETE) },
                                onOpenCompareAthletes = { navController.navigate(RoutesV2.COMPARE_ATHLETES) },
                                onOpenLeaderboard = { navController.navigate(RoutesV2.LEADERBOARD) },
                                onOpenRelays = { navController.navigate(RoutesV2.RELAYS) },
                                onOpenWorkouts = { navController.navigate(RoutesV2.WORKOUTS) },
                                onOpenCssConverter = { navController.navigate(RoutesV2.CSS_CONVERTER) },
                                onOpenTeamShare = { navController.navigate(RoutesV2.TEAM_SHARE) },
                                onOpenAthleteDetails = { id -> navController.navigate(RoutesV2.athleteDetails(id)) },
                                onOpenCalendarDate = { dateStr ->
                                    viewModel.requestCalendarDate(dateStr)
                                    selectedTab = 1
                                }
                            )
                            1 -> CalendarTabV2(
                                uiState = uiState,
                                isCoach = isCoach,
                                focusedDate = uiState.focusedCalendarDate,
                                onConsumeFocusedDate = { viewModel.consumeFocusedCalendarDate() },
                                onStartTimerForGroup = { groupId ->
                                    viewModel.requestTimerForGroup(groupId)
                                    selectedTab = 2
                                }
                            )
                            2 -> TimerV2Screen(
                                uiState = uiState,
                                viewModel = viewModel,
                                preselectedGroupId = uiState.preselectedTimerGroupId,
                                onConsumePreselectedGroup = { viewModel.consumePreselectedTimerGroup() },
                                onOpenAthleteRecord = { athleteId, style, meters ->
                                    navController.navigate(RoutesV2.athleteDetails(athleteId, tab = 1, style = style, meters = meters))
                                },
                                onOpenPaceCalculator = { showPaceCalculator = true },
                                onOpenWorkouts = { navController.navigate(RoutesV2.WORKOUTS) }
                            )
                            3 -> AthletesTabV2(
                                uiState = uiState,
                                viewModel = viewModel,
                                isCoach = isCoach,
                                showGroups = showGroupsInAthletesTab,
                                onShowGroupsChange = { showGroupsInAthletesTab = it },
                                onCreateAthlete = { navController.navigate(RoutesV2.CREATE_ATHLETE) },
                                onCreateGroup = { navController.navigate("create_group?groupId=") },
                                onEditGroup = { groupId -> navController.navigate(RoutesV2.editGroup(groupId)) },
                                onCompareAthletes = { navController.navigate(RoutesV2.COMPARE_ATHLETES) },
                                onOpenAthleteDetails = { id -> navController.navigate(RoutesV2.athleteDetails(id)) },
                                onStartTimerForGroup = { groupId ->
                                    viewModel.requestTimerForGroup(groupId)
                                    selectedTab = 2
                                }
                            )
                            4 -> SettingsTabV2(
                                uiState = uiState,
                                viewModel = viewModel,
                                isCoach = isCoach,
                                onOpenProfile = { navController.navigate(RoutesV2.PROFILE) },
                                onChangePassword = { navController.navigate(RoutesV2.CHANGE_PASSWORD) },
                                onMfaSetup = { navController.navigate(RoutesV2.MFA_SETUP) },
                                onCreateAthlete = { navController.navigate(RoutesV2.CREATE_ATHLETE) },
                                onTeamShare = { navController.navigate(RoutesV2.TEAM_SHARE) },
                                onCompareAthletes = { navController.navigate(RoutesV2.COMPARE_ATHLETES) },
                                onOpenLeaderboard = { navController.navigate(RoutesV2.LEADERBOARD) },
                                onOpenRelays = { navController.navigate(RoutesV2.RELAYS) },
                                onOpenWorkouts = { navController.navigate(RoutesV2.WORKOUTS) },
                                onOpenCssConverter = { navController.navigate(RoutesV2.CSS_CONVERTER) },
                                onPaceCalculator = { showPaceCalculator = true },
                                onLogout = {
                                    viewModel.logout()
                                    selectedTab = 0
                                    navController.navigate(RoutesV2.LOGIN) { popUpTo(0) { inclusive = true } }
                                }
                            )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
