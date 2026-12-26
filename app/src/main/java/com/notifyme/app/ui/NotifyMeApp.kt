package com.notifyme.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.notifyme.app.R
import com.notifyme.app.ui.common.ReminderActionMessage
import com.notifyme.app.ui.common.labelRes
import com.notifyme.app.ui.details.ReminderDetailsScreen
import com.notifyme.app.ui.details.ReminderDetailsViewModel
import com.notifyme.app.ui.home.HomeScreen
import com.notifyme.app.ui.components.NotificationRationaleDialog
import com.notifyme.app.ui.form.FormEvent
import com.notifyme.app.ui.form.ReminderFormScreen
import com.notifyme.app.ui.form.ReminderFormViewModel
import com.notifyme.app.ui.home.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.notifyme.app.ui.settings.AboutDeveloperScreen
import com.notifyme.app.ui.settings.ProfileScreen
import com.notifyme.app.ui.settings.SettingsMessage
import com.notifyme.app.ui.settings.SettingsScreen
import com.notifyme.app.ui.settings.SettingsViewModel
import com.notifyme.app.ui.theme.DeepBurgundy
import com.notifyme.app.ui.theme.MutedWarmTaupe
import com.notifyme.app.ui.theme.SoftPaperWhite
import com.notifyme.app.ui.theme.WarmIvory
import com.notifyme.app.ui.theme.WarmSand

private const val ROUTE_ADD_REMINDER = "add_reminder"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_ABOUT_DEVELOPER = "about_developer"
private const val ARG_REMINDER_ID = "reminderId"
private const val ROUTE_REMINDER_DETAILS = "reminder/{$ARG_REMINDER_ID}"

private const val ROUTE_EDIT_REMINDER = "reminder/{$ARG_REMINDER_ID}/edit"

private fun reminderDetailsRoute(id: Long) = "reminder/$id"
private fun reminderEditRoute(id: Long) = "reminder/$id/edit"

/**
 * Returns false when the notification targets the exact reminder details destination already on
 * top of the back stack, preventing duplicate entries and unnecessary recreation.
 */
internal fun shouldNavigateToReminderDetails(
    currentRoute: String?,
    currentReminderId: Long?,
    requestedReminderId: Long,
): Boolean = !(currentRoute == ROUTE_REMINDER_DETAILS && currentReminderId == requestedReminderId)

/** The four bottom-bar destinations. Each has a text label so meaning never relies on the icon alone. */
private enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    @StringRes val placeholderRes: Int,
    val icon: ImageVector,
) {
    HOME("home", R.string.nav_home, R.string.placeholder_home, Icons.Filled.Home),
    CALENDAR("calendar", R.string.nav_calendar, R.string.placeholder_calendar, Icons.Filled.DateRange),
    HISTORY("history", R.string.nav_history, R.string.placeholder_history, Icons.Filled.CheckCircle),
    SETTINGS("settings", R.string.nav_settings, R.string.placeholder_settings, Icons.Filled.Settings),
}

