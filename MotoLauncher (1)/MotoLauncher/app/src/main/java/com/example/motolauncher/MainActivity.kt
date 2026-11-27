package com.example.motolauncher

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas as ACanvas
import android.graphics.Color as AColor
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// ---- Paleta e-ink -------------------------------------------------------
private val Paper = Color(0xFFD3D7C8)
private val Ink = Color(0xFF181A15)

// Para una fuente pixelada: pon un .ttf (p. ej. VT323) en res/font/vt323.ttf
// y cambia por: FontFamily(Font(R.font.vt323))
private val ScreenFont = FontFamily.Monospace

data class AppEntry(val label: String, val packageName: String)

class MainActivity : ComponentActivity() {
    private var homeTick by mutableIntStateOf(0)

    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AColor.TRANSPARENT
        window.navigationBarColor = AColor.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        askToBeDefaultHome()
        setContent { MotoLauncher(homeTick) }
    }

    // Al pulsar el botón de inicio estando ya dentro del launcher, vuelve al reloj
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeTick++
    }

    // Pide a Android que este launcher sea la pantalla de inicio fija
    private fun askToBeDefaultHome() {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
            }
        } else {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }
}

@Composable
fun MotoLauncher(homeTick: Int) {
    val ctx = LocalContext.current
    var inMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = inMenu) { inMenu = false }
    LaunchedEffect(homeTick) { inMenu = false }

    // La primera vez aplica el fondo e-ink (pantalla de inicio y de bloqueo)
    LaunchedEffect(Unit) {
        val prefs = ctx.getSharedPreferences("moto", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("wallpaper_set", false)) {
            setWallpaperWithToast(ctx)
            prefs.edit().putBoolean("wallpaper_set", true).apply()
        }
    }

    // Fondo transparente: se ve el fondo de pantalla del sistema
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        if (inMenu) {
            Box(Modifier.fillMaxSize().background(Paper)) {
                MenuScreen(onBack = { inMenu = false })
            }
        } else {
            HomeScreen(onMenu = { inMenu = true })
        }
    }
}

// ---- Pantalla de inicio -------------------------------------------------
@Composable
fun HomeScreen(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000)
        }
    }
    val battery = rememberBattery()
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now).uppercase()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Barra de estado
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MotoText("▂▄▆█", 16)
            MotoText(batteryBar(battery) + " $battery%", 16)
        }
        Rule()

        // Reloj
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable {
                    ctx.startActivity(
                        Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MotoText(time, 84, bold = true)
            Spacer(Modifier.height(8.dp))
            MotoText(date, 20)
        }

        // Teclas de función
        Rule()
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SoftKey("Menú", onMenu)
            SoftKey("Fondo") { scope.launch { setWallpaperWithToast(ctx) } }
            SoftKey("Nombres") {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}

// ---- Menú: cuadrícula de íconos monocromáticos --------------------------
@Composable
fun MenuScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { loadApps(ctx) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp)) {
        MotoText("MENÚ", 20, bold = true)
        Rule()
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(apps, key = { it.packageName }) { app ->
                AppCell(app) { launchApp(ctx, app.packageName) }
            }
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            SoftKey("Atrás", onBack)
        }
    }
}

@Composable
fun AppCell(app: AppEntry, onClick: () -> Unit) {
    val pm = LocalContext.current.packageManager
    val icon by produceState<ImageBitmap?>(IconCache[app.packageName], app.packageName) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                IconCache[app.packageName]
                    ?: runCatching { ditherIcon(pm.getApplicationIcon(app.packageName)) }
                        .getOrNull()
                        ?.also { IconCache[app.packageName] = it }
            }
        }
    }

    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()

    Column(
        Modifier
            .fillMaxWidth()
            .padding(3.dp)
            .background(if (pressed) Ink else Paper)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            icon?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    filterQuality = FilterQuality.None, // píxeles nítidos
                    colorFilter = if (pressed) ColorFilter.tint(Paper, BlendMode.SrcIn) else null
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        MotoText(
            app.label, 12,
            color = if (pressed) Paper else Ink,
            maxLines = 1, center = true
        )
    }
}

