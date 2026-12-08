package com.stefrun64.valisemeteo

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

enum class TripSetting(val label: String) {
    RANDONNEE("Randonnée / Trek"),
    MER("Mer / Plage"),
    MONTAGNE("Montagne"),
    VILLE("Ville")
}

data class PackingItem(
    val name: String,
    val checked: Boolean = false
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

private fun buildDefaultItems(days: Int, setting: TripSetting): List<PackingItem> {
    val d = days.coerceAtLeast(1)
    val base = mutableListOf(
        PackingItem("Pièce d'identité & moyens de paiement"),
        PackingItem("Téléphone + chargeur / batterie externe"),
        PackingItem("Sous-vêtements x${d + 1}"),
        PackingItem("Chaussettes x$d"),
        PackingItem("T-shirts / hauts x${(d * 0.8).toInt().coerceAtLeast(1)}"),
        PackingItem("Trousse de toilette de base")
    )

    when (setting) {
        TripSetting.RANDONNEE -> {
            base += listOf(
                PackingItem("Chaussures de marche / rando"),
                PackingItem("Veste imperméable / coupe-vent"),
                PackingItem("Gourde / poche à eau"),
                PackingItem("Lampe frontale + trousse de secours")
            )
        }
        TripSetting.MER -> {
            base += listOf(
                PackingItem("Maillot de bain & serviette"),
                PackingItem("Sandales / tongs"),
                PackingItem("Crème solaire & lunettes de soleil")
            )
        }
        TripSetting.MONTAGNE -> {
            base += listOf(
                PackingItem("Polaire / couche chaude"),
                PackingItem("Veste imperméable / respirante"),
                PackingItem("Chaussures adaptées au terrain")
            )
        }
        TripSetting.VILLE -> {
            base += listOf(
                PackingItem("Chaussures de marche confortables"),
                PackingItem("Veste légère ou imperméable"),
                PackingItem("Petit sac à la journée")
            )
        }
    }
    return base
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValiseMeteoScreen() {
    var destination by remember { mutableStateOf("Nice") }
    var daysText by remember { mutableStateOf("5") }
    var setting by remember { mutableStateOf(TripSetting.MER) }
    var newItemName by remember { mutableStateOf("") }
    var headerInfo by remember { mutableStateOf("5 jour(s) à Nice • Mer / Plage") }

    val items = remember {
        mutableStateListOf<PackingItem>().apply {
            addAll(buildDefaultItems(5, TripSetting.MER))
        }
    }

    val checkedCount = items.count { it.checked }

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
                text = "Check-list interactive • $checkedCount/${items.size} cochés",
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
            OutlinedTextField(
                value = daysText,
                onValueChange = { daysText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Nombre de jours") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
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
            Button(
                onClick = {
                    val d = daysText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    daysText = d.toString()
                    val destLabel = destination.trim().ifBlank { "Destination" }
                    headerInfo = "$d jour(s) à $destLabel • ${setting.label}"
                    items.clear()
                    items.addAll(buildDefaultItems(d, setting))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Générer la check-list")
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = headerInfo,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }

        item {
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
                OutlinedButton(
                    onClick = {
                        val trimmed = newItemName.trim()
                        if (trimmed.isNotEmpty()) {
                            items.add(PackingItem(name = trimmed, checked = false))
                            newItemName = ""
                        }
                    }
                ) {
                    Text("+")
                }
            }
        }

        itemsIndexed(items) { index, item ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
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
            }
        }
    }
}
