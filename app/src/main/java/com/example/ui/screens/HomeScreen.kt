package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ProjectEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.SubscriptionTier
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen

object AppRoutes {
    const val HOME = "home"
    const val SDR_TOOLS = "sdr_tools"
    const val CAD_DXF = "cad_dxf"
    const val POINT_MANAGER = "point_manager"
    const val COORD_CONVERTER = "coord_converter"
    const val ATM_UTM = "atm_utm"
    const val MGRS = "mgrs"
    const val GPS_GNSS = "gps_gnss"
    const val SURVEY_CALCS = "survey_calcs"
    const val SET_OUT = "set_out"
    const val BENCHMARK = "benchmark"
    const val OBS = "obs"
    const val TRAVERSE = "traverse"
    const val LEVELING = "leveling"
    const val CALCULATOR = "calculator"
    const val PROJECT_MANAGER = "project_manager"
    const val SETTINGS = "settings"
    const val SUBSCRIPTION = "subscription"
    const val FILE_CENTER = "file_center"
    const val SKETCHUP_3D = "sketchup_3d"
}

data class HomeToolTile(
    val route: String,
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val isPro: Boolean = false
)

@Composable
fun HomeScreen(
    settings: AppSettings,
    activeProject: ProjectEntity?,
    pointCount: Int,
    gpsActive: Boolean,
    onNavigate: (String) -> Unit,
    onUnlockDeveloperArea: () -> Unit
) {
    val s = LocalStrings.current
    var devTapCount by remember { mutableIntStateOf(0) }

    val tools = remember(s, settings.sketchUpUnlocked) {
        buildList {
            add(HomeToolTile(AppRoutes.SDR_TOOLS, s.toolSdr, Icons.Default.Description, CobaltBlue))
            add(HomeToolTile(AppRoutes.CAD_DXF, s.toolCad, Icons.Default.Architecture, Color(0xFF0369A1)))
            add(HomeToolTile(AppRoutes.POINT_MANAGER, s.toolPoints, Icons.Default.LocationOn, Color(0xFF1D4ED8)))
            add(HomeToolTile(AppRoutes.COORD_CONVERTER, s.toolConverter, Icons.Default.SwapHoriz, Color(0xFF0284C7)))
            add(HomeToolTile(AppRoutes.ATM_UTM, s.toolAtmUtm, Icons.Default.Public, Color(0xFF0F766E)))
            add(HomeToolTile(AppRoutes.MGRS, s.toolMgrs, Icons.Default.GridOn, Color(0xFF047857)))
            add(HomeToolTile(AppRoutes.GPS_GNSS, s.toolGps, Icons.Default.GpsFixed, SurveyGreen))
            add(HomeToolTile(AppRoutes.SURVEY_CALCS, s.toolCalcSurvey, Icons.Default.Straighten, Color(0xFF2563EB)))
            add(HomeToolTile(AppRoutes.SET_OUT, s.toolSetOut, Icons.Default.MyLocation, SurveyAmber, isPro = true))
            add(HomeToolTile(AppRoutes.BENCHMARK, s.toolBm, Icons.Default.Flag, SurveyAmber, isPro = true))
            add(HomeToolTile(AppRoutes.OBS, s.toolObs, Icons.Default.RemoveRedEye, SurveyAmber, isPro = true))
            add(HomeToolTile(AppRoutes.TRAVERSE, s.toolTraverse, Icons.Default.Timeline, Color(0xFF4338CA)))
            add(HomeToolTile(AppRoutes.LEVELING, s.toolLeveling, Icons.Default.Height, Color(0xFF0E7490)))
            add(HomeToolTile(AppRoutes.CALCULATOR, s.toolCalculator, Icons.Default.Calculate, Color(0xFF334155)))
            add(HomeToolTile(AppRoutes.PROJECT_MANAGER, s.toolProjects, Icons.Default.FolderOpen, NavyPrimary))
            add(HomeToolTile(AppRoutes.FILE_CENTER, s.toolFileCenter, Icons.Default.ImportExport, Color(0xFF0369A1)))
            add(HomeToolTile(AppRoutes.SETTINGS, s.toolSettings, Icons.Default.Settings, Color(0xFF475569)))
            add(HomeToolTile(AppRoutes.SUBSCRIPTION, s.toolSubscription, Icons.Default.WorkspacePremium, SurveyGreen))
            if (settings.sketchUpUnlocked) {
                add(HomeToolTile(AppRoutes.SKETCHUP_3D, s.toolSketchUp, Icons.Default.ViewInAr, Color(0xFF7C3AED)))
            }
        }
    }

    Scaffold(
        bottomBar = {
            FreeAdBanner(
                settings = settings,
                onUpgradeClick = { onNavigate(AppRoutes.SUBSCRIPTION) }
            )
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hero Header Card
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(NavyPrimary, CobaltBlue, CyanAccent)
                                    )
                                )
                                .clickable {
                                    devTapCount++
                                    if (devTapCount >= 7) {
                                        devTapCount = 0
                                        onUnlockDeveloperArea()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_launcher_art),
                                        contentDescription = "MORESDR Logo",
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column {
                                        Text(
                                            text = s.appTitle,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = s.appSubtitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFBAE6FD)
                                        )
                                        Text(
                                            text = s.developedBy,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }

                        // Total Station + GPS Rover Engineering Artwork
                        Image(
                            painter = painterResource(id = R.drawable.img_survey_hero),
                            contentDescription = "Total Station and GPS Rover",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(138.dp),
                            contentScale = ContentScale.Crop
                        )

                        // Status Chips Row: Subscription + GPS + Active Project
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val subColor = if (settings.isProActive) SurveyGreen else SurveyAmber
                            val subLabel = when {
                                settings.subscriptionTier == SubscriptionTier.PRO_MONTHLY && settings.isProActive -> s.proPlanLabel
                                settings.subscriptionTier == SubscriptionTier.TRIAL && settings.isProActive -> "${s.trialPlanLabel} (${settings.trialRemainingDays}d)"
                                else -> s.freePlanLabel
                            }
                            Surface(
                                onClick = { onNavigate(AppRoutes.SUBSCRIPTION) },
                                shape = RoundedCornerShape(50),
                                color = subColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, subColor.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("home_subscription_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(Modifier.size(8.dp).background(subColor, CircleShape))
                                    Text(subLabel, style = MaterialTheme.typography.labelMedium, color = subColor)
                                }
                            }

                            val gpsColor = if (gpsActive) SurveyGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                onClick = { onNavigate(AppRoutes.GPS_GNSS) },
                                shape = RoundedCornerShape(50),
                                color = gpsColor.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("home_gps_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.GpsFixed, contentDescription = null, tint = gpsColor, modifier = Modifier.size(14.dp))
                                    Text(
                                        if (gpsActive) s.gpsLiveLabel else s.gpsOffLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = gpsColor
                                    )
                                }
                            }
                        }

                        // Active Project Bar
                        Surface(
                            onClick = { onNavigate(AppRoutes.PROJECT_MANAGER) },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_active_project_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "${s.activeProjectLabel}: ${activeProject?.name ?: "..."}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$pointCount ${s.pointsCountLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Tool Grid
            items(tools, key = { it.route }) { tile ->
                Card(
                    onClick = { onNavigate(tile.route) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .testTag("tile_${tile.route}")
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        if (tile.isPro && !settings.isProActive) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SurveyAmber.copy(alpha = 0.16f),
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Text(
                                    text = s.proLockedBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SurveyAmber,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        } else if (tile.isPro && settings.isProActive) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = SurveyGreen,
                                modifier = Modifier.size(15.dp).align(Alignment.TopEnd)
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(tile.accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = tile.title,
                                    tint = tile.accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(7.dp))
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
