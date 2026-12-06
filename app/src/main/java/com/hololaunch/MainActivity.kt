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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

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
    BROWSER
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
    var isLocked by remember { mutableStateOf(false) }
    var isAppDrawerOpen by remember { mutableStateOf(false) }
    var isGoogleFolderOpen by remember { mutableStateOf(false) }
    var isRecentsOpen by remember { mutableStateOf(false) }
    var isDevSettingsOpen by remember { mutableStateOf(false) }
    var wallpaperMode by remember { mutableStateOf(WallpaperMode.PHASE_BEAM) }
    var showAnalogClock by remember { mutableStateOf(true) }

    // Intercept Back button
    BackHandler(enabled = isAppDrawerOpen || isGoogleFolderOpen || isRecentsOpen || isDevSettingsOpen || isLocked) {
        when {
            isGoogleFolderOpen -> isGoogleFolderOpen = false
            isAppDrawerOpen -> isAppDrawerOpen = false
            isRecentsOpen -> isRecentsOpen = false
            isDevSettingsOpen -> isDevSettingsOpen = false
            isLocked -> { /* Stay locked */ }
        }
    }

    // Load installed apps & map to authentic ICS icons
    val installedApps = remember {
        loadInstalledApps(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live Wallpaper Background
        when (wallpaperMode) {
            WallpaperMode.PHASE_BEAM -> PhaseBeamLiveWallpaper()
            WallpaperMode.SPECTRUM_BEAMS -> SpectrumBeamsLiveWallpaper()
        }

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
                targetState = isAppDrawerOpen,
                transitionSpec = {
                    fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(200))
                },
                label = "DrawerTransition"
            ) { drawerOpen ->
                if (drawerOpen) {
                    IcsAppDrawer(
                        apps = installedApps,
                        onAppClick = { app ->
                            launchApp(context, app.packageName)
                        },
                        onClose = { isAppDrawerOpen = false },
                        onOpenSettings = { isDevSettingsOpen = true }
                    )
                } else {
                    IcsHomeScreen(
                        showAnalogClock = showAnalogClock,
                        onOpenDrawer = { isAppDrawerOpen = true },
                        onOpenGoogleFolder = { isGoogleFolderOpen = true },
                        onOpenRecents = { isRecentsOpen = true },
                        onLongPressHome = { isDevSettingsOpen = true }
                    )
                }
            }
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
    onOpenGoogleFolder: () -> Unit,
    onOpenRecents: () -> Unit,
    onLongPressHome: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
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

        // MIDDLE: Desktop Area (Analog Clock + Desktop Icons)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            // Analog Clock Widget in the Center of Desktop
            if (showAnalogClock) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 28.dp)
                        .size(160.dp)
                        .clickable {
                            val clockIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
                            tryLaunch(context, clockIntent, "Clock app not found")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    IcsAnalogClockWidget()
                }
            }

            // Camera shortcut (Bottom-left of desktop, exactly as in screenshot)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 24.dp, start = 8.dp)
            ) {
                HomeScreenIcon(
                    label = "Camera",
                    iconRes = R.drawable.ic_ics_camera,
                    onClick = {
                        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        tryLaunch(context, intent, "Camera not found")
                    }
                )
            }

            // Google Apps Folder shortcut (Bottom-right of desktop, exactly as in screenshot)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 24.dp, end = 8.dp)
            ) {
                HomeScreenIcon(
                    label = "Google Apps",
                    customContent = {
                        IcsFolderStackIcon()
                    },
                    onClick = onOpenGoogleFolder
                )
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
                onBackClick = {
                    (context as? Activity)?.onBackPressed()
                },
                onHomeClick = {
                    // Refresh or scroll to top
                    Toast.makeText(context, "HoloLaunch Home", Toast.LENGTH_SHORT).show()
                },
                onRecentsClick = onOpenRecents,
                onLongPress = onLongPressHome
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
            Canvas(modifier = Modifier.size(22.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.7f, h * 0.15f)
                    lineTo(w * 0.25f, h * 0.5f)
                    lineTo(w * 0.7f, h * 0.85f)
                }
                drawPath(path, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        // Home Button
        IconButton(onClick = onHomeClick) {
            Canvas(modifier = Modifier.size(24.dp)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.5f, h * 0.15f)
                    lineTo(w * 0.85f, h * 0.5f)
                    lineTo(w * 0.75f, h * 0.5f)
                    lineTo(w * 0.75f, h * 0.85f)
                    lineTo(w * 0.25f, h * 0.85f)
                    lineTo(w * 0.25f, h * 0.5f)
                    lineTo(w * 0.15f, h * 0.5f)
                    close()
                }
                drawPath(path, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        // Recents Button (Tap for recents, long press for dev settings)
        IconButton(onClick = onRecentsClick) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val w = size.width
                val h = size.height
                // Back card
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.7f),
                    topLeft = Offset(w * 0.28f, h * 0.12f),
                    size = Size(w * 0.58f, h * 0.58f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
                // Front card
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(w * 0.14f, h * 0.28f),
                    size = Size(w * 0.58f, h * 0.58f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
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
                .background(Color(0x3333B5E5))
        )

        // Content Area
        if (selectedTab == 0) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(apps) { app ->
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
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0099CC))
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
