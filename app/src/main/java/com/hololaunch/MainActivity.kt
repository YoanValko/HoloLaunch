package com.hololaunch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class WallpaperMode {
    PHASE_BEAM,
    SPECTRUM_BEAMS
}

// Custom Holo-themed components (no Material3)
@Composable
fun HoloDivider(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF333333),
    thickness: androidx.compose.ui.unit.Dp = 1.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color)
    )
}

@Composable
fun HoloButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF0099CC))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun HoloSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    var thumbOffset by remember { mutableStateOf(if (checked) 20f else 0f) }
    
    LaunchedEffect(checked) {
        thumbOffset = if (checked) 20f else 0f
    }
    
    Box(
        modifier = Modifier
            .size(48.dp, 28.dp)
            .background(
                if (checked) Color(0xFF33B5E5) else Color(0xFF555555),
                RoundedCornerShape(14.dp)
            )
            .clickable { 
                val newValue = !checked
                onCheckedChange(newValue)
                if (newValue) {
                    thumbOffset = 20f
                } else {
                    thumbOffset = 0f
                }
            }
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(Color.White, RoundedCornerShape(12.dp))
                .offset(x = thumbOffset.dp),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ics_nav_home),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Color(0xFF33B5E5)
                )
            }
        }
    }
}

@Composable
fun HoloTextButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

data class AppEntry(
    val label: String,
    val packageName: String,
    val systemIcon: Drawable? = null,
    val icsIconResId: Int? = null
)

enum class ActiveScreen {
    HOME,
    DRAWER,
    SETTINGS,
    CALCULATOR,
    PHONE_DIALER,
    IN_CALL,
    BEAM,
    BROWSER,
    CAMERA,
    GALLERY,
    YOUTUBE
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HoloIcsLauncherTheme {
                HoloLauncherRoot()
            }
        }
    }
}

@Composable
fun HoloIcsLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF33B5E5),
            secondary = Color(0xFF0099CC),
            background = Color(0xFF000511),
            surface = Color(0xCC001020)
        ),
        content = content
    )
}

// -------------------------------------------------------------
// ROOT CONTROLLER (Handles Lockscreen, Home, Drawer, Recents, Settings)
// -------------------------------------------------------------
@Composable
fun HoloLauncherRoot() {
    val context = LocalContext.current
    var activeScreen by remember { mutableStateOf(ActiveScreen.HOME) }
    var wallpaperMode by remember { mutableStateOf(WallpaperMode.PHASE_BEAM) }
    var showAnalogClock by remember { mutableStateOf(true) }

    var isLocked by remember { mutableStateOf(false) }
    var isGoogleFolderOpen by remember { mutableStateOf(false) }
    var isRecentsOpen by remember { mutableStateOf(false) }
    var isDevSettingsOpen by remember { mutableStateOf(false) }
    var isNotificationShadeOpen by remember { mutableStateOf(false) }

    // Intercept Back button
    BackHandler(enabled = activeScreen != ActiveScreen.HOME || isGoogleFolderOpen || isLocked || isNotificationShadeOpen) {
        when {
            isNotificationShadeOpen -> isNotificationShadeOpen = false
            isGoogleFolderOpen -> isGoogleFolderOpen = false
            activeScreen != ActiveScreen.HOME -> activeScreen = ActiveScreen.HOME
            isLocked -> { /* Stay locked */ }
        }
    }

    // Load installed apps & map to authentic ICS icons
    val installedApps = remember {
        loadInstalledApps(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live Wallpaper Background
        if (wallpaperMode == WallpaperMode.PHASE_BEAM) PhaseBeamLiveWallpaper() else SpectrumBeamsLiveWallpaper()

        // 2. Lock Screen vs Launcher Screens
        AnimatedVisibility(
            visible = isLocked,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250))
        ) {
            IcsLockScreen(
                onUnlock = { isLocked = false },
                onLaunchCamera = {
                    isLocked = false
                    val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    tryLaunch(context, intent, "Camera app not found")
                }
            )
        }

        if (!isLocked) {
            AnimatedContent(
                targetState = activeScreen,
                transitionSpec = {
                    if (targetState == ActiveScreen.DRAWER) {
                        slideInVertically(initialOffsetY = { it }, animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(200))
                    } else if (initialState == ActiveScreen.DRAWER) {
                        fadeIn(animationSpec = tween(200)) togetherWith slideOutVertically(targetOffsetY = { it }, animationSpec = tween(300))
                    } else {
                        fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(200))
                    }
                },
                label = "ScreenTransition"
            ) { screen ->
                when (screen) {
                    ActiveScreen.DRAWER -> {
                        IcsAppDrawer(
                            apps = installedApps,
                            onAppClick = { app ->
                                if (app.label == "Calculator") activeScreen = ActiveScreen.CALCULATOR
                                else if (app.label == "Phone") activeScreen = ActiveScreen.PHONE_DIALER
                                else if (app.label == "Settings") activeScreen = ActiveScreen.SETTINGS
                                else if (app.label == "Camera") activeScreen = ActiveScreen.CAMERA
                                else if (app.label == "Gallery") activeScreen = ActiveScreen.GALLERY
                                else if (app.label == "YouTube") activeScreen = ActiveScreen.YOUTUBE
                                else if (app.label == "Browser") activeScreen = ActiveScreen.BROWSER
                                else launchApp(context, app.packageName)
                            },
                            onClose = { activeScreen = ActiveScreen.HOME },
                            onOpenSettings = { activeScreen = ActiveScreen.SETTINGS }
                        )
                    }
                    ActiveScreen.CALCULATOR -> {
                        IcsCalculatorApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    ActiveScreen.PHONE_DIALER -> {
                        IcsPhoneDialerApp(
                            onBack = { activeScreen = ActiveScreen.HOME },
                            onCall = { activeScreen = ActiveScreen.IN_CALL }
                        )
                    }
                    ActiveScreen.IN_CALL -> {
                        IcsInCallApp(onHangUp = { activeScreen = ActiveScreen.PHONE_DIALER })
                    }
                    ActiveScreen.SETTINGS -> {
                        IcsSettingsApp(
                            onBack = { activeScreen = ActiveScreen.HOME },
                            wallpaperMode = wallpaperMode,
                            onWallpaperChange = { wallpaperMode = it },
                            showAnalogClock = showAnalogClock,
                            onToggleClock = { showAnalogClock = it },
                            onTestLockScreen = { isLocked = true },
                            onTestRecents = { isRecentsOpen = true }
                        )
                    }
                    ActiveScreen.BEAM -> {
                        IcsBeamApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    ActiveScreen.CAMERA -> {
                        IcsCameraApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    ActiveScreen.GALLERY -> {
                        IcsGalleryApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    ActiveScreen.YOUTUBE -> {
                        IcsYouTubeApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    ActiveScreen.BROWSER -> {
                        IcsBrowserApp(onBack = { activeScreen = ActiveScreen.HOME })
                    }
                    else -> {
                        IcsHomeScreen(
                            showAnalogClock = showAnalogClock,
                            onOpenDrawer = { activeScreen = ActiveScreen.DRAWER },
                            onOpenRecents = { isRecentsOpen = true },
                            onOpenNotificationShade = { isNotificationShadeOpen = true },
                            onBack = { isNotificationShadeOpen = false },
                            onHome = { isNotificationShadeOpen = false; activeScreen = ActiveScreen.HOME }
                        )
                    }
                }
            }
        }

        // 4. Notification Shade Overlay
        if (isNotificationShadeOpen) {
            IcsNotificationShade(
                onDismiss = { isNotificationShadeOpen = false }
            )
        }

        // 3. Modals & Dialogs
        if (isGoogleFolderOpen) {
            GoogleAppsFolderDialog(
                onDismiss = { isGoogleFolderOpen = false }
            )
        }

        if (isRecentsOpen) {
            IcsRecentsScreen(
                onDismiss = { isRecentsOpen = false },
                onLaunchApp = { pkg ->
                    isRecentsOpen = false
                    launchApp(context, pkg)
                }
            )
        }

        if (isDevSettingsOpen) {
            DeveloperSettingsDialog(
                wallpaperMode = wallpaperMode,
                onWallpaperChange = { wallpaperMode = it },
                showAnalogClock = showAnalogClock,
                onToggleClock = { showAnalogClock = it },
                onTestLockScreen = {
                    isDevSettingsOpen = false
                    isLocked = true
                },
                onTestRecents = {
                    isDevSettingsOpen = false
                    isRecentsOpen = true
                },
                onDismiss = { isDevSettingsOpen = false }
            )
        }
    }
}

// -------------------------------------------------------------
// 1. LIVE WALLPAPERS
// -------------------------------------------------------------
class BeamParticle(
    var x: Float,
    var y: Float,
    val length: Float,
    val speed: Float,
    val alpha: Float,
    val width: Float
)

class BokehOrb(
    var x: Float,
    var y: Float,
    val radius: Float,
    val speed: Float,
    val color: Color,
    val alpha: Float
)

@Composable
fun PhaseBeamLiveWallpaper() {
    val infiniteTransition = rememberInfiniteTransition(label = "PhaseBeam")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(40000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    val orbs = remember {
        val colors = listOf(
            Color(0xFF6A1B9A),
            Color(0xFF8E24AA),
            Color(0xFF4A148C),
            Color(0xFF1565C0),
            Color(0xFF0288D1),
            Color(0xFF7B1FA2)
        )
        List(35) {
            BokehOrb(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 70f + 25f,
                speed = Random.nextFloat() * 0.0006f + 0.0002f,
                color = colors[Random.nextInt(colors.size)],
                alpha = Random.nextFloat() * 0.45f + 0.15f
            )
        }
    }

    val beams = remember {
        List(25) {
            BeamParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                length = Random.nextFloat() * 180f + 80f,
                speed = Random.nextFloat() * 0.0018f + 0.0008f,
                alpha = Random.nextFloat() * 0.45f + 0.15f,
                width = Random.nextFloat() * 2f + 1f
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF041857),
                        Color(0xFF0A2C87),
                        Color(0xFF1A176B),
                        Color(0xFF280B4A)
                    )
                )
            )
    ) {
        val w = size.width
        val h = size.height

        orbs.forEach { orb ->
            val currY = (orb.y - (time * orb.speed)) % 1f
            val actualY = if (currY < 0) currY + 1f else currY
            drawCircle(
                color = orb.color.copy(alpha = orb.alpha),
                radius = orb.radius,
                center = Offset(orb.x * w, actualY * h)
            )
        }

        beams.forEach { beam ->
            val currY = (beam.y - (time * beam.speed)) % 1f
            val actualY = if (currY < 0) currY + 1f else currY
            val startX = beam.x * w
            val startY = actualY * h
            val endX = startX + 12f
            val endY = startY + beam.length

            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFB3E5FC).copy(alpha = beam.alpha),
                        Color.Transparent
                    ),
                    startY = startY,
                    endY = endY
                ),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = beam.width
            )
        }
    }
}

