package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sailing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.design.WhatAroundMeTheme
import com.example.core.di.AppContainer
import com.example.core.model.AppLanguage
import com.example.core.model.ThemeMode
import com.example.core.model.UserPreferences
import com.example.core.security.configureAppCheck
import com.example.feature.experiences.ExperiencesScreen
import com.example.feature.experiences.ExperiencesViewModel
import com.example.feature.explore.ExploreScreen
import com.example.feature.explore.ExploreViewModel
import com.example.feature.profile.ProfileScreen
import com.example.feature.profile.ProfileViewModel
import com.example.feature.stay.StayScreen
import com.example.feature.stay.StayViewModel
import com.example.feature.travelassistant.TravelAssistantScreen
import com.example.feature.travelassistant.TravelAssistantViewModel
import com.example.feature.tripplanner.TripDetailScreen
import com.example.feature.tripplanner.TripPlannerViewModel
import com.example.feature.tripplanner.TripsScreen
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable object ExploreRoute
@Serializable object StayRoute
@Serializable object ExperiencesRoute
@Serializable object TripsRoute
@Serializable object ProfileRoute
@Serializable data class TripDetailRoute(val tripId: String)
@Serializable data class TravelAssistantRoute(val tripId: String? = null)

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mandatory: configure App Check with launch intent before Compose UI, ViewModels, or Firebase AI calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)

        setContent {
            WhatAroundMeApp(appContainer = appContainer)
        }
    }
}

@Composable
fun WhatAroundMeApp(appContainer: AppContainer) {
    val prefs by appContainer.preferencesRepository.preferences
        .collectAsStateWithLifecycle(initialValue = UserPreferences())

    val isDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val baseContext = LocalContext.current
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val localizedContext = remember(baseContext, prefs.language) {
        createLocalizedContext(baseContext, prefs.language)
    }
    val layoutDirection = if (prefs.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val providedValues = buildList {
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedContext.resources.configuration)
        add(LocalLayoutDirection provides layoutDirection)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (onBackPressedDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides onBackPressedDispatcherOwner)
        }
    }.toTypedArray()

    CompositionLocalProvider(*providedValues) {
        WhatAroundMeTheme(darkTheme = isDark, language = prefs.language) {
            AppNavigationShell(
                appContainer = appContainer,
                prefs = prefs,
                isDark = isDark
            )
        }
    }
}

private fun createLocalizedContext(base: Context, language: AppLanguage): Context {
    val locale = Locale.forLanguageTag(language.code)
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    val localized = base.createConfigurationContext(config)
    return object : ContextWrapper(base) {
        override fun getResources(): Resources = localized.resources
        override fun getAssets(): AssetManager = localized.assets
    }
}

