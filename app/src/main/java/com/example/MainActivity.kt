package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.i18n.ArabicStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalStrings
import com.example.ui.screens.*
import com.example.ui.theme.MoreSdrTheme
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val activeProject by vm.activeProject.collectAsState()
            val pointCount by vm.activePointCount.collectAsState()
            val gpsActive by vm.gpsActive.collectAsState()
            val statusBanner by vm.statusBanner.collectAsState()

            val isArabic = settings.language == "ar"
            val strings = if (isArabic) ArabicStrings else EnglishStrings
            val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

            val snackbarHostState = remember { SnackbarHostState() }
            var showDevDialog by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                vm.triggerWelcomeIfNeeded()
            }

            LaunchedEffect(statusBanner) {
                statusBanner?.let { msg ->
                    snackbarHostState.showSnackbar(msg)
                    vm.clearMessage()
                }
            }

            CompositionLocalProvider(
                LocalStrings provides strings,
                LocalLayoutDirection provides layoutDirection
            ) {
                MoreSdrTheme(darkTheme = settings.darkTheme, isArabic = isArabic) {
                    val navController = rememberNavController()
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { outerPad ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(outerPad)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = AppRoutes.HOME
                            ) {
                                composable(AppRoutes.HOME) {
                                    HomeScreen(
                                        settings = settings,
                                        activeProject = activeProject,
                                        pointCount = pointCount,
                                        gpsActive = gpsActive,
                                        onNavigate = { route -> navController.navigate(route) },
                                        onUnlockDeveloperArea = {
                                            scope.launch { vm.prefs.setDevAreaEnabled(true) }
                                            showDevDialog = true
                                        }
                                    )
                                }
                                composable(AppRoutes.PROJECT_MANAGER) {
                                    ProjectManagerScreen(
                                        vm = vm,
                                        activeProjectId = settings.activeProjectId,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(AppRoutes.POINT_MANAGER) {
                                    PointManagerScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onViewOnCad = { navController.navigate(AppRoutes.CAD_DXF) }
                                    )
                                }
                                composable(AppRoutes.SDR_TOOLS) {
                                    SdrToolsScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onViewOnCad = { navController.navigate(AppRoutes.CAD_DXF) }
                                    )
                                }
                                composable(AppRoutes.CAD_DXF) {
                                    CadViewerScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.COORD_CONVERTER) {
                                    CoordinateConverterScreen(vm = vm, initialMode = CoordTabMode.GEO_ALL, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.ATM_UTM) {
                                    CoordinateConverterScreen(vm = vm, initialMode = CoordTabMode.ATM_UTM, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.MGRS) {
                                    CoordinateConverterScreen(vm = vm, initialMode = CoordTabMode.MGRS, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.GPS_GNSS) {
                                    GpsScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.OBS) {
                                    ObsScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onNavigateSubscription = { navController.navigate(AppRoutes.SUBSCRIPTION) }
                                    )
                                }
                                composable(AppRoutes.SET_OUT) {
                                    SetOutScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onNavigateSubscription = { navController.navigate(AppRoutes.SUBSCRIPTION) }
                                    )
                                }
                                composable(AppRoutes.BENCHMARK) {
                                    BenchmarkScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onNavigateSubscription = { navController.navigate(AppRoutes.SUBSCRIPTION) }
                                    )
                                }
                                composable(AppRoutes.SURVEY_CALCS) {
                                    SurveyCalculationsScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.TRAVERSE) {
                                    TraverseScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.LEVELING) {
                                    LevelingScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.CALCULATOR) {
                                    CalculatorScreen(onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.FILE_CENTER) {
                                    FileCenterScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(AppRoutes.SETTINGS) {
                                    SettingsScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenDeveloperArea = { showDevDialog = true }
                                    )
                                }
                                composable(AppRoutes.SUBSCRIPTION) {
                                    SubscriptionScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenDeveloperArea = { showDevDialog = true }
                                    )
                                }
                                composable(AppRoutes.SKETCHUP_3D) {
                                    SketchUp3dScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                            }
                        }

                        if (showDevDialog) {
                            DeveloperActivationDialog(
                                vm = vm,
                                onDismiss = { showDevDialog = false },
                                onOpenSketchUp = { navController.navigate(AppRoutes.SKETCHUP_3D) }
                            )
                        }
                    }
                }
            }
        }
    }
}