@Composable
fun SpectrumBeamsLiveWallpaper() {
    val infiniteTransition = rememberInfiniteTransition(label = "SpectrumBeams")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(35000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "time"
    )

    val particles = remember {
        List(30) {
            BokehOrb(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 15f + 4f,
                speed = Random.nextFloat() * 0.0008f + 0.0003f,
                color = Color.White,
                alpha = Random.nextFloat() * 0.6f + 0.2f
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFB71C1C), // Deep Red
                        Color(0xFFE65100), // Vibrant Orange
                        Color(0xFFF57F17), // Yellow
                        Color(0xFF2E7D32), // Green
                        Color(0xFF00838F), // Teal
                        Color(0xFF1565C0), // Blue
                        Color(0xFF4A148C)  // Violet
                    )
                )
            )
    ) {
        val w = size.width
        val h = size.height

        // Dark vignette overlay
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.5f),
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.7f)
                )
            )
        )

        // Floating particles
        particles.forEach { p ->
            val currY = (p.y - (time * p.speed)) % 1f
            val actualY = if (currY < 0) currY + 1f else currY
            drawCircle(
                color = p.color.copy(alpha = p.alpha),
                radius = p.radius,
                center = Offset(p.x * w, actualY * h)
            )
        }
    }
}

// -------------------------------------------------------------
// 2. ICS HOME SCREEN
// -------------------------------------------------------------
@Composable
fun IcsHomeScreen(
    showAnalogClock: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenNotificationShade: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    val context = LocalContext.current

    // Multiple home screen pages
    val homePages = remember {
        listOf(
            listOf(
                Triple("Camera", R.drawable.ic_ics_camera, "camera"),
                Triple("Gallery", R.drawable.ic_ics_gallery, "gallery"),
                Triple("Music", R.drawable.ic_ics_music, "music"),
                Triple("Maps", R.drawable.ic_ics_maps, "maps"),
                Triple("YouTube", R.drawable.ic_ics_youtube, "youtube"),
                Triple("Settings", R.drawable.ic_ics_settings, "settings"),
                Triple("Browser", R.drawable.ic_ics_browser, "browser"),
                Triple("Calculator", R.drawable.ic_ics_calculator, "calculator")
            ),
            listOf(
                Triple("Phone", R.drawable.ic_ics_phone, "phone"),
                Triple("Email", R.drawable.ic_ics_email, "email"),
                Triple("Downloads", R.drawable.ic_ics_downloads, "downloads"),
                Triple("News", R.drawable.ic_ics_news_weather, "news"),
                Triple("Clock", R.drawable.ic_ics_clock, "clock"),
                Triple("Calendar", R.drawable.ic_ics_calendar, "calendar"),
                Triple("Places", R.drawable.ic_ics_places, "places"),
                Triple("Gmail", R.drawable.ic_ics_gmail, "gmail")
            ),
            listOf(
                Triple("Earth", R.drawable.ic_ics_earth, "earth"),
                Triple("Market", R.drawable.ic_ics_market, "market"),
                Triple("Google+", R.drawable.ic_ics_google_plus, "google"),
                Triple("Gallery", R.drawable.ic_ics_gallery, "gallery"),
                Triple("Music", R.drawable.ic_ics_music, "music"),
                Triple("Downloads", R.drawable.ic_ics_downloads, "downloads"),
                Triple("Maps", R.drawable.ic_ics_maps, "maps"),
                Triple("Clock", R.drawable.ic_ics_clock, "clock")
            )
        )
    }
    
    var currentPage by remember { mutableStateOf(0) }
    val pageIndicatorWidth = 240.dp
    val horizontalSpacing = 8.dp
    val columns = 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    if (dragAmount.y > 20) {
                        onOpenNotificationShade()
                    }
                }
            },
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // TOP: Google Search Bar Widget
        IcsSearchBar(
            onSearchClick = {
                val intent = Intent(Intent.ACTION_WEB_SEARCH)
                tryLaunch(context, intent, "Search app not found")
            },
            onVoiceClick = {
                val intent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.googlequicksearchbox")
                }
                tryLaunch(context, intent, "Voice search not available")
            }
        )

        // MIDDLE: Desktop Area with horizontal pages
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            // Page indicator dots
            if (homePages.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 540.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    repeat(homePages.size) { index ->
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .padding(horizontal = 4.dp)
                                .background(
                                    if (index == currentPage) Color(0xFF33B5E5) else Color.Gray.copy(alpha = 0.5f),
                                    CircleShape
                                )
                        )
                    }
                }
            }

            // App pages with horizontal scroll
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)
            ) {
                homePages.forEachIndexed { pageIndex, pageIcons ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(pageIndicatorWidth)
                    ) {
                        // Analog Clock in center of first page
                        if (pageIndex == 0 && showAnalogClock) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .size(160.dp)
                                    .clickable {
                                        val clockIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
                                        tryLaunch(context, clockIntent, "Clock app not found")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                IcsAnalogClockWidget()
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Home screen icons in 4-column grid
                        // We need a proper grid for the icons on this page
                        val rows = pageIcons.chunked(columns)
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            for (rowIcons in rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    for ((label, iconRes, _) in rowIcons) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(72.dp)
                                                .clickable { 
                                                    when(label) {
                                                        "Camera" -> {
                                                            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                                                            tryLaunch(context, intent, "Camera not found")
                                                        }
                                                        "Gallery" -> onOpenDrawer()
                                                        "Music" -> {
                                                            val intent = Intent(Intent.ACTION_VIEW)
                                                            tryLaunch(context, intent, "Music player not found")
                                                        }
                                                        "Maps" -> {
                                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))
                                                            tryLaunch(context, intent, "Maps not found")
                                                        }
                                                        "Settings" -> onOpenDrawer()
                                                        "Browser" -> onOpenDrawer()
                                                        "Calculator" -> onOpenDrawer()
                                                        "Phone" -> onOpenDrawer()
                                                        "Email" -> {
                                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                            }
                                                            tryLaunch(context, intent, "Email client not found")
                                                        }
                                                        else -> tryLaunch(context, Intent(Intent.ACTION_MAIN), "App not found")
                                                    }
                                                }
                                        ) {
                                            Image(
                                                painter = painterResource(id = iconRes),
                                                contentDescription = label,
                                                modifier = Modifier.size(64.dp)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = label,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.width(72.dp)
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

        // BOTTOM: ICS Thin Glowing Divider & 5-Icon Dock
        Column(modifier = Modifier.fillMaxWidth()) {
            // Iconic ICS thin horizontal translucent separator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .padding(horizontal = 16.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0x66B0BEC5),
                                Color(0x99ECEFF1),
                                Color(0x66B0BEC5),
                                Color.Transparent
                            )
                        )
                    )
            )

            // The 5-Icon ICS Dock
            IcsBottomDock(
                onPhoneClick = {
                    val intent = Intent(Intent.ACTION_DIAL)
                    tryLaunch(context, intent, "Dialer not found")
                },
                onContactsClick = {
                    val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                    tryLaunch(context, intent, "Contacts not found")
                },
                onDrawerClick = onOpenDrawer,
                onMessagingClick = {
                    val intent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_APP_MESSAGING)
                    }
                    tryLaunch(context, intent, "Messaging not found")
                },
                onBrowserClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
                    tryLaunch(context, intent, "Browser not found")
                }
            )

            // Bottom On-Screen ICS Navigation Bar (Back, Home, Recents)
            IcsNavigationBar(
                onBackClick = onBack,
                onHomeClick = onHome,
                onRecentsClick = onOpenRecents,
                onLongPress = {}
            )
        }
    }
}

