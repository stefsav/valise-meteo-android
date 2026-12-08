package com.stefrun64.valisemeteo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Clés optionnelles directement dans le code (surchageables via les champs de l'écran)
private const val DEFAULT_RAPIDAPI_KEY = ""
private const val DEFAULT_SNCF_API_KEY = ""

enum class TripSetting(val label: String) {
    RANDONNEE("Randonnée / Trek"),
    MER("Mer / Plage"),
    MONTAGNE("Montagne"),
    VILLE("Ville")
}

enum class TransportMode(val label: String, val tip: String) {
    AVION("Avion", "Vérifiez les limites cabine/soute et le terminal avant le départ."),
    TRAIN("Train", "Quai annoncé généralement ~20 min avant — billet + pièce d'identité."),
    VOITURE("Voiture", "Coffre flexible — prévoyez une pause toutes les 2 heures.")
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

data class FlightSummary(
    val flightNumber: String,
    val depAirport: String,
    val terminalLabel: String,
    val gateLabel: String?,
    val departureTime: String,
    val destination: String,
    val sourceLabel: String
)

data class TrainSummary(
    val trainNumber: String?,
    val depStation: String,
    val destination: String,
    val departureTime: String,
    val platformLabel: String?,
    val estimatedTrainDurationText: String?,
    val sourceLabel: String
)

data class SavedTripState(
    val destination: String,
    val departureCity: String,
    val departureTime: String,
    val transportNumber: String,
    val rapidApiKey: String,
    val sncfApiKey: String,
    val daysText: String,
    val maxWeightKgText: String,
    val setting: TripSetting,
    val transport: TransportMode,
    val headerInfo: String,
    val items: List<PackingItem>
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

private const val PREFS_NAME = "valise_meteo_prefs"
private const val KEY_STATE_JSON = "saved_state_json"

private fun saveTripState(context: Context, state: SavedTripState) {
    val arr = JSONArray()
    state.items.forEach { item ->
        arr.put(
            JSONObject().apply {
                put("name", item.name)
                put("weightKg", item.weightKg)
                put("checked", item.checked)
            }
        )
    }
    val root = JSONObject().apply {
        put("destination", state.destination)
        put("departureCity", state.departureCity)
        put("departureTime", state.departureTime)
        put("transportNumber", state.transportNumber)
        put("rapidApiKey", state.rapidApiKey)
        put("sncfApiKey", state.sncfApiKey)
        put("daysText", state.daysText)
        put("maxWeightKgText", state.maxWeightKgText)
        put("setting", state.setting.name)
        put("transport", state.transport.name)
        put("headerInfo", state.headerInfo)
        put("items", arr)
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_STATE_JSON, root.toString())
        .apply()
}

private fun loadTripState(context: Context): SavedTripState? {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_STATE_JSON, null) ?: return null
    return try {
        val root = JSONObject(raw)
        val dest = root.optString("destination", "Nice")
        val depCity = root.optString("departureCity", "Paris")
        val depTime = root.optString("departureTime", "")
        val trNumber = root.optString("transportNumber", "")
        val rapidKey = root.optString("rapidApiKey", "")
        val sncfKey = root.optString("sncfApiKey", "")
        val days = root.optString("daysText", "5")
        val maxWeight = root.optString("maxWeightKgText", "")
        val setting = runCatching {
            TripSetting.valueOf(root.optString("setting", TripSetting.MER.name))
        }.getOrDefault(TripSetting.MER)
        val transport = runCatching {
            TransportMode.valueOf(root.optString("transport", TransportMode.TRAIN.name))
        }.getOrDefault(TransportMode.TRAIN)
        val header = root.optString("headerInfo", "$days jour(s) à $dest • ${setting.label} • ${transport.label}")
        val arr = root.optJSONArray("items") ?: return null
        val loadedItems = mutableListOf<PackingItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "")
            if (name.isNotBlank()) {
                loadedItems.add(
                    PackingItem(
                        name = name,
                        weightKg = obj.optDouble("weightKg", 0.2),
                        checked = obj.optBoolean("checked", false)
                    )
                )
            }
        }
        if (loadedItems.isEmpty()) null else SavedTripState(
            destination = dest,
            departureCity = depCity,
            departureTime = depTime,
            transportNumber = trNumber,
            rapidApiKey = rapidKey,
            sncfApiKey = sncfKey,
            daysText = days,
            maxWeightKgText = maxWeight,
            setting = setting,
            transport = transport,
            headerInfo = header,
            items = loadedItems
        )
    } catch (_: Exception) {
        null
    }
}

