package com.stefrun64.valisemeteo

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val SkyTopColor = Color(0xFF93C5FD)
private val SkyBottomColor = Color(0xFFDBEAFE)
private val BannerDarkColor = Color(0xFF1E293B)
private val PrimaryBlueColor = Color(0xFF0284C7)
private val SoftCardColor = Color(0xFFF8FAFC)
private val AccentMintColor = Color(0xFFECFDF5)
private val DarkDialogBg = Color(0xFF2B2D30)

private val AIRPORT_CHOICES = listOf(
    "Paris CDG",
    "Paris Orly",
    "Nice Côte d'Azur",
    "Lyon-Saint-Exupéry",
    "Marseille Provence",
    "Bordeaux-Mérignac",
    "Toulouse-Blagnac",
    "Genève",
    "Bruxelles"
)

private val STATION_CHOICES = listOf(
    "Paris Gare de Lyon",
    "Paris Montparnasse",
    "Paris Gare du Nord",
    "Paris Gare de l'Est",
    "Lyon Part-Dieu",
    "Marseille Saint-Charles",
    "Nice-Ville",
    "Chambéry - Challes-les-Eaux",
    "Lausanne"
)

enum class TripSetting(val label: String, val emoji: String) {
    MER("Mer / Plage", "🏖️"),
    MONTAGNE("Montagne / Ski", "⛷️"),
    VILLE("Ville / Urbain", "🏙️"),
    CAMPAGNE("Campagne / Nature", "🌿"),
    RANDONNEE("Randonnée / Trek", "🥾"),
    ROADTRIP("Road-trip / Van", "🚐");

    val display: String get() = "$label $emoji"
}

enum class TransportMode(val label: String, val emoji: String) {
    AVION("Avion", "✈️"),
    TRAIN("Train", "🚆"),
    VOITURE("Voiture", "🚗");

    val display: String get() = "$label $emoji"
}

data class PackingItem(
    val name: String,
    val weightKg: Double,
    val checked: Boolean = false
)

data class DailyForecast(
    val date: String,
    val tMin: Int,
    val tMax: Int
)

data class WeatherResult(
    val cityName: String,
    val days: List<DailyForecast>,
    val fromApi: Boolean,
    val note: String? = null
)

data class GeoPoint(
    val name: String,
    val country: String,
    val countryCode: String,
    val population: Int,
    val lat: Double,
    val lon: Double
)

data class RoadSummary(
    val depName: String,
    val arrName: String,
    val distanceKm: Int,
    val durationHours: Double,
    val isEstimated: Boolean,
    val fuelCostEur: Double,
    val tollCostEur: Double,
    val breakCount: Int,
    val arrivalTimeFormatted: String?
)

data class SavedTripPlan(
    val id: String,
    val title: String,
    val destination: String,
    val departureCity: String,
    val departureDate: String,
    val returnDate: String,
    val departureTime: String,
    val transportNumber: String,
    val terminalOrPlatform: String,
    val daysText: String,
    val maxWeightKgText: String,
    val setting: TripSetting,
    val transport: TransportMode,
    val items: List<PackingItem>
)

data class ActiveAppState(
    val destination: String,
    val departureCity: String,
    val departureDate: String,
    val returnDate: String,
    val departureTime: String,
    val transportNumber: String,
    val terminalOrPlatform: String,
    val daysText: String,
    val maxWeightKgText: String,
    val setting: TripSetting,
    val transport: TransportMode,
    val headerInfo: String,
    val items: List<PackingItem>,
    val savedTrips: List<SavedTripPlan>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ValiseMeteoScreen()
                }
            }
        }
    }
}

private const val PREFS_NAME = "valise_meteo_prefs_v2"
private const val KEY_STATE_JSON = "active_state_json"

private fun itemsToJsonArray(items: List<PackingItem>): JSONArray {
    val arr = JSONArray()
    items.forEach { item ->
        arr.put(
            JSONObject().apply {
                put("name", item.name)
                put("weightKg", item.weightKg)
                put("checked", item.checked)
            }
        )
    }
    return arr
}

private fun jsonArrayToItems(arr: JSONArray?): List<PackingItem> {
    if (arr == null) return emptyList()
    val list = mutableListOf<PackingItem>()
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val name = obj.optString("name", "")
        if (name.isNotBlank()) {
            list.add(
                PackingItem(
                    name = name,
                    weightKg = obj.optDouble("weightKg", 0.2),
                    checked = obj.optBoolean("checked", false)
                )
            )
        }
    }
    return list
}

private fun saveActiveState(context: Context, state: ActiveAppState) {
    val tripsArr = JSONArray()
    state.savedTrips.forEach { trip ->
        tripsArr.put(
            JSONObject().apply {
                put("id", trip.id)
                put("title", trip.title)
                put("destination", trip.destination)
                put("departureCity", trip.departureCity)
                put("departureDate", trip.departureDate)
                put("returnDate", trip.returnDate)
                put("departureTime", trip.departureTime)
                put("transportNumber", trip.transportNumber)
                put("terminalOrPlatform", trip.terminalOrPlatform)
                put("daysText", trip.daysText)
                put("maxWeightKgText", trip.maxWeightKgText)
                put("setting", trip.setting.name)
                put("transport", trip.transport.name)
                put("items", itemsToJsonArray(trip.items))
            }
        )
    }

    val root = JSONObject().apply {
        put("destination", state.destination)
        put("departureCity", state.departureCity)
        put("departureDate", state.departureDate)
        put("returnDate", state.returnDate)
        put("departureTime", state.departureTime)
        put("transportNumber", state.transportNumber)
        put("terminalOrPlatform", state.terminalOrPlatform)
        put("daysText", state.daysText)
        put("maxWeightKgText", state.maxWeightKgText)
        put("setting", state.setting.name)
        put("transport", state.transport.name)
        put("headerInfo", state.headerInfo)
        put("items", itemsToJsonArray(state.items))
        put("savedTrips", tripsArr)
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_STATE_JSON, root.toString())
        .apply()
}