// -------------------------------------------------------------
// 3. ANALOG CLOCK WIDGET (Android 4.0 ICS design)
// -------------------------------------------------------------
@Composable
fun IcsAnalogClockWidget() {
    val currentTime = remember { Calendar.getInstance() }
    val hour = currentTime.get(Calendar.HOUR)
    val minute = currentTime.get(Calendar.MINUTE)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        val radius = (w / 2f) * 0.9f

        // Draw 12 dial dots
        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30.0) - 90.0)
            val dotX = center.x + (radius * cos(angle)).toFloat()
            val dotY = center.y + (radius * sin(angle)).toFloat()
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 3.5.dp.toPx(),
                center = Offset(dotX, dotY)
            )
        }

        // Hour Hand
        val hourAngle = Math.toRadians(((hour + minute / 60.0) * 30.0) - 90.0)
        val hourLength = radius * 0.55f
        drawLine(
            color = Color.White.copy(alpha = 0.95f),
            start = center,
            end = Offset(
                center.x + (hourLength * cos(hourAngle)).toFloat(),
                center.y + (hourLength * sin(hourAngle)).toFloat()
            ),
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Minute Hand
        val minAngle = Math.toRadians((minute * 6.0) - 90.0)
        val minLength = radius * 0.82f
        drawLine(
            color = Color.White.copy(alpha = 0.95f),
            start = center,
            end = Offset(
                center.x + (minLength * cos(minAngle)).toFloat(),
                center.y + (minLength * sin(minAngle)).toFloat()
            ),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Center Pin
        drawCircle(
            color = Color(0xFF33B5E5),
            radius = 4.5.dp.toPx(),
            center = center
        )
    }
}