/** Title for full-screen (non-tab) destinations; null means a top-level tab screen. */
@StringRes
private fun detailTitleRes(route: String?): Int? = when (route) {
    ROUTE_ADD_REMINDER -> R.string.add_reminder_title
    ROUTE_PROFILE -> R.string.profile_title
    ROUTE_ABOUT_DEVELOPER -> R.string.about_developer_title
    ROUTE_REMINDER_DETAILS -> R.string.details_title
    ROUTE_EDIT_REMINDER -> R.string.edit_reminder_title
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotifyMeApp(
    openReminderRequest: Long? = null,
    onOpenReminderHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val detailTitle = detailTitleRes(currentDestination?.route)

    // Shared by Settings, Profile and About Developer; scoped to the activity.
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)

    val snackbarHostState = remember { SnackbarHostState() }
    // Outlives individual screens, so a confirmation can still show after the form closes.
    val appScope = rememberCoroutineScope()
    val context = LocalContext.current

    // A tapped notification asks us to open one reminder's details without stacking duplicates.
    LaunchedEffect(openReminderRequest) {
        if (openReminderRequest != null) {
            val current = navController.currentBackStackEntry
            val currentId = current?.arguments?.getLong(ARG_REMINDER_ID)
            if (shouldNavigateToReminderDetails(current?.destination?.route, currentId, openReminderRequest)) {
                navController.navigate(reminderDetailsRoute(openReminderRequest)) {
                    launchSingleTop = true
                }
            }
            onOpenReminderHandled()
        }
    }

    // Notification permission (Android 13+): explain first, ask once, never nag.
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The result needs no handling: Settings > Reminder notifications always shows the live state.
    }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    val askForNotificationsIfNeeded: () -> Unit = {
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !settingsState.isLoading &&
            !settingsState.settings.notificationPromptShown &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (canAsk) showRationale = true
    }
    if (showRationale) {
        NotificationRationaleDialog(
            onAllow = {
                showRationale = false
                settingsViewModel.markNotificationPromptShown()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onNotNow = {
                showRationale = false
                settingsViewModel.markNotificationPromptShown()
            },
        )
    }
    LaunchedEffect(settingsViewModel) {
        settingsViewModel.messages.collect { message ->
            val text = context.getString(
                when (message) {
                    SettingsMessage.SAVED -> R.string.message_saved
                    SettingsMessage.SAVE_FAILED -> R.string.message_save_failed
                },
            )
            snackbarHostState.showSnackbar(text)
        }
    }
    LaunchedEffect(homeViewModel) {
        homeViewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(context.getString(message.labelRes()))
        }
    }

    val isHomeScreen = currentDestination?.route == TopLevelDestination.HOME.route

    Scaffold(
        containerColor = WarmIvory,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (detailTitle != null) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(detailTitle),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (detailTitle == null) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = WarmSand)
                    NavigationBar(
                        containerColor = SoftPaperWhite,
                        tonalElevation = 0.dp,
                    ) {
                        TopLevelDestination.entries.forEach { destination ->
                            val selected =
                                currentDestination?.hierarchy?.any { it.route == destination.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DeepBurgundy,
                                    selectedTextColor = DeepBurgundy,
                                    indicatorColor = DeepBurgundy.copy(alpha = 0.12f),
                                    unselectedIconColor = MutedWarmTaupe,
                                    unselectedTextColor = MutedWarmTaupe,
                                ),
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (isHomeScreen) {
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate(ROUTE_ADD_REMINDER) },
                    modifier = Modifier.padding(bottom = 8.dp, end = 4.dp),
                    shape = CircleShape,
                    containerColor = DeepBurgundy,
                    contentColor = WarmIvory,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_reminder)) },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            TopLevelDestination.entries
                .filter { it != TopLevelDestination.SETTINGS && it != TopLevelDestination.HOME }
                .forEach { destination ->
                    composable(destination.route) {
                        PlaceholderScreen(
                            title = stringResource(destination.labelRes),
                            message = stringResource(destination.placeholderRes),
                        )
                    }
                }
            composable(TopLevelDestination.HOME.route) {
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = homeState,
                    onFilterSelected = homeViewModel::setFilter,
                    onOpenReminder = { navController.navigate(reminderDetailsRoute(it)) },
                    onCompleteReminder = homeViewModel::completeReminder,
                    onRestoreReminder = homeViewModel::restoreReminder,
                    onAddReminder = { navController.navigate(ROUTE_ADD_REMINDER) },
                    onRetry = homeViewModel::retry,
                )
            }
            composable(
                route = ROUTE_REMINDER_DETAILS,
                arguments = listOf(navArgument(ARG_REMINDER_ID) { type = NavType.LongType }),
            ) { entry ->
                val reminderId = entry.arguments?.getLong(ARG_REMINDER_ID) ?: 0L
                val detailsViewModel: ReminderDetailsViewModel = viewModel(
                    key = "reminder-details-$reminderId",
                    factory = ReminderDetailsViewModel.factory(reminderId),
                )
                val detailsState by detailsViewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(detailsViewModel) {
                    detailsViewModel.messages.collect { message ->
                        // A deleted reminder has nothing left to show: go back, then confirm.
                        if (message == ReminderActionMessage.DELETED) navController.popBackStack()
                        snackbarHostState.showSnackbar(context.getString(message.labelRes()))
                    }
                }
                ReminderDetailsScreen(
                    uiState = detailsState,
                    onComplete = detailsViewModel::complete,
                    onReopen = detailsViewModel::reopen,
                    onEdit = { navController.navigate(reminderEditRoute(reminderId)) },
                    onArchive = detailsViewModel::archive,
                    onRestore = detailsViewModel::restore,
                    onDelete = detailsViewModel::delete,
                )
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen(
                    uiState = settingsState,
                    onEditProfile = { navController.navigate(ROUTE_PROFILE) },
                    onLanguageSelected = settingsViewModel::setLanguage,
                    onPersonalizedChanged = settingsViewModel::setPersonalizedMessages,
                    onToneSelected = settingsViewModel::setTone,
                    onHideDetailsChanged = settingsViewModel::setHideDetailsOnLockScreen,
                    onAboutDeveloper = { navController.navigate(ROUTE_ABOUT_DEVELOPER) },
                )
            }
            composable(ROUTE_PROFILE) {
                ProfileScreen(
                    uiState = settingsState,
                    onSave = settingsViewModel::saveDisplayName,
                )
            }
            composable(ROUTE_ABOUT_DEVELOPER) {
                AboutDeveloperScreen()
            }
            composable(ROUTE_ADD_REMINDER) {
                ReminderFormDestination(null, navController, snackbarHostState, appScope, askForNotificationsIfNeeded)
            }
            composable(
                route = ROUTE_EDIT_REMINDER,
                arguments = listOf(navArgument(ARG_REMINDER_ID) { type = NavType.LongType }),
            ) { entry ->
                val reminderId = entry.arguments?.getLong(ARG_REMINDER_ID) ?: 0L
                ReminderFormDestination(reminderId, navController, snackbarHostState, appScope, askForNotificationsIfNeeded)
            }
        }
    }
}

/** Connects the create/edit form to navigation and snackbar feedback. */
@Composable
private fun ReminderFormDestination(
    reminderId: Long?,
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    appScope: CoroutineScope,
    onSavedWithAlerts: () -> Unit,
) {
    val latestOnSavedWithAlerts by rememberUpdatedState(onSavedWithAlerts)
    val viewModel: ReminderFormViewModel = viewModel(
        key = if (reminderId == null) "reminder-form-new" else "reminder-form-$reminderId",
        factory = ReminderFormViewModel.factory(reminderId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FormEvent.Saved -> {
                    navController.popBackStack()
                    val text = context.getString(
                        if (event.updated) R.string.message_reminder_updated else R.string.message_reminder_saved,
                    )
                    appScope.launch { snackbarHostState.showSnackbar(text) }
                    if (event.hasAlerts) latestOnSavedWithAlerts()
                }
                FormEvent.SaveFailed ->
                    snackbarHostState.showSnackbar(context.getString(R.string.message_save_failed))
            }
        }
    }
    ReminderFormScreen(
        uiState = state,
        onChange = viewModel::update,
        onSave = viewModel::save,
        onCancel = { navController.popBackStack() },
    )
}