private fun loadActiveState(context: Context): ActiveAppState? {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_STATE_JSON, null) ?: return null
    return try {
        val root = JSONObject(raw)
        val dest = root.optString("destination", "Nice")
        val depCity = root.optString("departureCity", "Saint-Maurice")
        val depDate = root.optString("departureDate", "")
        val retDate = root.optString("returnDate", "")
        val depTime = root.optString("departureTime", "")
        val trNum = root.optString("transportNumber", "")
        val termPlat = root.optString("terminalOrPlatform", "")
        val days = root.optString("daysText", "5")
        val maxW = root.optString("maxWeightKgText", "")
        val setting = runCatching {
            TripSetting.valueOf(root.optString("setting", TripSetting.MER.name))
        }.getOrDefault(TripSetting.MER)
        val transport = runCatching {
            TransportMode.valueOf(root.optString("transport", TransportMode.VOITURE.name))
        }.getOrDefault(TransportMode.VOITURE)
        val header = root.optString("headerInfo", "$days jour(s) à $dest • ${setting.display} • ${transport.display}")
        val items = jsonArrayToItems(root.optJSONArray("items"))

        val trips = mutableListOf<SavedTripPlan>()
        val tripsArr = root.optJSONArray("savedTrips")
        if (tripsArr != null) {
            for (i in 0 until tripsArr.length()) {
                val t = tripsArr.optJSONObject(i) ?: continue
                trips.add(
                    SavedTripPlan(
                        id = t.optString("id", UUID.randomUUID().toString()),
                        title = t.optString("title", "Voyage"),
                        destination = t.optString("destination", "Nice"),
                        departureCity = t.optString("departureCity", ""),
                        departureDate = t.optString("departureDate", ""),
                        returnDate = t.optString("returnDate", ""),
                        departureTime = t.optString("departureTime", ""),
                        transportNumber = t.optString("transportNumber", ""),
                        terminalOrPlatform = t.optString("terminalOrPlatform", ""),
                        daysText = t.optString("daysText", "5"),
                        maxWeightKgText = t.optString("maxWeightKgText", ""),
                        setting = runCatching {
                            TripSetting.valueOf(t.optString("setting", TripSetting.MER.name))
                        }.getOrDefault(TripSetting.MER),
                        transport = runCatching {
                            TransportMode.valueOf(t.optString("transport", TransportMode.VOITURE.name))
                        }.getOrDefault(TransportMode.VOITURE),
                        items = jsonArrayToItems(t.optJSONArray("items"))
                    )
                )
            }
        }

        if (items.isEmpty()) null else ActiveAppState(
            destination = dest,
            departureCity = depCity,
            departureDate = depDate,
            returnDate = retDate,
            departureTime = depTime,
            transportNumber = trNum,
            terminalOrPlatform = termPlat,
            daysText = days,
            maxWeightKgText = maxW,
            setting = setting,
            transport = transport,
            headerInfo = header,
            items = items,
            savedTrips = trips
        )
    } catch (_: Exception) {
        null
    }
}

private fun openDatePicker(
    context: Context,
    currentValue: String,
    onDateSelected: (String) -> Unit
) {
    val cal = Calendar.getInstance()
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
    runCatching {
        if (currentValue.isNotBlank()) {
            sdf.parse(currentValue.trim())?.let { cal.time = it }
        }
    }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val chosen = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
            }
            onDateSelected(sdf.format(chosen.time))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

private fun openTimePicker(
    context: Context,
    currentValue: String,
    onTimeSelected: (String) -> Unit
) {
    val cal = Calendar.getInstance()
    val parts = currentValue.trim().replace("h", ":").split(":")
    val initHour = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 } ?: cal.get(Calendar.HOUR_OF_DAY)
    val initMin = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 } ?: cal.get(Calendar.MINUTE)

    TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            onTimeSelected(String.format(Locale.FRANCE, "%02d:%02d", hourOfDay, minute))
        },
        initHour,
        initMin,
        true
    ).show()
}

private fun computeDaysBetween(startStr: String, endStr: String): Int? {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE)
    return try {
        val d1 = sdf.parse(startStr.trim()) ?: return null
        val d2 = sdf.parse(endStr.trim()) ?: return null
        val diffMs = d2.time - d1.time
        val diffDays = TimeUnit.MILLISECONDS.toDays(diffMs).toInt() + 1
        diffDays.coerceAtLeast(1)
    } catch (_: Exception) {
        null
    }
}

private fun detectSetting(destination: String): TripSetting? {
    val q = destination.lowercase(Locale.FRANCE)
    return when {
        listOf("gr20", "tmb", "trek", "rando", "randonnée", "bivouac", "compostelle").any { q.contains(it) } -> TripSetting.RANDONNEE
        listOf("nice", "cannes", "marseille", "plage", "mer", "corse", "majorque").any { q.contains(it) } -> TripSetting.MER
        listOf("chamonix", "alpes", "pyrénées", "pyrenees", "montagne", "ski", "annecy", "bauges").any { q.contains(it) } -> TripSetting.MONTAGNE
        listOf("van", "road-trip", "roadtrip", "camping-car").any { q.contains(it) } -> TripSetting.ROADTRIP
        listOf("campagne", "forêt", "foret", "lac", "nature").any { q.contains(it) } -> TripSetting.CAMPAGNE
        listOf("paris", "lyon", "londres", "rome", "berlin", "madrid").any { q.contains(it) } -> TripSetting.VILLE
        else -> null
    }
}