// -------------------------------------------------------------
// 4. TOP GOOGLE SEARCH BAR (Android 4.0 ICS design)
// -------------------------------------------------------------
@Composable
fun IcsSearchBar(
    onSearchClick: () -> Unit,
    onVoiceClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .height(48.dp)
            .border(1.dp, Color(0x4433B5E5), RoundedCornerShape(2.dp))
            .background(Color(0x1F000000), RoundedCornerShape(2.dp))
            .clickable(onClick = onSearchClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Google",
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 21.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Normal
            )

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onVoiceClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.9f),
                        topLeft = Offset(w * 0.35f, h * 0.15f),
                        size = Size(w * 0.3f, h * 0.45f),
                        cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.9f),
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(w * 0.22f, h * 0.35f),
                        size = Size(w * 0.56f, h * 0.35f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f),
                        start = Offset(w * 0.5f, h * 0.7f),
                        end = Offset(w * 0.5f, h * 0.88f),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f),
                        start = Offset(w * 0.35f, h * 0.88f),
                        end = Offset(w * 0.65f, h * 0.88f),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 5. ICS DOCK & SHORTCUTS (Using Authentic ICS PNG Icons!)
// -------------------------------------------------------------
@Composable
fun IcsBottomDock(
    onPhoneClick: () -> Unit,
    onContactsClick: () -> Unit,
    onDrawerClick: () -> Unit,
    onMessagingClick: () -> Unit,
    onBrowserClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Phone
        DockIconItem(resId = R.drawable.ic_ics_phone, onClick = onPhoneClick)
        // 2. People
        DockIconItem(resId = R.drawable.ic_ics_people, onClick = onContactsClick)
        // 3. All Apps Drawer
        DockIconItem(resId = R.drawable.ic_ics_drawer, onClick = onDrawerClick)
        // 4. Messaging
        DockIconItem(resId = R.drawable.ic_ics_messaging, onClick = onMessagingClick)
        // 5. Browser
        DockIconItem(resId = R.drawable.ic_ics_browser, onClick = onBrowserClick)
    }
}

@Composable
fun DockIconItem(resId: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = null,
            modifier = Modifier.size(50.dp)
        )
    }
}

@Composable
fun HomeScreenIcon(
    label: String,
    iconRes: Int? = null,
    customContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier.size(56.dp),
            contentAlignment = Alignment.Center
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = label,
                    modifier = Modifier.size(52.dp)
                )
            } else if (customContent != null) {
                customContent()
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            style = androidx.compose.ui.text.TextStyle(
                shadow = Shadow(Color.Black, Offset(1f, 1f), 3f)
            )
        )
    }
}

@Composable
fun IcsFolderStackIcon() {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Color(0x55000000))
            .border(1.5.dp, Color(0x6633B5E5), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_ics_google_plus),
            contentDescription = "Google Apps",
            modifier = Modifier.size(40.dp)
        )
    }
}

// -------------------------------------------------------------
// 6. ON-SCREEN NAVIGATION BAR (Android 4.0 software keys)
// -------------------------------------------------------------
@Composable
fun IcsNavigationBar(
    onBackClick: () -> Unit,
    onHomeClick: () -> Unit,
    onRecentsClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(Color.Black),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Back Button
        IconButton(onClick = onBackClick) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_nav_back),
                contentDescription = "Back",
                modifier = Modifier.size(22.dp)
            )
        }

        // Home Button
        IconButton(onClick = onHomeClick) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_nav_home),
                contentDescription = "Home",
                modifier = Modifier.size(22.dp)
            )
        }

        // Recents Button (Tap for recents, long press for dev settings)
        IconButton(onClick = onRecentsClick) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_nav_recents),
                contentDescription = "Recents",
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

