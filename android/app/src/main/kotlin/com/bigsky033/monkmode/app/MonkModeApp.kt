package com.bigsky033.monkmode.app

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.bigsky033.monkmode.gymlog.ui.calendar.CalendarScreen
import com.bigsky033.monkmode.gymlog.ui.exercises.ExerciseScreen
import com.bigsky033.monkmode.gymlog.ui.exercises.ExercisesScreen
import com.bigsky033.monkmode.gymlog.ui.hasKeyboardJustClosed
import com.bigsky033.monkmode.gymlog.ui.history.HistoryScreen
import com.bigsky033.monkmode.gymlog.ui.ignoreSecondTap
import com.bigsky033.monkmode.gymlog.ui.licenses.LicenseScreen
import com.bigsky033.monkmode.gymlog.ui.licenses.LicensesScreen
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineScreen
import com.bigsky033.monkmode.gymlog.ui.routines.RoutinesScreen
import com.bigsky033.monkmode.gymlog.ui.settings.SettingsScreen

/** The bottom bar, the open screen above it, and what concerns the whole app on top, such as a failed write. */
@Composable
fun MonkModeApp(importViewModel: ImportViewModel = hiltViewModel()) {
    val backStack = rememberNavBackStack(Tab.Calendar)
    Scaffold(
        bottomBar = {
            BottomBar(
                openTab = backStack.filterIsInstance<Tab>().last(),
                onSelect = backStack::open
            )
        }
    ) { innerPadding ->
        val replacements by importViewModel.replacements.collectAsStateWithLifecycle()
        AnewAfterReplacement(replacements) { Screens(backStack, innerPadding) }
    }
    NotSavedDialog()
    NotReadDialog()
    ExportFailedDialog()
    AutomaticBackupDialog()
    ImportDialog(importViewModel)
}

/** The open screen. The others on the [backStack] keep their state. */
@Composable
private fun Screens(backStack: NavBackStack<NavKey>, innerPadding: PaddingValues) {
    NavDisplay(
        backStack = backStack,
        // Each screen has its own saved state and ViewModels, as long as it is on the back stack
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
            remember { opaque() }
        ),
        // Consumed, so that a screen does not add the space of the system bars a second time.
        // The keyboard covers the bottom bar, but not the screen.
        modifier = Modifier
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
            .ignoreSecondTap(backStack.last()),
        transitionSpec = { AtOnce },
        popTransitionSpec = { AtOnce },
        predictivePopTransitionSpec = { AtOnce },
        entryProvider = entryProvider {
            entry<Tab> { tab ->
                when (tab) {
                    Tab.Calendar ->
                        CalendarScreen(onHistory = {
                            backStack.open(ExerciseHistory(it), from = tab)
                        })

                    Tab.Routines ->
                        RoutinesScreen(onOpen = {
                            backStack.open(RoutineDetails(it), from = tab)
                        })

                    Tab.Exercises ->
                        ExercisesScreen(onOpen = {
                            backStack.open(ExerciseDetails(it.id), from = tab)
                        })

                    Tab.Settings ->
                        SettingsScreen(onOpenLicenses = {
                            backStack.open(Licenses, from = tab)
                        })
                }
            }
            entry<RoutineDetails> { details ->
                RoutineScreen(details.id, onBack = { backStack.close(details) })
            }
            entry<ExerciseDetails> { details ->
                ExerciseScreen(
                    details.id,
                    onHistory = {
                        backStack.open(ExerciseHistory(details.id), from = details)
                    },
                    onMerged = { backStack.replace(details, with = ExerciseDetails(it)) },
                    onBack = { backStack.close(details) }
                )
            }
            entry<ExerciseHistory> { history ->
                HistoryScreen(history.exerciseId, onBack = { backStack.close(history) })
            }
            entry<Licenses> { licenses ->
                LicensesScreen(
                    onOpen = { backStack.open(License(it), from = licenses) },
                    onBack = { backStack.close(licenses) }
                )
            }
            entry<License> { license ->
                LicenseScreen(license.library, onBack = { backStack.close(license) })
            }
        }
    )
}

/** Without a fade. The old screen would lie on top of the new one meanwhile, and take the taps. */
private val AtOnce = EnterTransition.None togetherWith ExitTransition.None

/** During a back gesture, the screen before is already there. It is only in sight when the gesture is done. */
private fun opaque() = NavEntryDecorator<NavKey> { entry ->
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        entry.Content()
    }
}

/** Calendar stays below the other tabs, so that Back leads to it before it leaves the app. */
private fun NavBackStack<NavKey>.open(tab: Tab) {
    clear()
    add(Tab.Calendar)
    if (tab != Tab.Calendar) add(tab)
}

/** Opens [screen] above the one it is opened [from]. The second of two quick taps does nothing. */
private fun NavBackStack<NavKey>.open(screen: NavKey, from: NavKey) {
    if (last() == from) add(screen)
}

/** Opens another screen instead of [screen], so that Back does not lead there any more. */
private fun NavBackStack<NavKey>.replace(screen: NavKey, with: NavKey) {
    if (last() == screen) set(lastIndex, with)
}

/** Leads back from [screen]. The second of two quick taps does nothing. */
private fun NavBackStack<NavKey>.close(screen: NavKey) {
    if (last() == screen) removeAt(lastIndex)
}

@Composable
private fun BottomBar(openTab: Tab, onSelect: (Tab) -> Unit) {
    val isTapForKeyboard = hasKeyboardJustClosed()
    Column {
        HorizontalDivider()
        NavigationBar {
            Tab.entries.forEach { tab ->
                val selected = tab == openTab
                NavigationBarItem(
                    selected = selected,
                    onClick = { if (!isTapForKeyboard) onSelect(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { TabLabel(stringResource(tab.label), selected) },
                    // The accent color alone marks the open tab, without Material's pill
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent
                    )
                )
            }
        }
    }
}

/** With a large text size, a label shrinks a little instead of breaking inside a word. */
@Composable
private fun TabLabel(text: String, selected: Boolean) {
    Text(
        text = text,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 8.sp,
            maxFontSize = LocalTextStyle.current.fontSize
        ),
        fontWeight = if (selected) FontWeight.Bold else null,
        maxLines = 1
    )
}