private fun estimateItemWeightKg(name: String): Double {
    val q = name.lowercase(Locale.FRANCE)
    return when {
        listOf("tente", "duvet", "sac de couchage").any { q.contains(it) } -> 1.20
        listOf("chaussure", "rando", "basket", "sandale", "tong").any { q.contains(it) } -> 0.70
        listOf("veste", "gore-tex", "polaire", "doudoune", "manteau", "pull").any { q.contains(it) } -> 0.45
        listOf("serviette", "trousse", "toilette", "solaire", "popote", "réchaud", "rechaud").any { q.contains(it) } -> 0.30
        listOf("chargeur", "batterie", "téléphone", "telephone", "gourde", "poche à eau", "frontale").any { q.contains(it) } -> 0.25
        listOf("maillot", "t-shirt", "tee-shirt", "haut", "short", "pantalon").any { q.contains(it) } -> 0.20
        listOf("chaussette", "sous-vêtement", "sous-vetement", "lunette", "casquette", "buff").any { q.contains(it) } -> 0.08
        listOf("identité", "identite", "papier", "paiement", "carte").any { q.contains(it) } -> 0.10
        else -> 0.20
    }
}

private fun formatGramsOrKg(weightKg: Double): String {
    val grams = (weightKg * 1000).roundToInt()
    return if (grams >= 1000) {
        String.format(Locale.FRANCE, "%.1f kg", weightKg)
    } else {
        "$grams g"
    }
}

private fun formatDurationHours(hours: Double): String {
    if (!hours.isFinite() || hours < 0.0) return "—"
    var h = hours.toInt()
    var m = ((hours - h) * 60).roundToInt()
    if (m >= 60) {
        h += 1
        m -= 60
    }
    return if (h > 0) "${h}h ${String.format(Locale.FRANCE, "%02d", m)}min" else "${m}min"
}

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
        sin(dLon / 2) * sin(dLon / 2)
    return r * 2 * atan2(sqrt(a), sqrt(1 - a))
}

private fun computeArrivalTime(depTimeStr: String, durationHours: Double): String? {
    val parts = depTimeStr.trim().replace("h", ":").split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59 || !durationHours.isFinite()) return null
    val totalMinutes = (h * 60 + m + (durationHours * 60).roundToInt()) % (24 * 60)
    val normalized = if (totalMinutes < 0) totalMinutes + 24 * 60 else totalMinutes
    val arrH = normalized / 60
    val arrM = normalized % 60
    return String.format(Locale.FRANCE, "%02dh%02d", arrH, arrM)
}

private fun buildDefaultItems(days: Int, setting: TripSetting): List<PackingItem> {
    val d = days.coerceAtLeast(1)
    val underwearCount = d + 1
    val socksCount = d
    val topsCount = (d * 0.8).toInt().coerceAtLeast(1)

    val base = mutableListOf(
        PackingItem("Pièce d'identité & moyens de paiement", 0.10),
        PackingItem("Téléphone + chargeur / batterie externe", 0.35),
        PackingItem("Sous-vêtements x$underwearCount", underwearCount * 0.05),
        PackingItem("Chaussettes x$socksCount", socksCount * 0.04),
        PackingItem("T-shirts / hauts x$topsCount", topsCount * 0.15),
        PackingItem("Trousse de toilette de base", 0.30)
    )

    when (setting) {
        TripSetting.RANDONNEE -> {
            base += listOf(
                PackingItem("Chaussures de marche / rando", 0.80),
                PackingItem("Veste imperméable / coupe-vent", 0.40),
                PackingItem("Gourde / poche à eau", 0.20),
                PackingItem("Lampe frontale + trousse de secours", 0.35)
            )
        }
        TripSetting.MER -> {
            base += listOf(
                PackingItem("Maillot de bain & serviette", 0.45),
                PackingItem("Sandales / tongs", 0.30),
                PackingItem("Crème solaire & lunettes de soleil", 0.30)
            )
        }
        TripSetting.MONTAGNE -> {
            base += listOf(
                PackingItem("Polaire / couche chaude", 0.45),
                PackingItem("Veste imperméable / respirante", 0.45),
                PackingItem("Chaussures adaptées au terrain", 0.80)
            )
        }
        TripSetting.CAMPAGNE -> {
            base += listOf(
                PackingItem("Chaussures confortables tout-terrain", 0.70),
                PackingItem("Coupe-vent léger & anti-moustiques", 0.35),
                PackingItem("Gourde & petit sac à dos", 0.35)
            )
        }
        TripSetting.ROADTRIP -> {
            base += listOf(
                PackingItem("Sac souple / organisateurs de coffre", 0.60),
                PackingItem("Lampe frontale & batterie 12V/USB", 0.35),
                PackingItem("Veste polyvalente + chaussures de marche", 0.80)
            )
        }
        TripSetting.VILLE -> {
            base += listOf(
                PackingItem("Chaussures de marche confortables", 0.70),
                PackingItem("Veste légère ou imperméable", 0.40),
                PackingItem("Petit sac à la journée", 0.35)
            )
        }
    }
    return base
}

private fun httpGetJson(urlStr: String): JSONObject {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 8000
    }
    return try {
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(body)
    } finally {
        conn.disconnect()
    }
}