// -------------------------------------------------------------
// 7. ICS APP DRAWER (Apps / Widgets Tabs + Play Store Bag)
// -------------------------------------------------------------
@Composable
fun IcsAppDrawer(
    apps: List<AppEntry>,
    onAppClick: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) } // 0 = Apps, 1 = Widgets
    
    // Only show built-in HoloLaunch apps (filter out external system apps)
    val builtInLabels = remember {
        setOf(
            "Calculator", "Phone", "Settings", "Camera", "Gallery", "YouTube", "Browser"
        )
    }
    val filteredApps = remember(apps) {
        apps.filter { it.label in builtInLabels }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDD000000)) // Semi-transparent dark background
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Tab Header: "Apps" | "Widgets" ------- [Market Icon]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Apps Tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { selectedTab = 0 }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Apps",
                        color = if (selectedTab == 0) Color(0xFF33B5E5) else Color.Gray,
                        fontSize = 16.sp,
                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                    )
                    if (selectedTab == 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(3.dp)
                                .background(Color(0xFF33B5E5))
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Widgets Tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { selectedTab = 1 }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Widgets",
                        color = if (selectedTab == 1) Color(0xFF33B5E5) else Color.Gray,
                        fontSize = 16.sp,
                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                    )
                    if (selectedTab == 1) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(3.dp)
                                .background(Color(0xFF33B5E5))
                        )
                    }
                }
            }

            // Top-right Android Market bag icon
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ics_market),
                    contentDescription = "Market",
                    modifier = Modifier
                        .size(34.dp)
                        .clickable {
                            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=pub:Google"))
                            tryLaunch(context, marketIntent, "Play Store not found")
                        }
                )
            }
        }

        // Thin blue divider line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x33B5B5E5))
        )

        // Content Area
        if (selectedTab == 0) {
            // Apps shown in a simple grid for now (built-ins only)
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredApps) { app ->
                    DrawerAppItem(app = app, onClick = { onAppClick(app) })
                }
            }
        } else {
            // Widgets Preview list
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                IcsAnalogClockWidget()
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "Analog Clock 2x2", color = Color.White, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(24.dp))
                HoloButton(
                    onClick = onOpenSettings
                ) {
                    Text(text = "Developer Settings", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun DrawerAppItem(app: AppEntry, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (app.icsIconResId != null) {
            Image(
                painter = painterResource(id = app.icsIconResId),
                contentDescription = app.label,
                modifier = Modifier.size(54.dp)
            )
        } else if (app.systemIcon != null) {
            val bitmap = remember(app.systemIcon) {
                app.systemIcon.toBitmap(width = 120, height = 120).asImageBitmap()
            }
            Image(
                bitmap = bitmap,
                contentDescription = app.label,
                modifier = Modifier.size(54.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(Color(0xFF33B5E5), CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

// -------------------------------------------------------------
// 8. ICS LOCK SCREEN (Matches Screenshot 5!)
// -------------------------------------------------------------
@Composable
fun IcsLockScreen(
    onUnlock: () -> Unit,
    onLaunchCamera: () -> Unit
) {
    val currentTime = remember {
        val sdfTime = SimpleDateFormat("h:mm", Locale.getDefault())
        val sdfDate = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
        val cal = Calendar.getInstance()
        Pair(sdfTime.format(cal.time), sdfDate.format(cal.time))
    }

    var dragOffsetX by remember { mutableStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Big Time and Date at Top
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 32.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = currentTime.first,
                color = Color.White,
                fontSize = 72.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = currentTime.second,
                color = Color(0xFFB0BEC5),
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal
            )
        }

        // Lock Ring in the Lower Center
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp)
                .size(140.dp),
            contentAlignment = Alignment.Center
        ) {
            // Ripple Waves
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                // Sound/ripple arcs to the right
                for (i in 1..3) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.4f - (i * 0.1f)),
                        startAngle = -45f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(center.x + (i * 14.dp.toPx()), center.y - (i * 20.dp.toPx())),
                        size = Size(i * 30.dp.toPx(), i * 40.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Draggable Lock Circle
            Box(
                modifier = Modifier
                    .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
                    .border(2.dp, Color.White, CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                if (dragOffsetX > 120f) {
                                    onUnlock()
                                } else if (dragOffsetX < -120f) {
                                    onLaunchCamera()
                                }
                                dragOffsetX = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-160f, 160f)
                            }
                        )
                    }
                    .clickable { onUnlock() },
                contentAlignment = Alignment.Center
            ) {
                // Lock Icon
                Canvas(modifier = Modifier.size(24.dp)) {
                    val w = size.width
                    val h = size.height
                    // Shackle
                    drawArc(
                        color = Color.White,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(w * 0.25f, h * 0.1f),
                        size = Size(w * 0.5f, h * 0.45f),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    // Body
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.15f, h * 0.42f),
                        size = Size(w * 0.7f, h * 0.5f),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Keyhole
                    drawCircle(
                        color = Color.Black,
                        radius = 2.dp.toPx(),
                        center = Offset(w * 0.5f, h * 0.62f)
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 9. ICS RECENTS / MULTITASKING SCREEN (Matches Screenshot 4!)
// -------------------------------------------------------------
@Composable
fun IcsRecentsScreen(
    onDismiss: () -> Unit,
    onLaunchApp: (String) -> Unit
) {
    val sampleRecents = listOf(
        Pair("Google+", "com.google.android.apps.plus" to R.drawable.ic_ics_google_plus),
        Pair("Browser", "com.android.browser" to R.drawable.ic_ics_browser),
        Pair("Market", "com.android.vending" to R.drawable.ic_ics_market),
        Pair("Calculator", "com.android.calculator2" to R.drawable.ic_ics_calculator),
        Pair("Camera", "com.android.camera" to R.drawable.ic_ics_camera)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(280.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Recent Apps",
                color = Color(0xFF33B5E5),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            sampleRecents.forEach { (name, info) ->
                val (pkg, iconRes) = info
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xAA001528))
                        .border(1.dp, Color(0x5533B5E5), RoundedCornerShape(4.dp))
                        .clickable { onLaunchApp(pkg) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = iconRes),
                        contentDescription = name,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = name,
                        color = Color.White,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 10. GOOGLE APPS FOLDER MODAL
// -------------------------------------------------------------
@Composable
fun GoogleAppsFolderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val googleApps = listOf(
        Triple("Google+", "com.google.android.apps.plus", R.drawable.ic_ics_google_plus),
        Triple("Gmail", "com.google.android.gm", R.drawable.ic_ics_gmail),
        Triple("Maps", "com.google.android.apps.maps", R.drawable.ic_ics_maps),
        Triple("YouTube", "com.google.android.youtube", R.drawable.ic_ics_youtube),
        Triple("Earth", "com.google.earth", R.drawable.ic_ics_earth),
        Triple("Navigation", "com.google.android.apps.maps", R.drawable.ic_ics_navigation)
    )

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xEE001020))
                .border(1.5.dp, Color(0xFF33B5E5), RoundedCornerShape(8.dp))
                .padding(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Google",
                    color = Color(0xFF33B5E5),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(googleApps) { (label, pkg, iconRes) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable {
                                    onDismiss()
                                    launchApp(context, pkg)
                                }
                                .padding(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = iconRes),
                                contentDescription = label,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 12. ICS NOTIFICATION SHADE
// -------------------------------------------------------------
@Composable
fun IcsNotificationShade(onDismiss: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = tween(300, easing = FastOutSlowInEasing)),
        exit = shrinkVertically(animationSpec = tween(200))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { 
                        scope.launch {
                            visible = false
                            delay(200)
                            onDismiss()
                        }
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .background(Color(0xFF111111))
                    .clickable(enabled = false) {} // Don't propagate clicks
            ) {
                // Top Bar with Status Icons (ICS style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Color.Black)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left side: Status icons
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(16.dp).background(Color(0xFF33B5E5), CircleShape))
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.size(16.dp).background(Color.Gray, CircleShape))
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.size(16.dp).background(Color.Gray, CircleShape))
                    }

                    // Center: Title
                    Text(text = "Notifications", color = Color(0xFF33B5E5), fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    // Right side: Time
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date()), color = Color.White, fontSize = 14.sp)
                        Box(modifier = Modifier.size(16.dp).background(Color.Gray, CircleShape).padding(2.dp))
                    }
                }

                // Quick Settings (ICS 4.0 style - minimal)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .background(Color(0xFF222222))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                        QuickTile("Wi-Fi", true)
                        QuickTile("Bluetooth", false)
                        QuickTile("GPS", true)
                        QuickTile("Mobile data", true)
                    }
                }
            }

            HoloDivider(color = Color(0xFF333333), thickness = 1.dp)

            // Notifications List
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                NotificationItem("System", "Welcome to HoloLaunch Alpha")
                NotificationItem("Update", "Android 4.0.4 update available\n5 MB • Today")
                NotificationItem("Google", "New sign-in from Nexus 7\n• Today")
            }

            // Clear button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                HoloTextButton(onClick = { onDismiss() }) {
                    Text("CLEAR", color = Color(0xFF33B5E5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Pull-down handle
        Box(
            modifier = Modifier
                .padding(top = 540.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(Color(0xFF444444), RoundedCornerShape(2.dp))
                    .clickable { onDismiss() }
            )
        }
    }
}

