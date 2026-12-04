package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.LocalWeather
import com.example.ui.theme.LpSkyDayBottom
import com.example.ui.theme.LpSkyDayMid
import com.example.ui.theme.LpSkyDayTop
import com.example.ui.theme.LpSkyNightBottom
import com.example.ui.theme.LpSkyNightMid
import com.example.ui.theme.LpSkyNightTop
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TimeWeatherWidget(
    weather: LocalWeather?,
    unit: String,
    loading: Boolean,
    error: String?,
    onToggleUnit: () -> Unit,
    onRefresh: () -> Unit,
    onSearchLocation: (String) -> Unit,
    onUseGps: (Double, Double) -> Unit,
    onResetAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var nowTime by remember { mutableStateOf(LocalTime.now()) }
    var nowDate by remember { mutableStateOf(LocalDate.now()) }
    var editingLocation by remember { mutableStateOf(false) }
    var locationInput by remember { mutableStateOf("") }
    var gpsStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            nowTime = LocalTime.now()
            nowDate = LocalDate.now()
            delay(1_000L)
        }
    }

    val readLastLocation = {
        val loc = getBestLastKnownLocation(context)
        if (loc != null) {
            gpsStatus = null
            onUseGps(loc.first, loc.second)
            editingLocation = false
        } else {
            gpsStatus = "GPS location unavailable. Enter a city or ZIP instead."
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            readLastLocation()
        } else {
            gpsStatus = "Location permission denied. Enter a city or ZIP below."
        }
    }

    val isDay = weather?.isDay ?: (nowTime.hour in 6..18)
    val weatherCode = weather?.weatherCode ?: 0
    val skyBrush = if (isDay) {
        Brush.verticalGradient(listOf(LpSkyDayTop, LpSkyDayMid, LpSkyDayBottom))
    } else {
        Brush.verticalGradient(listOf(LpSkyNightTop, LpSkyNightMid, LpSkyNightBottom))
    }

    val timeFmt = remember { DateTimeFormatter.ofPattern("h:mm", Locale.getDefault()) }
    val amPmFmt = remember { DateTimeFormatter.ofPattern("a", Locale.getDefault()) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()) }

    val tempText = when {
        weather == null -> "--°"
        unit == "C" && weather.tempC != null -> "${weather.tempC.roundToInt()}°C"
        weather.tempF != null -> "${weather.tempF.roundToInt()}°F"
        else -> "--°"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (editingLocation) 330.dp else 255.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(skyBrush),
    ) {
        WeatherHorizonCanvas(
            weatherCode = weatherCode,
            isDay = isDay,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Location & Unit/Refresh buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            editingLocation = !editingLocation
                            gpsStatus = null
                        }
                        .testTag("weather_location_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = "Change weather location",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = weather?.city ?: if (loading) "Locating..." else "Local Area",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onToggleUnit)
                            .testTag("weather_unit_toggle"),
                    ) {
                        Text(
                            text = "°$unit",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .testTag("weather_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh weather",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (editingLocation) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xCC0D1426),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        OutlinedTextField(
                            value = locationInput,
                            onValueChange = { locationInput = it },
                            placeholder = { Text("City or 5-digit US ZIP", color = Color.White.copy(alpha = 0.65f)) },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        if (locationInput.isNotBlank()) {
                                            onSearchLocation(locationInput)
                                            editingLocation = false
                                        }
                                    },
                                    modifier = Modifier.testTag("weather_search_submit"),
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = "Search location", tint = Color.White)
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (locationInput.isNotBlank()) {
                                        onSearchLocation(locationInput)
                                        editingLocation = false
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF7DD3FC),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weather_location_input"),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        readLastLocation()
                                    } else {
                                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                },
                                modifier = Modifier.testTag("weather_gps_button"),
                            ) {
                                Icon(
                                    Icons.Default.MyLocation,
                                    contentDescription = "Use GPS",
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Use GPS", color = Color(0xFF7DD3FC))
                            }
                            TextButton(
                                onClick = {
                                    onResetAuto()
                                    editingLocation = false
                                },
                                modifier = Modifier.testTag("weather_auto_button"),
                            ) {
                                Text("Auto-detect", color = Color.White.copy(alpha = 0.9f))
                            }
                        }
                        if (!gpsStatus.isNullOrBlank()) {
                            Text(
                                text = gpsStatus!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFCD34D),
                            )
                        }
                    }
                }
            }

            // Bottom: Live Clock + Temperature & Condition
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = nowTime.format(timeFmt),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp),
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = nowTime.format(amPmFmt),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Text(
                        text = nowDate.format(dateFmt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = tempText,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                    Text(
                        text = weather?.condition ?: if (error != null) "Offline" else "Syncing...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherHorizonCanvas(
    weatherCode: Int,
    isDay: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "weatherAnim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "weatherPhase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "weatherPulse",
    )

    val isRain = weatherCode in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82)
    val isSnow = weatherCode in listOf(71, 73, 75, 77, 85, 86)
    val isStorm = weatherCode in listOf(95, 96, 99)
    val isCloudy = weatherCode in listOf(2, 3, 45, 48) || isRain || isSnow || isStorm

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Rolling dark-blue horizon hills
        val backHill = Path().apply {
            moveTo(0f, h * 0.78f)
            quadraticTo(w * 0.30f, h * 0.62f, w * 0.62f, h * 0.76f)
            quadraticTo(w * 0.85f, h * 0.85f, w, h * 0.72f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(backHill, color = Color(0x330B144A))

        val frontHill = Path().apply {
            moveTo(0f, h * 0.86f)
            quadraticTo(w * 0.45f, h * 0.75f, w, h * 0.88f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(frontHill, color = Color(0x55081038))

        val celestialCenter = Offset(w * 0.78f, h * 0.36f)
        if (isDay) {
            // Glowing rotating sun
            drawCircle(
                color = Color(0x35FDE047),
                radius = 48.dp.toPx() * (0.92f + 0.08f * pulse),
                center = celestialCenter,
            )
            drawCircle(
                color = Color(0xFFFACC15),
                radius = 22.dp.toPx(),
                center = celestialCenter,
            )
            val rayCount = 8
            val baseAngle = phase * 2f * PI.toFloat()
            for (i in 0 until rayCount) {
                val a = baseAngle + i * (2f * PI.toFloat() / rayCount)
                val r1 = 27.dp.toPx()
                val r2 = 35.dp.toPx()
                drawLine(
                    color = Color(0xBBFEF08A),
                    start = Offset(celestialCenter.x + cos(a) * r1, celestialCenter.y + sin(a) * r1),
                    end = Offset(celestialCenter.x + cos(a) * r2, celestialCenter.y + sin(a) * r2),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        } else {
            // Twinkling stars + crescent moon
            val stars = listOf(
                Offset(w * 0.14f, h * 0.28f),
                Offset(w * 0.30f, h * 0.22f),
                Offset(w * 0.50f, h * 0.30f),
                Offset(w * 0.62f, h * 0.18f),
                Offset(w * 0.90f, h * 0.24f),
            )
            stars.forEachIndexed { idx, pt ->
                val alpha = if (idx % 2 == 0) pulse else (1.4f - pulse).coerceIn(0.3f, 1f)
                drawCircle(Color.White.copy(alpha = alpha * 0.85f), radius = 2.dp.toPx(), center = pt)
            }
            drawCircle(Color(0xFFFEF3C7), radius = 19.dp.toPx(), center = celestialCenter)
            drawCircle(
                color = LpSkyNightMid,
                radius = 16.dp.toPx(),
                center = Offset(celestialCenter.x + 8.dp.toPx(), celestialCenter.y - 5.dp.toPx()),
            )
        }

        if (isCloudy) {
            val drift = sin(phase * 2f * PI.toFloat()) * 14.dp.toPx()
            val cx = w * 0.68f + drift
            val cy = h * 0.42f
            val cloudColor = Color.White.copy(alpha = if (isStorm) 0.55f else 0.78f)
            drawCircle(cloudColor, 18.dp.toPx(), Offset(cx - 18.dp.toPx(), cy))
            drawCircle(cloudColor, 22.dp.toPx(), Offset(cx, cy - 6.dp.toPx()))
            drawCircle(cloudColor, 16.dp.toPx(), Offset(cx + 20.dp.toPx(), cy + 2.dp.toPx()))
        }

        if (isRain || isStorm) {
            for (i in 0 until 7) {
                val dropX = w * (0.52f + i * 0.06f)
                val dropY = ((phase * h * 0.55f + i * 28f) % (h * 0.45f)) + h * 0.45f
                drawLine(
                    color = Color(0xAA93C5FD),
                    start = Offset(dropX, dropY),
                    end = Offset(dropX - 4.dp.toPx(), dropY + 11.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        if (isSnow) {
            for (i in 0 until 8) {
                val sx = w * (0.48f + i * 0.06f) + sin(phase * 6f + i) * 5.dp.toPx()
                val sy = ((phase * h * 0.45f + i * 24f) % (h * 0.45f)) + h * 0.45f
                drawCircle(Color.White.copy(alpha = 0.85f), 2.5.dp.toPx(), Offset(sx, sy))
            }
        }

        if (isStorm && pulse > 0.88f) {
            val bolt = Path().apply {
                moveTo(w * 0.70f, h * 0.48f)
                lineTo(w * 0.66f, h * 0.62f)
                lineTo(w * 0.71f, h * 0.62f)
                lineTo(w * 0.65f, h * 0.78f)
            }
            drawPath(bolt, color = Color(0xFFFDE047))
        }
    }
}

@SuppressLint("MissingPermission")
private fun getBestLastKnownLocation(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.NETWORK_PROVIDER,
        LocationManager.GPS_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )
    for (p in providers) {
        val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
        if (loc != null) return loc.latitude to loc.longitude
    }
    return null
}