private data class TopLevelDestination(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun AppNavigationShell(
    appContainer: AppContainer,
    prefs: UserPreferences,
    isDark: Boolean
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val topDestinations = remember {
        listOf(
            TopLevelDestination(ExploreRoute, R.string.nav_explore, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_explore"),
            TopLevelDestination(StayRoute, R.string.nav_stay, Icons.Rounded.Hotel, Icons.Outlined.Hotel, "nav_stay"),
            TopLevelDestination(ExperiencesRoute, R.string.nav_experiences, Icons.Rounded.Sailing, Icons.Outlined.Sailing, "nav_experiences"),
            TopLevelDestination(TripsRoute, R.string.nav_trips, Icons.Rounded.Luggage, Icons.Outlined.Luggage, "nav_trips"),
            TopLevelDestination(ProfileRoute, R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
        )
    }

    val showChrome = topDestinations.any { dest ->
        currentDest?.hasRoute(dest.route::class) == true
    }

    val factory = remember(appContainer) { AppViewModelFactory(appContainer) }
    val exploreVm: ExploreViewModel = viewModel(factory = factory)
    val stayVm: StayViewModel = viewModel(factory = factory)
    val experiencesVm: ExperiencesViewModel = viewModel(factory = factory)
    val tripPlannerVm: TripPlannerViewModel = viewModel(factory = factory)
    val assistantVm: TravelAssistantViewModel = viewModel(factory = factory)
    val profileVm: ProfileViewModel = viewModel(factory = factory)

    val navigateTop: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        topDestinations.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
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
                if (showChrome && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topDestinations.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                icon = {
                                    Icon(
                                        if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ExploreRoute,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable<ExploreRoute> {
                        ExploreScreen(
                            viewModel = exploreVm,
                            mapRepository = appContainer.mapRepository,
                            language = prefs.language,
                            distanceUnit = prefs.distanceUnit,
                            isDarkTheme = isDark,
                            onOpenAssistant = { navController.navigate(TravelAssistantRoute()) }
                        )
                    }
                    composable<StayRoute> {
                        StayScreen(
                            viewModel = stayVm,
                            mapRepository = appContainer.mapRepository,
                            language = prefs.language,
                            distanceUnit = prefs.distanceUnit,
                            defaultCurrency = prefs.currency.code,
                            isDarkTheme = isDark
                        )
                    }
                    composable<ExperiencesRoute> {
                        ExperiencesScreen(
                            viewModel = experiencesVm,
                            mapRepository = appContainer.mapRepository,
                            language = prefs.language,
                            defaultCurrency = prefs.currency.code,
                            isDarkTheme = isDark
                        )
                    }
                    composable<TripsRoute> {
                        TripsScreen(
                            viewModel = tripPlannerVm,
                            language = prefs.language,
                            defaultCurrency = prefs.currency.code,
                            onOpenTripDetail = { tripId -> navController.navigate(TripDetailRoute(tripId)) },
                            onOpenAssistant = { navController.navigate(TravelAssistantRoute()) }
                        )
                    }
                    composable<ProfileRoute> {
                        ProfileScreen(viewModel = profileVm)
                    }
                    composable<TripDetailRoute> { entry ->
                        val args = entry.toRoute<TripDetailRoute>()
                        TripDetailScreen(
                            tripId = args.tripId,
                            viewModel = tripPlannerVm,
                            mapRepository = appContainer.mapRepository,
                            language = prefs.language,
                            distanceUnit = prefs.distanceUnit,
                            isDarkTheme = isDark,
                            onBack = { navController.popBackStack() },
                            onOpenAssistantForTrip = { tid -> navController.navigate(TravelAssistantRoute(tid)) }
                        )
                    }
                    composable<TravelAssistantRoute> { entry ->
                        val args = entry.toRoute<TravelAssistantRoute>()
                        TravelAssistantScreen(
                            viewModel = assistantVm,
                            initialTripId = args.tripId,
                            language = prefs.language,
                            currency = prefs.currency.code,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

private class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ExploreViewModel::class.java) ->
                ExploreViewModel(
                    container.placeRepository,
                    container.tripRepository,
                    container.locationTracker,
                    container.preferencesRepository
                ) as T
            modelClass.isAssignableFrom(StayViewModel::class.java) ->
                StayViewModel(container.stayRepository, container.tripRepository, container.bookingRepository) as T
            modelClass.isAssignableFrom(ExperiencesViewModel::class.java) ->
                ExperiencesViewModel(container.experienceRepository, container.tripRepository, container.bookingRepository) as T
            modelClass.isAssignableFrom(TripPlannerViewModel::class.java) ->
                TripPlannerViewModel(container.tripRepository, container.bookingRepository, container.routingProvider) as T
            modelClass.isAssignableFrom(TravelAssistantViewModel::class.java) ->
                TravelAssistantViewModel(
                    container.aiAssistantRepository,
                    container.tripRepository,
                    container.locationTracker,
                    container.preferencesRepository
                ) as T
            modelClass.isAssignableFrom(ProfileViewModel::class.java) ->
                ProfileViewModel(container.preferencesRepository, container.placeRepository, container.providerStatusCatalog) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