@Composable
fun QuickTile(label: String, enabled: Boolean) {
    var checked by remember { mutableStateOf(enabled) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(if (checked) Color(0xFF33B5E5) else Color(0xFF444444), CircleShape)
                .clickable { checked = !checked },
            contentAlignment = Alignment.Center
        ) {
            // Icon placeholder based on label
            val iconText = when(label) {
                "Wi-Fi" -> "📶"
                "Bluetooth" -> "🔵"
                "GPS" -> "✈️"
                "Mobile data" -> "📱"
                else -> "☁️"
            }
            Text(text = iconText, fontSize = 20.sp)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, color = if (checked) Color.White else Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun NotificationItem(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(Color(0xFF1A1A1A))
            .border(0.5.dp, Color.DarkGray)
            .padding(12.dp)
    ) {
        Text(text = title, color = Color(0xFF33B5E5), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(text = body, color = Color.White, fontSize = 12.sp)
    }
}

// -------------------------------------------------------------
// 11. DEVELOPER SETTINGS MODAL
// -------------------------------------------------------------
@Composable
fun DeveloperSettingsDialog(
    wallpaperMode: WallpaperMode,
    onWallpaperChange: (WallpaperMode) -> Unit,
    showAnalogClock: Boolean,
    onToggleClock: (Boolean) -> Unit,
    onTestLockScreen: () -> Unit,
    onTestRecents: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFA001020))
                .border(2.dp, Color(0xFF33B5E5), RoundedCornerShape(8.dp))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = "⚙️ Developer Settings",
                    color = Color(0xFF33B5E5),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Test Lock Screen button
                Button(
                    onClick = onTestLockScreen,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0099CC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "🔒 Test ICS Lock Screen", color = Color.White)
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Test Recents button
                Button(
                    onClick = onTestRecents,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0099CC)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "📑 Test ICS Recents / Multitasking", color = Color.White)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Wallpaper selector
                Text(text = "Live Wallpaper Mode:", color = Color.White, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = wallpaperMode == WallpaperMode.PHASE_BEAM,
                            onClick = { onWallpaperChange(WallpaperMode.PHASE_BEAM) }
                        )
                        Text(text = "Phase Beam (Blue)", color = Color.White, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = wallpaperMode == WallpaperMode.SPECTRUM_BEAMS,
                            onClick = { onWallpaperChange(WallpaperMode.SPECTRUM_BEAMS) }
                        )
                        Text(text = "Spectrum (Rainbow)", color = Color.White, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Toggle Analog Clock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Show Analog Clock Widget", color = Color.White, fontSize = 14.sp)
                    Switch(
                        checked = showAnalogClock,
                        onCheckedChange = onToggleClock
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x6633B5E5)),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(text = "Close", color = Color.White)
                }
            }
        }
    }
}

// -------------------------------------------------------------
// -------------------------------------------------------------
// 13. BUILT-IN ICS APPS
// -------------------------------------------------------------

@Composable
fun IcsCalculatorApp(onBack: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    var result by remember { mutableStateOf<Double?>(null) }
    var operator by remember { mutableStateOf<String?>(null) }
    var clearOnNext by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_calculator),
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Calculator", color = Color.White, fontSize = 20.sp)
        }

        // Display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(16.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            Text(
                text = display,
                color = Color.White,
                fontSize = 64.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Keypad
        val keys = listOf(
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "−"),
            listOf(".", "0", "=", "+")
        )

        Column(modifier = Modifier.fillMaxWidth().background(Color(0xFF1A1A1A))) {
            keys.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        val isOperator = key in listOf("÷", "×", "−", "+", "=")
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(80.dp)
                                .border(0.5.dp, Color(0xFF333333))
                                .clickable {
                                    when (key) {
                                        "=" -> {
                                            val currentVal = display.toDoubleOrNull() ?: 0.0
                                            val finalResult = when (operator) {
                                                "+" -> (result ?: 0.0) + currentVal
                                                "−" -> (result ?: 0.0) - currentVal
                                                "×" -> (result ?: 0.0) * currentVal
                                                "÷" -> if (currentVal != 0.0) (result ?: 0.0) / currentVal else 0.0
                                                else -> currentVal
                                            }
                                            display = if (finalResult % 1.0 == 0.0) finalResult.toInt().toString() else "%.4f".format(finalResult)
                                            result = null
                                            operator = null
                                            clearOnNext = true
                                        }
                                        in listOf("+", "−", "×", "÷") -> {
                                            result = display.toDoubleOrNull()
                                            operator = key
                                            clearOnNext = true
                                        }
                                        else -> {
                                            if (display == "0" || clearOnNext) {
                                                display = key
                                                clearOnNext = false
                                            } else {
                                                display += key
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = key,
                                color = if (isOperator) Color(0xFF33B5E5) else Color.White,
                                fontSize = 28.sp
                            )
                        }
                    }
                }
            }
        }

        // Navigation Bar
        IcsNavigationBar(
            onBackClick = onBack,
            onHomeClick = onBack,
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

@Composable
fun IcsPhoneDialerApp(onBack: () -> Unit, onCall: () -> Unit) {
    var number by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Color(0xFF111111))
        ) {
            listOf("Phone", "Call log", "Contacts", "Favorites").forEachIndexed { index, title ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (index == 0) Color(0xFF33B5E5) else Color.Gray,
                        fontSize = 14.sp
                    )
                    if (index == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color(0xFF33B5E5))
                        )
                    }
                }
            }
        }

        // Number Display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                color = Color.White,
                fontSize = 42.sp,
                textAlign = TextAlign.Center
            )
        }

        // Dialer
        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("*", "0", "#")
        )

        Column(modifier = Modifier.weight(1f).padding(horizontal = 24.dp)) {
            keys.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { number += key },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = key, color = Color.White, fontSize = 32.sp)
                        }
                    }
                }
            }
        }

        // Call Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(Color(0xFF222222))
                .clickable { if (number.isNotEmpty()) onCall() },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_phone),
                contentDescription = "Call",
                modifier = Modifier.size(48.dp)
            )
        }

        // Navigation Bar
        IcsNavigationBar(
            onBackClick = onBack,
            onHomeClick = onBack,
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

@Composable
fun IcsInCallApp(onHangUp: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF001020))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(Color.Gray)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = "Android User", color = Color.White, fontSize = 28.sp)
            Text(text = "Calling...", color = Color(0xFF33B5E5), fontSize = 18.sp)
            
            Spacer(modifier = Modifier.height(100.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = {}) {
                    Text("Mute", color = Color.White)
                }
                IconButton(onClick = {}) {
                    Text("Speaker", color = Color.White)
                }
            }
        }
        
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 100.dp)
                .size(80.dp)
                .clip(CircleShape)
                .background(Color.Red)
                .clickable { onHangUp() },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "End", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun IcsSettingsApp(
    onBack: () -> Unit,
    wallpaperMode: WallpaperMode,
    onWallpaperChange: (WallpaperMode) -> Unit,
    showAnalogClock: Boolean,
    onToggleClock: (Boolean) -> Unit,
    onTestLockScreen: () -> Unit,
    onTestRecents: () -> Unit = {}
) {
    var isAboutOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (isAboutOpen) {
        IcsAboutPhone(onBack = { isAboutOpen = false })
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color(0xFF111111))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ics_settings),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(text = "Settings", color = Color.White, fontSize = 20.sp)
            }

            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SettingsCategory("WIRELESS & NETWORKS")
                SettingsToggleItem("Wi-Fi", true)
                SettingsToggleItem("Bluetooth", false)
                SettingsItem("Data usage") {
                    Toast.makeText(context, "Data usage settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("More...") {
                    Toast.makeText(context, "More network settings", Toast.LENGTH_SHORT).show()
                }

                SettingsCategory("DEVICE")
                SettingsItem("Sound") {
                    Toast.makeText(context, "Sound settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Display") {
                    // Quick wallpaper switch
                    onWallpaperChange(if (wallpaperMode == WallpaperMode.PHASE_BEAM) WallpaperMode.SPECTRUM_BEAMS else WallpaperMode.PHASE_BEAM)
                }
                SettingsToggleItem("Auto-rotate", true)
                SettingsItem("Battery") {
                    Toast.makeText(context, "Battery settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Apps") {
                    Toast.makeText(context, "Apps & notifications", Toast.LENGTH_SHORT).show()
                }

                SettingsCategory("SYSTEM")
                SettingsItem("Lock screen") { onTestLockScreen() }
                SettingsItem("Daydream") {
                    Toast.makeText(context, "Daydream settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Clock widget") { onToggleClock(!showAnalogClock) }
                SettingsItem("Recents test") { onTestRecents() }
                SettingsItem("About phone") { isAboutOpen = true }
                
                // Additional ICS features with functionality
                SettingsItem("Developer settings") {
                    Toast.makeText(context, "Developer options", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Backup & reset") {
                    Toast.makeText(context, "Backup & reset settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Accessibility") {
                    Toast.makeText(context, "Accessibility settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("Storage") {
                    Toast.makeText(context, "Storage settings", Toast.LENGTH_SHORT).show()
                }
                SettingsItem("System health") {
                    Toast.makeText(context, "System health info", Toast.LENGTH_SHORT).show()
                }
            }

            IcsNavigationBar(
                onBackClick = onBack,
                onHomeClick = onBack,
                onRecentsClick = {},
                onLongPress = {}
            )
        }
    }
}

@Composable
fun IcsAboutPhone(onBack: () -> Unit) {
    var tapCount by remember { mutableStateOf(0) }
    var showEasterEgg by remember { mutableStateOf(false) }

    if (showEasterEgg) {
        IcsBeamApp(onBack = { showEasterEgg = false })
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color(0xFF111111))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "About phone", color = Color.White, fontSize = 20.sp)
            }

            Column(modifier = Modifier.weight(1f).padding(16.dp)) {
                SettingsInfoItem("System updates", "")
                SettingsInfoItem("Status", "Phone number, signal, etc.")
                SettingsInfoItem("Legal information", "")
                SettingsInfoItem("Model number", "Galaxy Nexus")
                SettingsInfoItem("Android version", "4.0.4") {
                    tapCount++
                    if (tapCount >= 3) showEasterEgg = true
                }
                SettingsInfoItem("Baseband version", "I9250XXLA2")
                SettingsInfoItem("Kernel version", "3.0.8-gaaa6d34")
                SettingsInfoItem("Build number", "IMM76D")
            }

            IcsNavigationBar(
                onBackClick = onBack,
                onHomeClick = onBack,
                onRecentsClick = {},
                onLongPress = {}
            )
        }
    }
}

