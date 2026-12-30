package com.example.agriculture_management.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.data.repository.FarmWeather
import com.example.agriculture_management.data.repository.OpenMeteoWeather
import com.example.agriculture_management.data.repository.WeatherPlace
import com.example.agriculture_management.platform.location.DeviceLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun FarmWeatherCard(farmId: String) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("farm_weather", android.content.Context.MODE_PRIVATE) }
    val colors = FarmColors
    val placeKey = "$farmId:place"
    val weatherKey = "$farmId:forecast"
    var place by remember(farmId) {
        mutableStateOf(prefs.getString(placeKey, null)?.let { runCatching { WeatherPlace.fromJson(JSONObject(it)) }.getOrNull() })
    }
    var weather by remember(farmId) {
        mutableStateOf(prefs.getString(weatherKey, null)?.let { runCatching { FarmWeather.fromJson(JSONObject(it)) }.getOrNull() })
    }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var showPlaces by rememberSaveable { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf("") }
    val locationScope = rememberCoroutineScope()

    fun usePlace(result: WeatherPlace) {
        if (place != result) {
            weather = null
            prefs.edit().putString(placeKey, result.toJson().toString()).remove(weatherKey).apply()
            place = result
        }
        showPlaces = false
    }
    fun fetchCurrentLocation() {
        if (locating) return
        locating = true
        locationMessage = ""
        locationScope.launch {
            try {
                val point = DeviceLocation.current(context)
                if (point == null) {
                    locationMessage = "Không lấy được vị trí hiện tại. Hãy bật GPS cho thiết bị rồi thử lại."
                } else {
                    val address = DeviceLocation.reverseGeocode(context, point)
                    val label = address?.take(60)?.takeIf { it.isNotBlank() } ?: "Vị trí hiện tại"
                    usePlace(WeatherPlace(label, point.latitude, point.longitude))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                locationMessage = "Không lấy được vị trí hiện tại. Hãy bật GPS cho thiết bị rồi thử lại."
            } finally {
                locating = false
            }
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (DeviceLocation.hasPermission(context)) fetchCurrentLocation()
        else locationMessage = "Cần quyền truy cập vị trí để dùng vị trí hiện tại."
    }

    LaunchedEffect(place, refresh) {
        val selected = place ?: return@LaunchedEffect
        if (refresh == 0 && weather?.let { System.currentTimeMillis() - it.fetchedAt in 0..1_800_000 } == true) return@LaunchedEffect
        loading = true
        error = false
        try {
            val update = OpenMeteoWeather.forecast(selected)
            weather = update
            prefs.edit().putString(weatherKey, update.toJson().toString()).apply()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }

    val forecast = weather
    val conditions = when (forecast?.code) {
        0 -> "Trời quang"
        45, 48 -> "Sương mù"
        71, 73, 75, 77, 85, 86 -> "Có tuyết"
        95, 96, 99 -> "Dông"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "Có mưa"
        else -> "Có mây"
    }
    val oldForecast = forecast != null && System.currentTimeMillis() - forecast.fetchedAt > 3_600_000
    ReferenceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                val icon = when (forecast?.code ?: -1) {
                    0, 1 -> Icons.Outlined.WbSunny
                    in 51..99 -> Icons.Outlined.Thunderstorm
                    else -> Icons.Outlined.Cloud
                }
                Icon(icon, null, Modifier.size(37.dp), tint = colors.accent)
                Column(Modifier.weight(1f)) {
                    Text(forecast?.let { "${it.temperature}°C · $conditions" } ?: "Thời tiết", color = colors.text, fontWeight = FontWeight.Bold)
                    Text(place?.name ?: "Chọn khu vực nông trại", Modifier.clickable { showPlaces = true }, color = colors.muted, fontSize = 12.sp)
                }
                if (forecast != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Độ ẩm  ${forecast.humidity}%", fontSize = 11.sp, color = colors.text)
                    Text("Gió  ${forecast.wind} km/h", fontSize = 11.sp, color = colors.text)
                    forecast.rain?.let { Text("Mưa hôm nay  $it%", fontSize = 11.sp, color = colors.text) }
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        error && forecast == null -> "Không lấy được dự báo"
                        error || oldForecast -> "Dự báo đã lưu · Open-Meteo"
                        forecast != null -> "Nguồn Open-Meteo"
                        else -> "Dự báo qua Open-Meteo"
                    },
                    Modifier.weight(1f), fontSize = 10.sp, color = colors.muted
                )
                Text(if (place == null) "Chọn khu vực" else "Đổi khu vực", Modifier.clickable { showPlaces = true }.padding(5.dp), fontSize = 11.sp, color = colors.accent)
                if (place != null) Text(if (error) "Thử lại" else "Cập nhật", Modifier.clickable(enabled = !loading) { refresh++ }.padding(5.dp), fontSize = 11.sp, color = colors.accent)
            }
        }
    }

    if (showPlaces) {
        var query by rememberSaveable { mutableStateOf("") }
        var results by remember { mutableStateOf(emptyList<WeatherPlace>()) }
        var message by remember { mutableStateOf("") }
        var searching by remember { mutableStateOf(false) }
        val searchScope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { showPlaces = false },
            title = { Text("Khu vực thời tiết") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (DeviceLocation.hasPermission(context)) fetchCurrentLocation()
                            else locationPermission.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        },
                        enabled = !locating,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.MyLocation, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (locating) "Đang lấy vị trí..." else "Dùng vị trí hiện tại", fontSize = 13.sp)
                    }
                    if (locationMessage.isNotBlank()) {
                        Text(locationMessage, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(100) }, singleLine = true,
                        label = { Text("Tỉnh hoặc thành phố") }, modifier = Modifier.fillMaxWidth()
                    )
                    if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (message.isNotBlank()) Text(message, fontSize = 12.sp)
                    Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
                        results.forEach { result ->
                            Row(Modifier.fillMaxWidth().clickable { usePlace(result) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Place, null, Modifier.size(17.dp), tint = colors.accent)
                                Text(result.name, Modifier.padding(start = 7.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = query.trim().length >= 3 && !searching, onClick = {
                    searchScope.launch {
                        searching = true
                        message = ""
                        results = emptyList()
                        try {
                            results = OpenMeteoWeather.search(query)
                            if (results.isEmpty()) message = "Không tìm thấy khu vực."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            message = "Không tìm được khu vực. Vui lòng thử lại."
                        } finally {
                            searching = false
                        }
                    }
                }) { Text("Tìm") }
            },
            dismissButton = {
                if (place == null) TextButton(onClick = { showPlaces = false }) { Text("Đóng") }
                else TextButton(onClick = {
                    prefs.edit().remove(placeKey).remove(weatherKey).apply()
                    place = null
                    weather = null
                    loading = false
                    error = false
                    showPlaces = false
                }) { Text("Bỏ chọn khu vực") }
            }
        )
    }
}