private fun detectSetting(destination: String): TripSetting? {
    val q = destination.lowercase(Locale.FRANCE)
    return when {
        listOf("gr20", "tmb", "trek", "rando", "randonnée", "bivouac", "sentier").any { q.contains(it) } -> TripSetting.RANDONNEE
        listOf("nice", "cannes", "marseille", "plage", "mer", "corse", "majorque", "ibiza").any { q.contains(it) } -> TripSetting.MER
        listOf("chamonix", "alpes", "pyrénées", "pyrenees", "montagne", "ski", "annecy", "bauges").any { q.contains(it) } -> TripSetting.MONTAGNE
        listOf("paris", "lyon", "londres", "rome", "berlin", "madrid", "ville").any { q.contains(it) } -> TripSetting.VILLE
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
    val parts = depTimeStr.trim().split(":")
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

private fun fallbackFlightSummary(
    flightRaw: String,
    depTime: String,
    destination: String,
    reason: String
): FlightSummary {
    val code = flightRaw.trim().uppercase(Locale.FRANCE).replace(" ", "")
    val flightNum = code.ifBlank { "VOL" }
    val (airport, terminal) = when {
        flightNum.startsWith("AF") -> "Paris CDG" to "Terminal 2E (à vérifier)"
        flightNum.startsWith("TO") || flightNum.startsWith("U2") || flightNum.startsWith("EZY") ->
            "Paris Orly" to "Terminal 1 (à vérifier)"
        else -> "Aéroport de départ" to "Terminal selon billet"
    }
    return FlightSummary(
        flightNumber = flightNum,
        depAirport = airport,
        terminalLabel = terminal,
        gateLabel = null,
        departureTime = depTime.trim().ifBlank { "Horaire à préciser" },
        destination = destination.ifBlank { "Destination" },
        sourceLabel = "Estimation locale ($reason)"
    )
}

private suspend fun fetchFlightSummary(
    flightRaw: String,
    depTime: String,
    destination: String,
    customRapidApiKey: String
): FlightSummary? = withContext(Dispatchers.IO) {
    val cleanCode = flightRaw.trim().uppercase(Locale.FRANCE).replace(" ", "")
    if (cleanCode.isBlank() && depTime.isBlank()) return@withContext null

    val effectiveKey = customRapidApiKey.trim().ifBlank { DEFAULT_RAPIDAPI_KEY.trim() }
    if (cleanCode.isBlank() || effectiveKey.isBlank()) {
        return@withContext fallbackFlightSummary(
            flightRaw = cleanCode,
            depTime = depTime,
            destination = destination,
            reason = if (effectiveKey.isBlank()) "sans clé RapidAPI" else "n° de vol non renseigné"
        )
    }

    try {
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val url =
            "https://aerodatabox.p.rapidapi.com/flights/number/${Uri.encode(cleanCode)}/$todayIso?withAircraftImage=false&withLocation=false"
        val json = httpGetJson(
            urlStr = url,
            headers = mapOf(
                "X-RapidAPI-Key" to effectiveKey,
                "X-RapidAPI-Host" to "aerodatabox.p.rapidapi.com"
            )
        )
        val arr = json.optJSONArray("departures") ?: json.optJSONArray("arrivals")
        val firstObj = when {
            json.has("departure") -> json
            arr != null && arr.length() > 0 -> arr.optJSONObject(0)
            else -> null
        } ?: return@withContext fallbackFlightSummary(cleanCode, depTime, destination, "aucun vol trouvé")

        val depBlock = firstObj.optJSONObject("departure")
        val arrBlock = firstObj.optJSONObject("arrival")
        val depAirportObj = depBlock?.optJSONObject("airport")
        val arrAirportObj = arrBlock?.optJSONObject("airport")

        val depAirport = depAirportObj?.optString("iata", "")?.takeIf { it.isNotBlank() }
            ?: depAirportObj?.optString("name", "")?.takeIf { it.isNotBlank() }
            ?: "Départ"
        val arrCity = arrAirportObj?.optString("municipalityName", "")?.takeIf { it.isNotBlank() }
            ?: arrAirportObj?.optString("name", "")?.takeIf { it.isNotBlank() }
            ?: destination.ifBlank { "Destination" }
        val terminal = depBlock?.optString("terminal", "")?.takeIf { it.isNotBlank() }
            ?: "À confirmer"
        val gate = depBlock?.optString("gate", "")?.takeIf { it.isNotBlank() }
        val apiTime = depBlock?.optString("scheduledTimeLocal", "")
            ?.takeIf { it.length >= 16 }
            ?.substring(11, 16)
            ?: depTime.trim().ifBlank { "Horaire à préciser" }

        FlightSummary(
            flightNumber = cleanCode,
            depAirport = depAirport,
            terminalLabel = terminal,
            gateLabel = gate,
            departureTime = if (depTime.trim().isNotBlank()) depTime.trim() else apiTime,
            destination = arrCity,
            sourceLabel = "AeroDataBox API"
        )
    } catch (_: Exception) {
        fallbackFlightSummary(cleanCode, depTime, destination, "API indisponible")
    }
}

private fun fallbackTrainSummary(
    trainRaw: String,
    depCity: String,
    depTime: String,
    destination: String,
    roadSummary: RoadSummary?,
    reason: String
): TrainSummary {
    val cleanNum = trainRaw.trim().uppercase(Locale.FRANCE).takeIf { it.isNotBlank() }
    return TrainSummary(
        trainNumber = cleanNum,
        depStation = depCity.trim().ifBlank { "Gare de départ" },
        destination = destination.ifBlank { "Destination" },
        departureTime = depTime.trim().ifBlank { "Horaire à préciser" },
        platformLabel = null,
        estimatedTrainDurationText = roadSummary?.let { formatDurationHours(it.durationHours * 0.7) },
        sourceLabel = "Estimation locale ($reason)"
    )
}

private suspend fun fetchOfficialSncfSummary(
    cleanNum: String?,
    stationQuery: String,
    depTime: String,
    destination: String,
    roadSummary: RoadSummary?,
    sncfKey: String
): TrainSummary? = withContext(Dispatchers.IO) {
    val authToken = Base64.getEncoder()
        .encodeToString("$sncfKey:".toByteArray(Charsets.UTF_8))
    val headers = mapOf("Authorization" to "Basic $authToken")

    val placesJson = httpGetJson(
        urlStr = "https://api.sncf.com/v1/coverage/sncf/places?q=${Uri.encode(stationQuery)}&type[]=stop_area&count=1",
        headers = headers
    )
    val placesArr = placesJson.optJSONArray("places") ?: return@withContext null
    if (placesArr.length() == 0) return@withContext null

    val placeObj = placesArr.optJSONObject(0) ?: return@withContext null
    val stopAreaId = placeObj.optString("id", "")
    val stationName = placeObj.optString("name", stationQuery)
    if (stopAreaId.isBlank()) return@withContext null

    val depsJson = httpGetJson(
        urlStr = "https://api.sncf.com/v1/coverage/sncf/stop_areas/${Uri.encode(stopAreaId)}/departures?count=20",
        headers = headers
    )
    val depsArr = depsJson.optJSONArray("departures") ?: return@withContext null
    if (depsArr.length() == 0) return@withContext null

    val numDigits = cleanNum?.filter { it.isDigit() } ?: ""
    var matched: JSONObject? = null
    for (i in 0 until depsArr.length()) {
        val item = depsArr.optJSONObject(i) ?: continue
        val displayInfo = item.optJSONObject("display_informations")
        val headsign = displayInfo?.optString("headsign", "")?.filter { it.isDigit() } ?: ""
        if (numDigits.isNotBlank() && headsign == numDigits) {
            matched = item
            break
        }
    }
    val chosen = matched ?: depsArr.optJSONObject(0) ?: return@withContext null
    val displayInfo = chosen.optJSONObject("display_informations")
    val stopDateTime = chosen.optJSONObject("stop_date_time")

    val foundNumber = displayInfo?.optString("headsign", "")
        ?.takeIf { it.isNotBlank() }
        ?: cleanNum
    val foundDest = displayInfo?.optString("direction", "")
        ?.substringBefore(" (")
        ?.takeIf { it.isNotBlank() }
        ?: destination.ifBlank { "Destination" }
    val rawDep = stopDateTime?.optString("departure_date_time", "") ?: ""
    val foundTime = if (rawDep.length >= 13) {
        "${rawDep.substring(9, 11)}:${rawDep.substring(11, 13)}"
    } else {
        depTime.trim().ifBlank { "Horaire à préciser" }
    }

    TrainSummary(
        trainNumber = foundNumber,
        depStation = stationName,
        destination = foundDest,
        departureTime = if (depTime.trim().isNotBlank()) depTime.trim() else foundTime,
        platformLabel = null,
        estimatedTrainDurationText = roadSummary?.let { formatDurationHours(it.durationHours * 0.7) },
        sourceLabel = "API Officielle SNCF"
    )
}

private suspend fun fetchTrainSummary(
    trainRaw: String,
    depCity: String,
    depTime: String,
    destination: String,
    roadSummary: RoadSummary?,
    customSncfApiKey: String
): TrainSummary = withContext(Dispatchers.IO) {
    val cleanNum = trainRaw.trim().uppercase(Locale.FRANCE).takeIf { it.isNotBlank() }
    val stationQuery = depCity.trim().ifBlank { "Paris" }
    val effectiveSncfKey = customSncfApiKey.trim().ifBlank { DEFAULT_SNCF_API_KEY.trim() }

    if (effectiveSncfKey.isNotBlank()) {
        try {
            val official = fetchOfficialSncfSummary(
                cleanNum = cleanNum,
                stationQuery = stationQuery,
                depTime = depTime,
                destination = destination,
                roadSummary = roadSummary,
                sncfKey = effectiveSncfKey
            )
            if (official != null) return@withContext official
        } catch (_: Exception) {
            // Repli sur Train Nomade puis estimation locale
        }
    }

    val fallback = fallbackTrainSummary(
        trainRaw = cleanNum ?: "",
        depCity = stationQuery,
        depTime = depTime,
        destination = destination,
        roadSummary = roadSummary,
        reason = "données SNCF indisponibles"
    )

    try {
        val searchUrl = "https://api.trainnomade.fr/v1/stations/search?q=${Uri.encode(stationQuery)}"
        val stationsJson = httpGetJson(searchUrl)
        val stationsArr = stationsJson.optJSONArray("stations")
            ?: stationsJson.optJSONArray("results")
            ?: JSONArray()
        if (stationsArr.length() == 0) return@withContext fallback

        val firstStation = stationsArr.optJSONObject(0) ?: return@withContext fallback
        val uic = firstStation.optString("uic", "").ifBlank { firstStation.optString("id", "") }
        val stationName = firstStation.optString("name", stationQuery)
        if (uic.isBlank()) return@withContext fallback

        val depsJson = httpGetJson("https://api.trainnomade.fr/v1/stations/$uic/departures")
        val depsArr = depsJson.optJSONArray("departures")
            ?: depsJson.optJSONArray("trains")
            ?: JSONArray()
        if (depsArr.length() == 0) {
            return@withContext fallback.copy(depStation = stationName)
        }

        val numDigits = cleanNum?.filter { it.isDigit() } ?: ""
        var matched: JSONObject? = null
        for (i in 0 until depsArr.length()) {
            val item = depsArr.optJSONObject(i) ?: continue
            val candidateNum = item.optString("number", "")
                .ifBlank { item.optString("trainNumber", "") }
                .filter { it.isDigit() }
            if (numDigits.isNotBlank() && candidateNum == numDigits) {
                matched = item
                break
            }
        }
        val chosen = matched ?: depsArr.optJSONObject(0) ?: return@withContext fallback.copy(depStation = stationName)

        val foundNumber = chosen.optString("number", "")
            .ifBlank { chosen.optString("trainNumber", "") }
            .takeIf { it.isNotBlank() }
            ?: cleanNum
        val foundDest = chosen.optString("direction", "")
            .ifBlank { chosen.optString("destination", "") }
            .takeIf { it.isNotBlank() }
            ?: destination.ifBlank { "Destination" }
        val foundTime = chosen.optString("time", "")
            .ifBlank { chosen.optString("departureTime", "") }
            .takeIf { it.isNotBlank() }
            ?: depTime.trim().ifBlank { "Horaire à préciser" }
        val foundPlatform = chosen.optString("platform", "")
            .ifBlank { chosen.optString("track", "") }
            .takeIf { it.isNotBlank() }

        TrainSummary(
            trainNumber = foundNumber,
            depStation = stationName,
            destination = foundDest,
            departureTime = if (depTime.trim().isNotBlank()) depTime.trim() else foundTime,
            platformLabel = foundPlatform,
            estimatedTrainDurationText = roadSummary?.let { formatDurationHours(it.durationHours * 0.7) },
            sourceLabel = "Données SNCF (via Train Nomade)"
        )
    } catch (_: Exception) {
        fallback
    }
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

private fun httpGetJson(urlStr: String, headers: Map<String, String> = emptyMap()): JSONObject {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 8000
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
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
        val geoJson = httpGetJson("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=fr&format=json")
        val results = geoJson.optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null
        val first = results.getJSONObject(0)
        GeoPoint(
            name = first.optString("name", clean),
            country = first.optString("country", ""),
            lat = first.getDouble("latitude"),
            lon = first.getDouble("longitude")
        )
    } catch (_: Exception) {
        null
    }
}

private suspend fun computeRoadSummary(
    depCity: String,
    arrCity: String,
    depTime: String
): RoadSummary? = withContext(Dispatchers.IO) {
    val cleanDep = depCity.trim()
    val cleanArr = arrCity.trim()
    if (cleanDep.isBlank() || cleanArr.isBlank()) return@withContext null

    val depPoint = geocodeCity(cleanDep)
    val arrPoint = geocodeCity(cleanArr)

    var distKm = if (depPoint != null && arrPoint != null) {
        haversineKm(depPoint.lat, depPoint.lon, arrPoint.lat, arrPoint.lon)
    } else {
        250.0
    }
    var durationH = distKm / 90.0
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
            // Repli sur estimation distance/90 km/h
        }
    }

    val roundedKm = max(1, distKm.roundToInt())
    val fuelEur = roundedKm * 0.08 * 1.90
    val bothFrance = (depPoint?.country == "France" || depPoint == null) &&
        (arrPoint?.country == "France" || arrPoint == null)
    val tollEur = if (bothFrance) roundedKm * 0.09 else 0.0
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
    val cleanCity = city.trim().ifBlank { "Paris" }
    try {
        val point = geocodeCity(cleanCity) ?: return@withContext fallbackForecast(cleanCity, days, "ville introuvable")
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
    totalWeightKg: Double,
    remainingWeightKg: Double,
    weather: WeatherResult?,
    roadSummary: RoadSummary?,
    items: List<PackingItem>
): String {
    val sb = StringBuilder()
    sb.appendLine("Valise Météo — $headerInfo")
    sb.appendLine("Poids total : ${String.format(Locale.FRANCE, "%.2f", totalWeightKg)} kg (reste : ${String.format(Locale.FRANCE, "%.2f", remainingWeightKg)} kg)")
    if (roadSummary != null) {
        sb.appendLine("Trajet : ${roadSummary.depName} -> ${roadSummary.arrName} (${roadSummary.distanceKm} km, ${formatDurationHours(roadSummary.durationHours)}, essence ~${roadSummary.fuelCostEur.roundToInt()}€, péage ~${roadSummary.tollCostEur.roundToInt()}€)")
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValiseMeteoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { loadTripState(context) }

    var destination by remember { mutableStateOf(saved?.destination ?: "Nice") }
    var departureCity by remember { mutableStateOf(saved?.departureCity ?: "Paris") }
    var departureTime by remember { mutableStateOf(saved?.departureTime ?: "") }
    var transportNumber by remember { mutableStateOf(saved?.transportNumber ?: "") }
    var rapidApiKey by remember { mutableStateOf(saved?.rapidApiKey ?: "") }
    var sncfApiKey by remember { mutableStateOf(saved?.sncfApiKey ?: "") }
    var daysText by remember { mutableStateOf(saved?.daysText ?: "5") }
    var maxWeightKgText by remember { mutableStateOf(saved?.maxWeightKgText ?: "") }
    var setting by remember { mutableStateOf(saved?.setting ?: TripSetting.MER) }
    var transport by remember { mutableStateOf(saved?.transport ?: TransportMode.TRAIN) }
    var newItemName by remember { mutableStateOf("") }
    var newItemWeightKgText by remember { mutableStateOf("") }
    var headerInfo by remember {
        mutableStateOf(saved?.headerInfo ?: "5 jour(s) à Nice • Mer / Plage • Train")
    }
    var weather by remember { mutableStateOf<WeatherResult?>(null) }
    var roadSummary by remember { mutableStateOf<RoadSummary?>(null) }
    var flightSummary by remember { mutableStateOf<FlightSummary?>(null) }
    var trainSummary by remember { mutableStateOf<TrainSummary?>(null) }
    var isLoadingWeather by remember { mutableStateOf(false) }

    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingWeightText by remember { mutableStateOf("") }

    val items = remember {
        mutableStateListOf<PackingItem>().apply {
            addAll(saved?.items ?: buildDefaultItems(5, TripSetting.MER))
        }
    }

    val checkedCount = items.count { it.checked }
    val totalWeightKg = items.sumOf { it.weightKg }
    val remainingWeightKg = items.filterNot { it.checked }.sumOf { it.weightKg }
    val parsedLimitKg = maxWeightKgText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 }

    LaunchedEffect(
        destination, departureCity, departureTime, transportNumber, rapidApiKey, sncfApiKey,
        daysText, maxWeightKgText, setting, transport, headerInfo, items.toList()
    ) {
        saveTripState(
            context = context,
            state = SavedTripState(
                destination = destination,
                departureCity = departureCity,
                departureTime = departureTime,
                transportNumber = transportNumber,
                rapidApiKey = rapidApiKey,
                sncfApiKey = sncfApiKey,
                daysText = daysText,
                maxWeightKgText = maxWeightKgText,
                setting = setting,
                transport = transport,
                headerInfo = headerInfo,
                items = items.toList()
            )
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Valise Météo",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Check-list interactive • $checkedCount/${items.size} cochés • Sauvegarde auto",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        item {
            OutlinedTextField(
                value = destination,
                onValueChange = { updated ->
                    destination = updated
                    detectSetting(updated)?.let { setting = it }
                },
                label = { Text("Destination") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nombre de jours") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = maxWeightKgText,
                    onValueChange = { maxWeightKgText = it },
                    label = { Text("Limite kg (opt.)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        }

        item {
            Text(
                text = "Cadre du séjour",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TripSetting.entries.forEach { option ->
                    FilterChip(
                        selected = setting == option,
                        onClick = { setting = option },
                        label = { Text(option.label) }
                    )
                }
            }
        }

        item {
            Text(
                text = "Mode de transport",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TransportMode.entries.forEach { mode ->
                    FilterChip(
                        selected = transport == mode,
                        onClick = { transport = mode },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (transport == TransportMode.VOITURE || transport == TransportMode.TRAIN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = departureCity,
                            onValueChange = { departureCity = it },
                            label = {
                                Text(if (transport == TransportMode.TRAIN) "Gare / ville départ" else "Ville de départ")
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = departureTime,
                            onValueChange = { departureTime = it },
                            label = { Text("Heure (ex. 08:30)") },
                            modifier = Modifier.width(132.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                        )
                    }
                }
                if (transport == TransportMode.AVION || transport == TransportMode.TRAIN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = transportNumber,
                            onValueChange = { transportNumber = it.uppercase(Locale.FRANCE) },
                            label = {
                                Text(if (transport == TransportMode.AVION) "N° de vol (ex. AF1234)" else "N° de train (opt.)")
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        if (transport == TransportMode.AVION) {
                            OutlinedTextField(
                                value = departureTime,
                                onValueChange = { departureTime = it },
                                label = { Text("Décollage (ex. 14:35)") },
                                modifier = Modifier.width(142.dp),
                                singleLine = true
                            )
                        }
                    }
                }
                if (transport == TransportMode.AVION) {
                    OutlinedTextField(
                        value = rapidApiKey,
                        onValueChange = { rapidApiKey = it },
                        label = { Text("Clé RapidAPI AeroDataBox (surcharge)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                if (transport == TransportMode.TRAIN) {
                    OutlinedTextField(
                        value = sncfApiKey,
                        onValueChange = { sncfApiKey = it },
                        label = { Text("Clé API SNCF (surcharge)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        daysText = d.toString()
                        val destLabel = destination.trim().ifBlank { "Destination" }
                        headerInfo = "$d jour(s) à $destLabel • ${setting.label} • ${transport.label}"
                        items.clear()
                        items.addAll(buildDefaultItems(d, setting))

                        isLoadingWeather = true
                        scope.launch {
                            val wRes = fetchOpenMeteo(destLabel, d)
                            weather = wRes

                            val rRes = if (transport == TransportMode.VOITURE || transport == TransportMode.TRAIN) {
                                computeRoadSummary(departureCity, wRes.cityName, departureTime)
                            } else {
                                null
                            }
                            roadSummary = rRes
                            flightSummary = if (transport == TransportMode.AVION) {
                                fetchFlightSummary(transportNumber, departureTime, wRes.cityName, rapidApiKey)
                            } else {
                                null
                            }
                            trainSummary = if (transport == TransportMode.TRAIN) {
                                fetchTrainSummary(
                                    trainRaw = transportNumber,
                                    depCity = departureCity,
                                    depTime = departureTime,
                                    destination = wRes.cityName,
                                    roadSummary = rRes,
                                    customSncfApiKey = sncfApiKey
                                )
                            } else {
                                null
                            }
                            isLoadingWeather = false
                        }
                    },
                    enabled = !isLoadingWeather,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isLoadingWeather) "Calcul & météo..." else "Générer la check-list & météo")
                }

                OutlinedButton(
                    onClick = {
                        val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        items.clear()
                        items.addAll(buildDefaultItems(d, setting))
                    }
                ) {
                    Text("Réinitialiser")
                }
            }
        }

        flightSummary?.let { f ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Vol ${f.flightNumber} • ${f.depAirport} -> ${f.destination}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = buildString {
                                append("Terminal : ${f.terminalLabel}")
                                f.gateLabel?.let { append(" • Porte : $it") }
                                append(" • Décollage : ${f.departureTime}")
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Porte d'embarquement confirmée sur les écrans (~2h avant le départ) • ${f.sourceLabel}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        trainSummary?.let { t ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val titlePrefix = t.trainNumber?.let { "Train $it • " } ?: "Train • "
                        Text(
                            text = "$titlePrefix${t.depStation} -> ${t.destination}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = buildString {
                                append("Départ : ${t.departureTime}")
                                t.platformLabel?.let { append(" • Quai : $it") }
                                t.estimatedTrainDurationText?.let { append(" • Durée estimée : ~$it") }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Quai annoncé généralement ~20 min avant — vérifiez les écrans en gare • ${t.sourceLabel}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        roadSummary?.let { r ->
            if (transport == TransportMode.VOITURE) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val modeTag = if (r.isEstimated) "estimé" else "itinéraire"
                            Text(
                                text = "Trajet voiture : ${r.depName} -> ${r.arrName}",
                                style = MaterialTheme.typography.titleSmall
                            )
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
                                text = "Pauses conseillées : toutes les 2h (${r.breakCount} pause(s) recommandée(s) sur le trajet).",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        if (setting == TripSetting.RANDONNEE || setting == TripSetting.MONTAGNE) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Conseils Randonnée & Montagne",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "• Sac conseillé : 8–12 kg max (6–8 kg sans bivouac).",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Hydratation : 1,5 L mini + points d'eau / filtration.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Altitude : ~-6 °C par 1 000 m, départ matinal conseillé (risque d'orages l'après-midi).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        weather?.let { w ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (w.fromApi) "Météo Open-Meteo — ${w.cityName}" else "Météo — ${w.cityName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        w.note?.let { noteText ->
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = headerInfo,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = transport.tip,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Poids total : ${String.format(Locale.FRANCE, "%.2f", totalWeightKg)} kg • Restant : ${String.format(Locale.FRANCE, "%.2f", remainingWeightKg)} kg",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    parsedLimitKg?.let { limit ->
                        val over = totalWeightKg > limit
                        Text(
                            text = if (over) {
                                "Dépasse la limite de ${String.format(Locale.FRANCE, "%.1f", limit)} kg (+${String.format(Locale.FRANCE, "%.2f", totalWeightKg - limit)} kg)"
                            } else {
                                "Dans la limite de ${String.format(Locale.FRANCE, "%.1f", limit)} kg"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = buildShareText(
                                    headerInfo = headerInfo,
                                    totalWeightKg = totalWeightKg,
                                    remainingWeightKg = remainingWeightKg,
                                    weather = weather,
                                    roadSummary = roadSummary,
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
                            OutlinedButton(
                                onClick = {
                                    items.removeAll { it.checked }
                                }
                            ) {
                                Text("Retirer cochés ($checkedCount)")
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        modifier = Modifier.width(82.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedButton(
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
                        }
                    ) {
                        Text("+")
                    }
                }
                if (newItemName.trim().length >= 2) {
                    val parsedKg = newItemWeightKgText.replace(",", ".").toDoubleOrNull()
                    val previewKg = if (parsedKg != null && parsedKg > 0.0) {
                        parsedKg
                    } else {
                        estimateItemWeightKg(newItemName.trim())
                    }
                    Text(
                        text = "Estimation : ~${formatGramsOrKg(previewKg)} (${String.format(Locale.FRANCE, "%.2f", previewKg)} kg)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        itemsIndexed(items) { index, item ->
            Card(modifier = Modifier.fillMaxWidth()) {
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
    }
}