@Composable
fun IcsBeamApp(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onBack() },
        contentAlignment = Alignment.Center
    ) {
        PhaseBeamLiveWallpaper()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "Android 4.0.4", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(text = "Ice Cream Sandwich", color = Color(0xFF33B5E5), fontSize = 20.sp)
            Spacer(modifier = Modifier.height(48.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_ics_google_plus), // Stand-in for Droid
                contentDescription = null,
                modifier = Modifier.size(200.dp)
            )
        }
    }
}

@Composable
fun SettingsCategory(title: String) {
    Text(
        text = title,
        color = Color(0xFF33B5E5),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
    )
    HoloDivider(color = Color(0xFF333333), thickness = 1.dp)
}

@Composable
fun SettingsItem(title: String, onClick: () -> Unit = {}) {
    Column(modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            modifier = Modifier.padding(16.dp)
        )
        HoloDivider(color = Color(0xFF222222), thickness = 0.5.dp)
    }
}

@Composable
fun SettingsToggleItem(title: String, initialValue: Boolean) {
    var checked by remember { mutableStateOf(initialValue) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = Color.White, fontSize = 18.sp)
        HoloSwitch(checked = checked, onCheckedChange = { checked = it })
    }
    HoloDivider(color = Color(0xFF222222), thickness = 0.5.dp)
}

@Composable
fun SettingsInfoItem(title: String, summary: String, onClick: () -> Unit = {}) {
    Column(modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp)) {
        Text(text = title, color = Color.White, fontSize = 18.sp)
        if (summary.isNotEmpty()) {
            Text(text = summary, color = Color.Gray, fontSize = 14.sp)
        }
    }
    HoloDivider(color = Color(0xFF222222), thickness = 0.5.dp)
}