// ---- Íconos: pasan a 1 bit (tinta/papel) con trama tipo e-ink -----------
private val IconCache = ConcurrentHashMap<String, ImageBitmap>()
private val Bayer4 = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

fun ditherIcon(drawable: Drawable, size: Int = 64): ImageBitmap {
    val src = createBitmap(size, size)
    val canvas = ACanvas(src)
    canvas.drawColor(AColor.WHITE)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)

    val px = IntArray(size * size)
    src.getPixels(px, 0, size, 0, 0, size, size)
    val ink = AColor.parseColor("#181A15")
    for (y in 0 until size) {
        for (x in 0 until size) {
            val i = y * size + x
            val p = px[i]
            val r = (p shr 16) and 255
            val g = (p shr 8) and 255
            val b = p and 255
            var luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            luma = ((luma - 0.5f) * 1.35f + 0.5f).coerceIn(0f, 1f) // más contraste
            val t = (Bayer4[(y % 4) * 4 + (x % 4)] + 0.5f) / 16f
            px[i] = if (luma < t) ink else 0 // transparente = papel
        }
    }
    val out = createBitmap(size, size)
    out.setPixels(px, 0, size, 0, 0, size, size)
    return out.asImageBitmap()
}

// ---- Piezas pequeñas ----------------------------------------------------
@Composable
fun MotoText(
    text: String,
    size: Int,
    bold: Boolean = false,
    color: Color = Ink,
    maxLines: Int = Int.MAX_VALUE,
    center: Boolean = false
) {
    androidx.compose.material3.Text(
        text = text,
        color = color,
        fontSize = size.sp,
        fontFamily = ScreenFont,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (center) TextAlign.Center else null,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier
    )
}

@Composable
fun SoftKey(label: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).padding(8.dp)) {
        MotoText(label, 20, bold = true)
    }
}

@Composable
fun Rule() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(2.dp)
            .background(Ink)
    )
}

// ---- Fondo de pantalla (inicio + bloqueo) -------------------------------
fun applyWallpaper(ctx: Context) {
    val dm = ctx.resources.displayMetrics
    val w = dm.widthPixels
    val h = dm.heightPixels
    val bmp = createBitmap(w, h)
    val canvas = ACanvas(bmp)
    canvas.drawColor(AColor.parseColor("#D3D7C8"))
    // Textura de puntos muy sutil, como el grano de una pantalla e-ink
    val dot = android.graphics.Paint().apply { color = AColor.parseColor("#C6CBB9") }
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + 2).toFloat(), (y + 2).toFloat(), dot)
            x += 8
        }
        y += 8
    }
    WallpaperManager.getInstance(ctx).setBitmap(
        bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    )
}

suspend fun setWallpaperWithToast(ctx: Context) {
    val ok = withContext(Dispatchers.IO) { runCatching { applyWallpaper(ctx) }.isSuccess }
    Toast.makeText(
        ctx, if (ok) "Fondo aplicado" else "No se pudo aplicar el fondo", Toast.LENGTH_SHORT
    ).show()
}

// ---- Utilidades ---------------------------------------------------------
fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .filter { it.packageName != ctx.packageName }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

fun launchApp(ctx: Context, pkg: String) {
    ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(it)
    }
}

fun batteryBar(level: Int): String {
    val filled = ((level + 12) / 25).coerceIn(0, 4)
    return "[" + "■".repeat(filled) + "□".repeat(4 - filled) + "]"
}

@Composable
fun rememberBattery(): Int {
    val ctx = LocalContext.current
    var level by remember { mutableIntStateOf(100) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (l >= 0) level = l * 100 / s
            }
        }
        val sticky = ContextCompat.registerReceiver(
            ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        sticky?.let { receiver.onReceive(ctx, it) }
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return level
}