private suspend fun geocodeCity(city: String): GeoPoint? = withContext(Dispatchers.IO) {
    val clean = city.trim()
    if (clean.isBlank()) return@withContext null
    try {
        val encoded = Uri.encode(clean)
        val geoJson = httpGetJson(
            "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=10&language=fr&format=json"
        )
        val results = geoJson.optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null

        val candidates = mutableListOf<GeoPoint>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            candidates.add(
                GeoPoint(
                    name = obj.optString("name", clean),
                    country = obj.optString("country", ""),
                    countryCode = obj.optString("country_code", ""),
                    population = obj.optInt("population", 0),
                    lat = obj.getDouble("latitude"),
                    lon = obj.getDouble("longitude")
                )
            )
        }
        if (candidates.isEmpty()) return@withContext null

        // Priorité : France + nom exact + plus grande population
        candidates.maxByOrNull { c ->
            var score = c.population.toLong()
            if (c.countryCode.equals("FR", ignoreCase = true)) score += 50_000_000L
            if (c.name.equals(clean, ignoreCase = true)) score += 10_000_000L
            score
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun resolveCurrentCityLabel(context: Context): String = withContext(Dispatchers.IO) {
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return@withContext "Saint-Maurice"

    try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val providers = lm?.getProviders(true).orEmpty()
        var bestLat: Double? = null
        var bestLon: Double? = null
        for (p in providers) {
            val loc = lm?.getLastKnownLocation(p)
            if (loc != null) {
                bestLat = loc.latitude
                bestLon = loc.longitude
                break
            }
        }
        if (bestLat != null && bestLon != null) {
            val revJson = httpGetJson(
                "https://geocoding-api.open-meteo.com/v1/reverse?latitude=$bestLat&longitude=$bestLon&count=1&language=fr&format=json"
            )
            val res = revJson.optJSONArray("results")
            if (res != null && res.length() > 0) {
                val city = res.getJSONObject(0).optString("name", "")
                if (city.isNotBlank()) return@withContext city
            }
        }
    } catch (_: Exception) {
        // Repli sur ville par défaut
    }
    "Saint-Maurice"
}

private suspend fun computeRoadSummary(
    depCity: String,
    arrCity: String,
    depTime: String
): RoadSummary? = withContext(Dispatchers.IO) {
    val cleanDep = depCity.trim()
    val cleanArr = arrCity.trim()
    if (cleanDep.isBlank() || cleanArr.isBlank() || cleanArr == "Destination") return@withContext null

    val depPoint = geocodeCity(cleanDep)
    val arrPoint = geocodeCity(cleanArr)

    var distKm = if (depPoint != null && arrPoint != null) {
        haversineKm(depPoint.lat, depPoint.lon, arrPoint.lat, arrPoint.lon) * 1.25
    } else {
        250.0
    }
    var durationH = distKm / 95.0
    var estimated = true

    if (depPoint != null && arrPoint != null) {
        try {
            val osrmUrl =
                "https://router.project-osrm.org/route/v1/driving/${depPoint.lon},${depPoint.lat};${arrPoint.lon},${arrPoint.lat}?overview=false"
            val routeJson = httpGetJson(osrmUrl)
            val routes = routeJson.optJSONArray("routes")
            if (routes != null && routes.length() > 0) {
                val r = routes.getJSONObject(0)
                val distMeters = r.optDouble("distance", 0.0)
                val durSec = r.optDouble("duration", 0.0)
                if (distMeters > 0.0 && durSec > 0.0) {
                    distKm = distMeters / 1000.0
                    durationH = durSec / 3600.0
                    estimated = false
                }
            }
        } catch (_: Exception) {
            // Repli sur estimation routière
        }
    }

    val roundedKm = max(1, distKm.roundToInt())
    val fuelEur = roundedKm * 0.075 * 1.85
    val isDepFr = depPoint == null || depPoint.countryCode.equals("FR", ignoreCase = true) ||
        depPoint.country.contains("France", ignoreCase = true)
    val isArrFr = arrPoint == null || arrPoint.countryCode.equals("FR", ignoreCase = true) ||
        arrPoint.country.contains("France", ignoreCase = true)
    val tollEur = if (isDepFr && isArrFr && roundedKm > 40) roundedKm * 0.095 else 0.0
    val breaks = max(0, (durationH / 2.0).toInt())
    val arrival = computeArrivalTime(depTime, durationH)

    RoadSummary(
        depName = depPoint?.name ?: cleanDep,
        arrName = arrPoint?.name ?: cleanArr,
        distanceKm = roundedKm,
        durationHours = durationH,
        isEstimated = estimated,
        fuelCostEur = fuelEur,
        tollCostEur = tollEur,
        breakCount = breaks,
        arrivalTimeFormatted = arrival
    )
}

private fun fallbackForecast(city: String, days: Int, reason: String): WeatherResult {
    val count = days.coerceIn(1, 7)
    val baseMax = when (detectSetting(city)) {
        TripSetting.MONTAGNE, TripSetting.RANDONNEE -> 14
        TripSetting.MER -> 20
        else -> 16
    }
    val list = (0 until count).map { idx ->
        val max = baseMax + (idx % 2)
        val min = max - 7
        DailyForecast(date = "Jour ${idx + 1}", tMin = min, tMax = max)
    }
    return WeatherResult(
        cityName = city.ifBlank { "Destination" },
        days = list,
        fromApi = false,
        note = "Estimation locale ($reason)"
    )
}

private suspend fun fetchOpenMeteo(city: String, days: Int): WeatherResult = withContext(Dispatchers.IO) {
    val cleanCity = city.trim()
    if (cleanCity.isBlank()) {
        return@withContext fallbackForecast("Destination", days, "destination non renseignée")
    }
    try {
        val point = geocodeCity(cleanCity) ?: return@withContext fallbackForecast(cleanCity, days, "lieu non trouvé")
        val forecastJson = httpGetJson(
            "https://api.open-meteo.com/v1/forecast?latitude=${point.lat}&longitude=${point.lon}&daily=temperature_2m_max,temperature_2m_min&timezone=auto"
        )
        val daily = forecastJson.optJSONObject("daily")
        val times = daily?.optJSONArray("time")
        val maxArr = daily?.optJSONArray("temperature_2m_max")
        val minArr = daily?.optJSONArray("temperature_2m_min")

        if (times == null || maxArr == null || minArr == null || times.length() == 0) {
            return@withContext fallbackForecast(point.name, days, "données vides")
        }

        val limit = minOf(days.coerceIn(1, 7), times.length())
        val forecasts = (0 until limit).map { i ->
            DailyForecast(
                date = times.optString(i, "J${i + 1}"),
                tMin = minArr.optDouble(i, 10.0).roundToInt(),
                tMax = maxArr.optDouble(i, 18.0).roundToInt()
            )
        }

        WeatherResult(
            cityName = point.name,
            days = forecasts,
            fromApi = true,
            note = null
        )
    } catch (_: Exception) {
        fallbackForecast(cleanCity, days, "hors-ligne ou réseau indisponible")
    }
}

private fun buildShareText(
    headerInfo: String,
    departureDate: String,
    returnDate: String,
    transportDetails: String,
    totalWeightKg: Double,
    remainingWeightKg: Double,
    weather: WeatherResult?,
    items: List<PackingItem>
): String {
    val sb = StringBuilder()
    sb.appendLine("Valise & Météo — $headerInfo")
    if (departureDate.isNotBlank() || returnDate.isNotBlank()) {
        sb.appendLine("Dates : ${departureDate.ifBlank { "?" }} -> ${returnDate.ifBlank { "?" }}")
    }
    if (transportDetails.isNotBlank()) {
        sb.appendLine(transportDetails)
    }
    sb.appendLine("Poids total : ${String.format(Locale.FRANCE, "%.2f", totalWeightKg)} kg (reste : ${String.format(Locale.FRANCE, "%.2f", remainingWeightKg)} kg)")
    if (weather != null && weather.days.isNotEmpty()) {
        sb.appendLine("Météo (${weather.cityName}) :")
        weather.days.forEach { d ->
            sb.appendLine("• ${d.date} : ${d.tMin}° / ${d.tMax}°")
        }
    }
    sb.appendLine("Check-list :")
    items.forEach { item ->
        val mark = if (item.checked) "[x]" else "[ ]"
        sb.appendLine("$mark ${item.name} (${formatGramsOrKg(item.weightKg)})")
    }
    return sb.toString().trim()
}

@Composable
private fun PickerField(
    value: String,
    label: String,
    placeholderText: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(modifier = modifier.clickable(onClick = onClick)) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = false,
            label = { Text(label) },
            placeholder = { Text(placeholderText) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValiseMeteoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { loadActiveState(context) }

    var destination by remember { mutableStateOf(saved?.destination ?: "Nice") }
    var departureCity by remember { mutableStateOf(saved?.departureCity ?: "Saint-Maurice") }
    var departureDate by remember { mutableStateOf(saved?.departureDate ?: "") }
    var returnDate by remember { mutableStateOf(saved?.returnDate ?: "") }
    var departureTime by remember { mutableStateOf(saved?.departureTime ?: "") }
    var transportNumber by remember { mutableStateOf(saved?.transportNumber ?: "") }
    var terminalOrPlatform by remember { mutableStateOf(saved?.terminalOrPlatform ?: "") }
    var daysText by remember { mutableStateOf(saved?.daysText ?: "5") }
    var maxWeightKgText by remember { mutableStateOf(saved?.maxWeightKgText ?: "") }
    var setting by remember { mutableStateOf(saved?.setting ?: TripSetting.MER) }
    var transport by remember { mutableStateOf(saved?.transport ?: TransportMode.VOITURE) }
    var newItemName by remember { mutableStateOf("") }
    var newItemWeightKgText by remember { mutableStateOf("") }
    var headerInfo by remember {
        mutableStateOf(saved?.headerInfo ?: "5 jour(s) à Nice • ${TripSetting.MER.display} • ${TransportMode.VOITURE.display}")
    }
    var weather by remember { mutableStateOf<WeatherResult?>(null) }
    var roadSummary by remember { mutableStateOf<RoadSummary?>(null) }
    var isLoadingWeather by remember { mutableStateOf(false) }

    var showSettingDialog by remember { mutableStateOf(false) }
    var showHubDialog by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingWeightText by remember { mutableStateOf("") }

    val items = remember {
        mutableStateListOf<PackingItem>().apply {
            addAll(saved?.items ?: buildDefaultItems(5, TripSetting.MER))
        }
    }

    val savedTrips = remember {
        mutableStateListOf<SavedTripPlan>().apply {
            if (saved != null) addAll(saved.savedTrips)
        }
    }

    val checkedCount = items.count { it.checked }
    val totalWeightKg = items.sumOf { it.weightKg }
    val remainingWeightKg = items.filterNot { it.checked }.sumOf { it.weightKg }
    val parsedLimitKg = maxWeightKgText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 }

    fun syncHeader(newSetting: TripSetting = setting, newTransport: TransportMode = transport) {
        val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val destLabel = destination.trim().ifBlank { "Destination" }
        headerInfo = "$d jour(s) à $destLabel • ${newSetting.display} • ${newTransport.display}"
    }

    fun applyAutoDaysIfPossible(newDep: String, newRet: String) {
        computeDaysBetween(newDep, newRet)?.let { diff ->
            daysText = diff.toString()
            syncHeader()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        scope.launch {
            departureCity = resolveCurrentCityLabel(context)
        }
    }

    fun requestCurrentPosition() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            scope.launch {
                departureCity = resolveCurrentCityLabel(context)
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        if (saved == null || departureCity.isBlank()) {
            val resolved = resolveCurrentCityLabel(context)
            if (resolved.isNotBlank()) departureCity = resolved
        }
    }

    LaunchedEffect(
        destination, departureCity, departureDate, returnDate, departureTime,
        transportNumber, terminalOrPlatform, daysText, maxWeightKgText,
        setting, transport, headerInfo, items.toList(), savedTrips.toList()
    ) {
        saveActiveState(
            context = context,
            state = ActiveAppState(
                destination = destination,
                departureCity = departureCity,
                departureDate = departureDate,
                returnDate = returnDate,
                departureTime = departureTime,
                transportNumber = transportNumber,
                terminalOrPlatform = terminalOrPlatform,
                daysText = daysText,
                maxWeightKgText = maxWeightKgText,
                setting = setting,
                transport = transport,
                headerInfo = headerInfo,
                items = items.toList(),
                savedTrips = savedTrips.toList()
            )
        )
    }

    if (showSettingDialog) {
        AlertDialog(
            onDismissRequest = { showSettingDialog = false },
            containerColor = DarkDialogBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text("Cadre du séjour") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TripSetting.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    setting = option
                                    syncHeader(newSetting = option)
                                    showSettingDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option.display,
                                color = Color.White,
                                fontSize = 18.sp
                            )
                            RadioButton(
                                selected = setting == option,
                                onClick = {
                                    setting = option
                                    syncHeader(newSetting = option)
                                    showSettingDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = SkyTopColor,
                                    unselectedColor = Color.LightGray
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingDialog = false }) {
                    Text("Fermer", color = SkyTopColor)
                }
            }
        )
    }

    if (showHubDialog) {
        val choices = if (transport == TransportMode.AVION) AIRPORT_CHOICES else STATION_CHOICES
        val dialogTitle = if (transport == TransportMode.AVION) "Choisir un aéroport" else "Choisir une gare"
        AlertDialog(
            onDismissRequest = { showHubDialog = false },
            containerColor = DarkDialogBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text(dialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    choices.forEach { hubName ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    departureCity = hubName
                                    showHubDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = hubName,
                                color = Color.White,
                                fontSize = 16.sp
                            )
                            RadioButton(
                                selected = departureCity.equals(hubName, ignoreCase = true),
                                onClick = {
                                    departureCity = hubName
                                    showHubDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = SkyTopColor,
                                    unselectedColor = Color.LightGray
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHubDialog = false }) {
                    Text("Fermer", color = SkyTopColor)
                }
            }
        )
    }

    editingIndex?.let { idx ->
        if (idx in items.indices) {
            AlertDialog(
                onDismissRequest = { editingIndex = null },
                title = { Text("Modifier le poids") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = items[idx].name, style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = editingWeightText,
                            onValueChange = { editingWeightText = it },
                            label = { Text("Poids en kg (ex. 0.45)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val parsed = editingWeightText.replace(",", ".").toDoubleOrNull()
                            if (parsed != null && parsed >= 0.0) {
                                items[idx] = items[idx].copy(weightKg = parsed)
                            }
                            editingIndex = null
                        }
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingIndex = null }) {
                        Text("Annuler")
                    }
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SkyTopColor, SkyBottomColor)))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = BannerDarkColor
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "🥾✈️🚆🚗 Modes Randonnée – Avion – Train – Voiture\nValise & Météo",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Sélecteurs de date & heure, listes aéroports/gares, position actuelle voiture, météo et voyages mémorisés.",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp
                            )
                        }
                    }

                    OutlinedTextField(
                        value = destination,
                        onValueChange = { updated ->
                            destination = updated
                            detectSetting(updated)?.let { setting = it }
                            syncHeader()
                        },
                        label = { Text("VILLE OU AÉROPORT DE DESTINATION") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedButton(
                        onClick = { showSettingDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("CADRE : ${setting.display}", color = BannerDarkColor)
                            Text("Changer ▼", color = PrimaryBlueColor, fontSize = 12.sp)
                        }
                    }

                    Text(
                        text = "MODE DE TRANSPORT",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF475569),
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TransportMode.entries.forEach { mode ->
                            FilterChip(
                                selected = transport == mode,
                                onClick = {
                                    if (transport != mode) {
                                        transport = mode
                                        roadSummary = null
                                        if (mode == TransportMode.VOITURE && departureCity.isBlank()) {
                                            requestCurrentPosition()
                                        }
                                        syncHeader(newTransport = mode)
                                    }
                                },
                                label = { Text(mode.display) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlueColor,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    when (transport) {
                        TransportMode.AVION -> {
                            OutlinedButton(
                                onClick = { showHubDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("✈️ Liste aéroports", color = BannerDarkColor, fontSize = 13.sp)
                                    Text("Choisir ▼", color = PrimaryBlueColor, fontSize = 12.sp)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = departureCity,
                                    onValueChange = { departureCity = it },
                                    label = { Text("Aéroport de départ") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                PickerField(
                                    value = departureTime,
                                    label = "Décollage",
                                    placeholderText = "Choisir",
                                    modifier = Modifier.width(132.dp),
                                    onClick = {
                                        openTimePicker(context, departureTime) { departureTime = it }
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = transportNumber,
                                    onValueChange = { transportNumber = it.uppercase(Locale.FRANCE) },
                                    label = { Text("N° de vol (ex. AF7702)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = terminalOrPlatform,
                                    onValueChange = { terminalOrPlatform = it },
                                    label = { Text("Terminal / Porte") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                        }

                        TransportMode.TRAIN -> {
                            OutlinedButton(
                                onClick = { showHubDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🚆 Liste gares", color = BannerDarkColor, fontSize = 13.sp)
                                    Text("Choisir ▼", color = PrimaryBlueColor, fontSize = 12.sp)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = departureCity,
                                    onValueChange = { departureCity = it },
                                    label = { Text("Gare de départ") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                PickerField(
                                    value = departureTime,
                                    label = "Départ",
                                    placeholderText = "Choisir",
                                    modifier = Modifier.width(132.dp),
                                    onClick = {
                                        openTimePicker(context, departureTime) { departureTime = it }
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = transportNumber,
                                    onValueChange = { transportNumber = it.uppercase(Locale.FRANCE) },
                                    label = { Text("N° de train (ex. 6173)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = terminalOrPlatform,
                                    onValueChange = { terminalOrPlatform = it },
                                    label = { Text("Quai / Voiture") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                        }

                        TransportMode.VOITURE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = departureCity,
                                    onValueChange = { departureCity = it },
                                    label = { Text("Ville de départ (position act.)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = { requestCurrentPosition() },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("📍 Position act.", fontSize = 12.sp)
                                }
                            }
                            PickerField(
                                value = departureTime,
                                label = "Heure de départ",
                                placeholderText = "Toucher pour choisir l'heure",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    openTimePicker(context, departureTime) { departureTime = it }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PickerField(
                            value = departureDate,
                            label = "Date départ",
                            placeholderText = "JJ/MM/AAAA",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                openDatePicker(context, departureDate) { selected ->
                                    departureDate = selected
                                    applyAutoDaysIfPossible(selected, returnDate)
                                }
                            }
                        )
                        PickerField(
                            value = returnDate,
                            label = "Date retour",
                            placeholderText = "JJ/MM/AAAA",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                openDatePicker(context, returnDate) { selected ->
                                    returnDate = selected
                                    applyAutoDaysIfPossible(departureDate, selected)
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = {
                                daysText = it.filter { ch -> ch.isDigit() }
                                syncHeader()
                            },
                            label = { Text("Nombre de jours") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        if (transport == TransportMode.AVION) {
                            OutlinedTextField(
                                value = maxWeightKgText,
                                onValueChange = { maxWeightKgText = it },
                                label = { Text("Poids max soute (kg)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        } else {
                            OutlinedTextField(
                                value = maxWeightKgText,
                                onValueChange = { maxWeightKgText = it },
                                label = { Text("Limite sac (kg, opt.)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            daysText = d.toString()
                            syncHeader()
                            items.clear()
                            items.addAll(buildDefaultItems(d, setting))

                            isLoadingWeather = true
                            scope.launch {
                                val effectiveDep = if (transport == TransportMode.VOITURE && departureCity.isBlank()) {
                                    resolveCurrentCityLabel(context).also { departureCity = it }
                                } else {
                                    departureCity
                                }
                                val wRes = fetchOpenMeteo(destination, d)
                                weather = wRes
                                roadSummary = if (transport == TransportMode.VOITURE || transport == TransportMode.TRAIN) {
                                    computeRoadSummary(effectiveDep, wRes.cityName, departureTime)
                                } else {
                                    null
                                }
                                isLoadingWeather = false
                            }
                        },
                        enabled = !isLoadingWeather,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlueColor)
                    ) {
                        Text(
                            text = if (isLoadingWeather) "Calcul & météo en cours..." else "Générer ma check-list & météo",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val destLabel = destination.trim().ifBlank { "Destination" }
                                val datePart = departureDate.trim().takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                val numPart = transportNumber.trim().takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                val planTitle = "${transport.emoji} $destLabel$datePart$numPart"
                                savedTrips.add(
                                    0,
                                    SavedTripPlan(
                                        id = UUID.randomUUID().toString(),
                                        title = planTitle,
                                        destination = destination,
                                        departureCity = departureCity,
                                        departureDate = departureDate,
                                        returnDate = returnDate,
                                        departureTime = departureTime,
                                        transportNumber = transportNumber,
                                        terminalOrPlatform = terminalOrPlatform,
                                        daysText = daysText,
                                        maxWeightKgText = maxWeightKgText,
                                        setting = setting,
                                        transport = transport,
                                        items = items.toList()
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("💾 Garder ce voyage en mémoire", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                items.clear()
                                items.addAll(buildDefaultItems(d, setting))
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Reset liste", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (savedTrips.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📅 Voyages prévus en mémoire (${savedTrips.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = BannerDarkColor
                        )
                        savedTrips.forEachIndexed { tIdx, trip ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = SoftCardColor
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                destination = trip.destination
                                                departureCity = trip.departureCity
                                                departureDate = trip.departureDate
                                                returnDate = trip.returnDate
                                                departureTime = trip.departureTime
                                                transportNumber = trip.transportNumber
                                                terminalOrPlatform = trip.terminalOrPlatform
                                                daysText = trip.daysText
                                                maxWeightKgText = trip.maxWeightKgText
                                                setting = trip.setting
                                                transport = trip.transport
                                                roadSummary = null
                                                headerInfo = "${trip.daysText} jour(s) à ${trip.destination} • ${trip.setting.display} • ${trip.transport.display}"
                                                if (trip.items.isNotEmpty()) {
                                                    items.clear()
                                                    items.addAll(trip.items)
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = trip.title,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            color = PrimaryBlueColor
                                        )
                                        val sub = buildString {
                                            if (trip.departureCity.isNotBlank()) append("Départ : ${trip.departureCity}")
                                            if (trip.departureTime.isNotBlank()) append(" à ${trip.departureTime}")
                                            if (trip.terminalOrPlatform.isNotBlank()) append(" • ${trip.terminalOrPlatform}")
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(text = sub, fontSize = 12.sp, color = Color(0xFF475569))
                                        }
                                        Text(
                                            text = "Toucher pour charger ce voyage",
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            if (tIdx in savedTrips.indices) {
                                                savedTrips.removeAt(tIdx)
                                            }
                                        }
                                    ) {
                                        Text("Suppr.", color = Color(0xFFDC2626), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when (transport) {
                        TransportMode.AVION -> {
                            val vol = transportNumber.trim().ifBlank { "Vol à préciser" }
                            val dep = departureCity.trim().ifBlank { "Aéroport de départ" }
                            val arr = destination.trim().ifBlank { "Destination" }
                            Text(
                                text = "✈️ Vol $vol • $dep -> $arr",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    if (departureDate.isNotBlank()) append("Date : $departureDate • ")
                                    append("Décollage : ${departureTime.ifBlank { "à préciser" }}")
                                    if (terminalOrPlatform.isNotBlank()) append(" • Terminal/Porte : $terminalOrPlatform")
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Porte d'embarquement confirmée sur les écrans (~2h avant le départ).",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569)
                            )
                        }

                        TransportMode.TRAIN -> {
                            val num = transportNumber.trim().takeIf { it.isNotBlank() }?.let { "Train $it" } ?: "Train"
                            val gare = departureCity.trim().ifBlank { "Gare de départ" }
                            val arr = destination.trim().ifBlank { "Destination" }
                            val estDur = roadSummary?.let { " • Durée estimée : ~${formatDurationHours(it.durationHours * 0.7)}" } ?: ""
                            Text(
                                text = "🚆 $num • $gare -> $arr",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    if (departureDate.isNotBlank()) append("Date : $departureDate • ")
                                    append("Départ : ${departureTime.ifBlank { "à préciser" }}")
                                    if (terminalOrPlatform.isNotBlank()) append(" • Quai/Voiture : $terminalOrPlatform")
                                    append(estDur)
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Quai annoncé généralement ~20 min avant — vérifiez les écrans en gare.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569)
                            )
                        }

                        TransportMode.VOITURE -> {
                            val dep = departureCity.trim().ifBlank { "Position actuelle" }
                            val arr = destination.trim().ifBlank { "Destination" }
                            Text(
                                text = "🚗 Trajet voiture • $dep -> $arr",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val r = roadSummary
                            if (r != null) {
                                val modeTag = if (r.isEstimated) "estimé" else "itinéraire"
                                Text(
                                    text = "${r.distanceKm} km ($modeTag) • Temps : ${formatDurationHours(r.durationHours)}" +
                                        (r.arrivalTimeFormatted?.let { " • Arrivée ~ $it" } ?: ""),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Essence estimée : ~${r.fuelCostEur.roundToInt()} € • Péage (France) : ~${r.tollCostEur.roundToInt()} €",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Pauses conseillées : toutes les 2h (${r.breakCount} pause(s) recommandée(s)).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            } else {
                                Text(
                                    text = "Départ : ${departureTime.ifBlank { "à préciser" }} • Appuyez sur « Générer ma check-list & météo » pour distance, essence et pauses.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (setting == TripSetting.RANDONNEE || setting == TripSetting.MONTAGNE) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AccentMintColor)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "🏔️ Conseils Randonnée & Montagne",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text("• Sac conseillé : 8–12 kg max (6–8 kg sans bivouac).", style = MaterialTheme.typography.bodySmall)
                        Text("• Hydratation : 1,5 L mini + points d'eau / filtration.", style = MaterialTheme.typography.bodySmall)
                        Text("• Altitude : ~-6 °C par 1 000 m, départ matinal conseillé.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        weather?.let { w ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (w.fromApi) "🌤️ Météo Open-Meteo — ${w.cityName}" else "🌤️ Météo — ${w.cityName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        w.note?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
                        w.days.forEach { day ->
                            Text(
                                text = "${day.date} : ${day.tMin}°C min / ${day.tMax}°C max",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = headerInfo,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Check-list : $checkedCount/${items.size} cochés • Poids total : ${String.format(Locale.FRANCE, "%.2f", totalWeightKg)} kg • Reste : ${String.format(Locale.FRANCE, "%.2f", remainingWeightKg)} kg",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    parsedLimitKg?.let { limit ->
                        val over = totalWeightKg > limit
                        Text(
                            text = if (over) {
                                "⚠️ Dépasse la limite de ${String.format(Locale.FRANCE, "%.1f", limit)} kg (+${String.format(Locale.FRANCE, "%.2f", totalWeightKg - limit)} kg)"
                            } else {
                                "✅ Dans la limite de ${String.format(Locale.FRANCE, "%.1f", limit)} kg"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (over) Color(0xFFDC2626) else Color(0xFF16A34A)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val transportLine = when (transport) {
                                    TransportMode.AVION -> "Avion : ${transportNumber.ifBlank { "vol" }} • Départ ${departureCity.ifBlank { "?" }} à ${departureTime.ifBlank { "?" }} ${if (terminalOrPlatform.isNotBlank()) "($terminalOrPlatform)" else ""}"
                                    TransportMode.TRAIN -> "Train : ${transportNumber.ifBlank { "train" }} • Gare ${departureCity.ifBlank { "?" }} à ${departureTime.ifBlank { "?" }} ${if (terminalOrPlatform.isNotBlank()) "($terminalOrPlatform)" else ""}"
                                    TransportMode.VOITURE -> "Voiture : ${departureCity.ifBlank { "?" }} -> ${destination.ifBlank { "?" }}"
                                }
                                val text = buildShareText(
                                    headerInfo = headerInfo,
                                    departureDate = departureDate,
                                    returnDate = returnDate,
                                    transportDetails = transportLine,
                                    totalWeightKg = totalWeightKg,
                                    remainingWeightKg = remainingWeightKg,
                                    weather = weather,
                                    items = items.toList()
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Partager la check-list"))
                            }
                        ) {
                            Text("Partager")
                        }
                        if (checkedCount > 0) {
                            OutlinedButton(onClick = { items.removeAll { it.checked } }) {
                                Text("Retirer cochés ($checkedCount)")
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newItemName,
                            onValueChange = { newItemName = it },
                            label = { Text("Ajouter un article") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = newItemWeightKgText,
                            onValueChange = { newItemWeightKgText = it },
                            label = { Text("kg") },
                            modifier = Modifier.width(80.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        Button(
                            onClick = {
                                val trimmed = newItemName.trim()
                                if (trimmed.isNotEmpty()) {
                                    val parsedKg = newItemWeightKgText.replace(",", ".").toDoubleOrNull()
                                    val finalWeight = if (parsedKg != null && parsedKg > 0.0) {
                                        parsedKg
                                    } else {
                                        estimateItemWeightKg(trimmed)
                                    }
                                    items.add(PackingItem(name = trimmed, weightKg = finalWeight, checked = false))
                                    newItemName = ""
                                    newItemWeightKgText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlueColor)
                        ) {
                            Text("+")
                        }
                    }
                }
            }
        }

        itemsIndexed(items) { index, item ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.checked,
                            onCheckedChange = { isChecked ->
                                items[index] = item.copy(checked = isChecked)
                            }
                        )
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Text(
                        text = formatGramsOrKg(item.weightKg),
                        style = MaterialTheme.typography.labelLarge,
                        color = PrimaryBlueColor,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .clickable {
                                editingIndex = index
                                editingWeightText = String.format(Locale.US, "%.2f", item.weightKg)
                            }
                    )
                    TextButton(
                        onClick = {
                            if (index in items.indices) {
                                items.removeAt(index)
                            }
                        }
                    ) {
                        Text("×")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