// -------------------------------------------------------------
// 17. ICS CAMERA APP - Full screen with blue shutter button
// -------------------------------------------------------------
@Composable
fun IcsCameraApp(onBack: () -> Unit) {
    var hasTakenPhoto by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // App Bar (hidden in fullscreen)
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color(0xFF111111))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_ics_camera),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).clickable { onBack() }
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(text = "Camera", color = Color.White, fontSize = 20.sp)
            }
        }

        // Full-screen Camera Preview (or photo view)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (hasTakenPhoto) {
                // Photo view - full screen
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "📷 Photo Captured!",
                            fontSize = 32.sp,
                            color = Color(0xFF33B5E5)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Photo saved to Gallery",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        HoloButton(
                            onClick = { hasTakenPhoto = false },
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(text = "OK", color = Color.White)
                        }
                    }
                }
            } else {
                // Camera preview
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Camera Preview",
                        color = Color.Gray,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Shutter Button - Larger and more prominent with blue theme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(Color(0xFF33B5E5), CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .clickable { hasTakenPhoto = true },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .background(Color.White, CircleShape)
                )
            }
        }

        // Navigation Bar with authentic Android 4 icons
        IcsNavigationBar(
            onBackClick = {},
            onHomeClick = { onBack() },
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

// -------------------------------------------------------------
// 18. ICS GALLERY APP
// -------------------------------------------------------------
@Composable
fun IcsGalleryApp(onBack: () -> Unit) {
    val photos = listOf(
        "photo_01.jpg",
        "photo_02.jpg",
        "photo_03.jpg",
        "photo_04.jpg",
        "photo_05.jpg"
    )
    var selectedPhoto by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_gallery),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clickable { onBack() }
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "Gallery", color = Color.White, fontSize = 20.sp)
        }

        // Photo Grid
        val currentSelected = selectedPhoto
        if (currentSelected == null) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(4.dp)
            ) {
                items(photos) { photo ->
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .aspectRatio(1f)
                            .background(Color(0xFF333333))
                            .clickable { selectedPhoto = photo },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "📷", fontSize = 32.sp)
                    }
                }
            }
        } else {
            // Full screen photo view
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = currentSelected,
                        color = Color.White,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(300.dp)
                            .background(Color(0xFF555555)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "Full Photo View", color = Color.Gray, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { selectedPhoto = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333))
                    ) {
                        Text(text = "Back to Gallery", color = Color.White)
                    }
                }
            }
        }

        // Navigation Bar
        IcsNavigationBar(
            onBackClick = onBack,
            onHomeClick = onBack,
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

// -------------------------------------------------------------
// 19. ICS YOUTUBE APP
// -------------------------------------------------------------
@Composable
fun IcsYouTubeApp(onBack: () -> Unit) {
    val videos = listOf(
        VideoItem("Android 4.0 ICS Demo", "YouTube Play", "5:24"),
        VideoItem("ICS Live Wallpaper Walkthrough", "YouTube Play", "8:15"),
        VideoItem("How Google Works", "GooglePlay", "12:45"),
        VideoItem("ICS Camera Features", "Tech Review", "3:52")
    )
    var currentVideo by remember { mutableStateOf<VideoItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_youtube),
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(text = "YouTube", color = Color.White, fontSize = 20.sp)
        }

        if (currentVideo == null) {
            // Video List
            LazyColumn(
                modifier = Modifier.weight(1f)
            ) {
                items(videos) { video ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { currentVideo = video }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(Color(0xFF333333)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "▶️", fontSize = 24.sp, color = Color(0xFF33B5E5))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(text = video.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(text = video.channel, color = Color.Gray, fontSize = 12.sp)
                            Text(text = video.duration, color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            // Video Player
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(300.dp)
                            .background(Color(0xFF222222)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "▶️ ${currentVideo?.title}", fontSize = 16.sp, color = Color.White)
                            Text(text = currentVideo?.channel ?: "", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = currentVideo?.duration ?: "", color = Color.Gray)
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { currentVideo = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333))
                    ) {
                        Text(text = "Back to Videos", color = Color.White)
                    }
                }
            }
        }

        // Navigation Bar
        IcsNavigationBar(
            onBackClick = onBack,
            onHomeClick = onBack,
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

data class VideoItem(val title: String, val channel: String, val duration: String)

// -------------------------------------------------------------
// 20. ICS BROWSER APP
// -------------------------------------------------------------
@Composable
fun IcsBrowserApp(onBack: () -> Unit) {
    var currentUrl by remember { mutableStateOf("https://www.google.com") }
    var isLoading by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_ics_browser),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clickable { onBack() }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Browser", color = Color.White, fontSize = 20.sp)
        }

        // Web View Placeholder
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF222222)),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "Loading...", color = Color.Gray, modifier = Modifier.padding(bottom = 16.dp))
                    CircularProgressIndicator(
                        color = Color(0xFF33B5E5),
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = currentUrl, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
                    Text(text = "🔒 Secure connection\n[Browser content would appear here]", color = Color.Gray)
                }
            }
        }

        // URL Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "🔒", color = Color.White, fontSize = 16.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = currentUrl, color = Color.White, fontSize = 12.sp, maxLines = 1)
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color(0xFF33B5E5), CircleShape)
                    .clickable { /* Refresh */ },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "⟳", fontSize = 12.sp, color = Color.Black)
            }
        }

        // Navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(text = "←", color = Color(0xFF33B5E5), fontSize = 18.sp, modifier = Modifier.clickable { /* Back */ })
            Text(text = "→", color = Color(0xFF33B5E5), fontSize = 18.sp, modifier = Modifier.clickable { /* Forward */ })
            Text(text = "🗑️", color = Color.Gray, fontSize = 18.sp, modifier = Modifier.clickable { /* Bookmarks */ })
        }

        // Navigation Bar
        IcsNavigationBar(
            onBackClick = onBack,
            onHomeClick = onBack,
            onRecentsClick = {},
            onLongPress = {}
        )
    }
}

// HELPER UTILITIES
// -------------------------------------------------------------
fun loadInstalledApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }

    return pm.queryIntentActivities(mainIntent, 0).map { resolveInfo ->
        val label = resolveInfo.loadLabel(pm).toString()
        val pkg = resolveInfo.activityInfo.packageName
        val sysIcon = resolveInfo.loadIcon(pm)
        val icsRes = matchIcsIcon(label, pkg)
        AppEntry(label, pkg, sysIcon, icsRes)
    }.sortedBy { it.label.lowercase() }
}

fun matchIcsIcon(label: String, pkg: String): Int? {
    val l = label.lowercase()
    val p = pkg.lowercase()

    return when {
        l.contains("camera") || p.contains("camera") -> R.drawable.ic_ics_camera
        l.contains("phone") || l.contains("dialer") || p.contains("dialer") -> R.drawable.ic_ics_phone
        l.contains("contact") || l.contains("people") || p.contains("contact") -> R.drawable.ic_ics_people
        l.contains("message") || l.contains("sms") || p.contains("mms") || p.contains("messaging") -> R.drawable.ic_ics_messaging
        l.contains("browser") || l.contains("chrome") || p.contains("browser") -> R.drawable.ic_ics_browser
        l.contains("calculator") || p.contains("calculator") -> R.drawable.ic_ics_calculator
        l.contains("calendar") || p.contains("calendar") -> R.drawable.ic_ics_calendar
        l.contains("clock") || p.contains("deskclock") || p.contains("alarm") -> R.drawable.ic_ics_clock
        l.contains("gallery") || l.contains("photos") || p.contains("gallery") -> R.drawable.ic_ics_gallery
        l.contains("gmail") || p.contains("gm") -> R.drawable.ic_ics_gmail
        l.contains("email") || l.contains("mail") -> R.drawable.ic_ics_email
        l.contains("map") || p.contains("maps") -> R.drawable.ic_ics_maps
        l.contains("market") || l.contains("play store") || p.contains("vending") -> R.drawable.ic_ics_market
        l.contains("music") || p.contains("music") -> R.drawable.ic_ics_music
        l.contains("setting") || p.contains("settings") -> R.drawable.ic_ics_settings
        l.contains("download") -> R.drawable.ic_ics_downloads
        l.contains("youtube") -> R.drawable.ic_ics_youtube
        l.contains("earth") || p.contains("earth") -> R.drawable.ic_ics_earth
        l.contains("navigation") || p.contains("maps") && l.contains("navigation") -> R.drawable.ic_ics_navigation
        l.contains("news") || l.contains("weather") -> R.drawable.ic_ics_news_weather
        l.contains("place") || p.contains("places") -> R.drawable.ic_ics_places
        l.contains("google") -> R.drawable.ic_ics_google
        l.contains("plus") || p.contains("plus") -> R.drawable.ic_ics_google_plus
        else -> null
    }
}

fun launchApp(context: Context, packageName: String) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (launchIntent != null) {
        context.startActivity(launchIntent)
    } else {
        Toast.makeText(context, "Cannot open $packageName", Toast.LENGTH_SHORT).show()
    }
}

fun tryLaunch(context: Context, intent: Intent, errorMsg: String) {
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
    }
}
