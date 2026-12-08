package com.stefrun64.valisemeteo

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import java.util.Locale
import kotlin.math.roundToInt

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

data class SavedTripState(
    val destination: String,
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
        if (loadedItems.isEmpty()) null else SavedTripState(dest, days, maxWeight, setting, transport, header, loadedItems)
    } catch (_: Exception) {
        null
    }
}

private fun detectSetting(destination: String): TripSetting? {
    val q = destination.lowercase()
    return when {
        listOf("gr20", "tmb", "trek", "rando", "randonnée", "bivouac", "sentier").any { q.contains(it) } -> TripSetting.RANDONNEE
        listOf("nice", "cannes", "marseille", "plage", "mer", "corse", "majorque", "ibiza").any { q.contains(it) } -> TripSetting.MER
        listOf("chamonix", "alpes", "pyrénées", "pyrenees", "montagne", "ski", "annecy", "bauges").any { q.contains(it) } -> TripSetting.MONTAGNE
        listOf("paris", "lyon", "londres", "rome", "berlin", "madrid", "ville").any { q.contains(it) } -> TripSetting.VILLE
        else -> null
    }
}

private fun estimateItemWeightKg(name: String): Double {
    val q = name.lowercase()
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
    val grams = (weightKg * 1000).toInt()
    return if (grams >= 1000) {
        String.format(Locale.FRANCE, "%.1f kg", weightKg)
    } else {
        "$grams g"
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
        val encoded = Uri.encode(cleanCity)
        val geoJson = httpGetJson("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=fr&format=json")
        val results = geoJson.optJSONArray("results")
        if (results == null || results.length() == 0) {
            return@withContext fallbackForecast(cleanCity, days, "ville introuvable")
        }
        val first = results.getJSONObject(0)
        val lat = first.getDouble("latitude")
        val lon = first.getDouble("longitude")
        val resolvedName = first.optString("name", cleanCity)

        val forecastJson = httpGetJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&daily=temperature_2m_max,temperature_2m_min&timezone=auto"
        )
        val daily = forecastJson.optJSONObject("daily")
        val times = daily?.optJSONArray("time")
        val maxArr = daily?.optJSONArray("temperature_2m_max")
        val minArr = daily?.optJSONArray("temperature_2m_min")

        if (times == null || maxArr == null || minArr == null || times.length() == 0) {
            return@withContext fallbackForecast(resolvedName, days, "données vides")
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
            cityName = resolvedName,
            days = forecasts,
            fromApi = true,
            note = null
        )
    } catch (_: Exception) {
        fallbackForecast(cleanCity, days, "hors-ligne ou réseau indisponible")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValiseMeteoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { loadTripState(context) }

    var destination by remember { mutableStateOf(saved?.destination ?: "Nice") }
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
    var isLoadingWeather by remember { mutableStateOf(false) }

    val items = remember {
        mutableStateListOf<PackingItem>().apply {
            addAll(saved?.items ?: buildDefaultItems(5, TripSetting.MER))
        }
    }

    val checkedCount = items.count { it.checked }
    val totalWeightKg = items.sumOf { it.weightKg }
    val remainingWeightKg = items.filterNot { it.checked }.sumOf { it.weightKg }
    val parsedLimitKg = maxWeightKgText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 }

    LaunchedEffect(destination, daysText, maxWeightKgText, setting, transport, headerInfo, items.toList()) {
        saveTripState(
            context = context,
            state = SavedTripState(
                destination = destination,
                daysText = daysText,
                maxWeightKgText = maxWeightKgText,
                setting = setting,
                transport = transport,
                headerInfo = headerInfo,
                items = items.toList()
            )
        )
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
                            weather = fetchOpenMeteo(destLabel, d)
                            isLoadingWeather = false
                        }
                    },
                    enabled = !isLoadingWeather,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isLoadingWeather) "Chargement météo..." else "Générer la check-list & météo")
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
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                        text = "Poids total estimé : ${String.format(Locale.FRANCE, "%.2f", totalWeightKg)} kg • Restant à cocher : ${String.format(Locale.FRANCE, "%.2f", remainingWeightKg)} kg",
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
                        modifier = Modifier.padding(start = 6.dp)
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
