package com.example.a2.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import com.example.a2.care.AddedSupplement
import com.example.a2.care.CareRepository
import com.example.a2.care.Slot
import com.example.a2.care.cardName
import com.example.a2.care.careDayOf
import com.example.a2.care.nextPhoneAddedId
import com.example.a2.care.MAX_SOFTGEL_DAYS
import com.example.a2.care.ORGAN_LABEL_CAPSULES
import com.example.a2.care.REMOVABLE_PRODUCTS
import com.example.a2.care.RetiredProductsRepository
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.refId

/** The two parts of the cards' settings window. */
enum class CardSettingsTab { SUPPLEMENTS, SKIN_CARE }

/**
 * The settings window of the Supplements and Skin care (DevId 0.34, 2026-11-26) — the desktop's PC1.17, opened by the same ⚙ button on either. Two parts, chosen by chips: **Supplements** — your choices (zinc every day,
 * the magnesium tablets, the softgel days, the beef organ capsules; they were under the card's "More" until now); **Skin care** — the built-in products (take one off the plan, put it back) and the ones you added (listed only: the plan doesn't schedule them; they are in the care record the desktop shares).
 * The built-in-product choice is the phone's own, like the desktop's own copy. Adding a supplement of your own is on the desktop.
 */
@Composable
fun CardSettingsDialog(startTab: CardSettingsTab, onClose: () -> Unit) {
    val context = LocalContext.current
    val careRepository = remember { CareRepository.getInstance(context) }
    val retiredRepository = remember { RetiredProductsRepository.getInstance(context) }
    val care by careRepository.state.collectAsState()
    val retired by retiredRepository.retired.collectAsState()
    var tab by remember { mutableStateOf(startTab) }
    val colors = MaterialTheme.colorScheme

    DevId("0.34", "Cards settings window")
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("⚙ Supplements and skin care") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // (Until 2026-11-27 the top of this window chose whether the two cards were full size or minimised. The Supplements are a drop-down now and the Skin care is one evening at a time, so there is nothing to choose.)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == CardSettingsTab.SUPPLEMENTS, onClick = { tab = CardSettingsTab.SUPPLEMENTS }, label = { Text("💊 Supplements") }, modifier = Modifier.refId("0.34.1"))
                    FilterChip(selected = tab == CardSettingsTab.SKIN_CARE, onClick = { tab = CardSettingsTab.SKIN_CARE }, label = { Text("🧴 Skin care") }, modifier = Modifier.refId("0.34.2"))
                }
                when (tab) {
                    CardSettingsTab.SUPPLEMENTS -> {
                        val settings = care.vitamins.settings
                        Text("Your choices", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Zinc every day", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = settings.zincEveryDay, onCheckedChange = { on -> careRepository.change { it.copy(vitamins = it.vitamins.setZincEveryDay(on)) } }, modifier = Modifier.refId("0.24.3"))
                        }
                        CareStepper("Magnesium + B6 tablets a day", settings.tablets, 1..3, ref = "0.24.4") { n -> careRepository.change { it.copy(vitamins = it.vitamins.setMagnesiumTablets(n)) } }
                        CareStepper("Vitamin D 4,000 IU softgel days a week", settings.softgelDaysPerWeek, 1..MAX_SOFTGEL_DAYS, ref = "0.24.5") { n -> careRepository.change { it.copy(vitamins = it.vitamins.setSoftgelDays(n)) } }
                        CareStepper("Beef organ capsules a day", settings.organs, 1..ORGAN_LABEL_CAPSULES, ref = "0.24.6") { n -> careRepository.change { it.copy(vitamins = it.vitamins.setOrganCapsules(n)) } }
                        AddedSupplementsPart(
                            added = care.vitamins.added,
                            onAdd = { name, slots ->
                                careRepository.change { state ->
                                    val item = AddedSupplement(nextPhoneAddedId(state.vitamins.added), name, slots.map { it.name }, careDayOf(LocalDateTime.now()))
                                    state.copy(vitamins = state.vitamins.setAdded(item))
                                }
                            },
                            onRemove = { id -> careRepository.change { it.copy(vitamins = it.vitamins.removeAdded(id)) } },
                            onSlot = { item, slot -> careRepository.change { it.copy(vitamins = it.vitamins.setAdded(item.copy(slots = listOf(slot.name)))) } },
                        )
                        Text(
                            "The ! notes on each supplement and the safety check against the NHS limits (it is in the Vitality card's More information) are on the desktop.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    CardSettingsTab.SKIN_CARE -> SkinItemsPart(
                        retired = retired,
                        onRetire = retiredRepository::retire,
                        onRestore = retiredRepository::restore,
                        added = care.skin.products.map { it.name to it.note },
                        onAdd = { name, note -> careRepository.change { it.copy(skin = it.skin.addProduct(name, note)) } },
                        onRemoveAdded = { name -> careRepository.change { it.copy(skin = it.skin.removeProduct(name)) } },
                    )
                }
                Text(
                    "General information from the NHS and the sports-nutrition literature, not medical advice.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.refId("0.34.99")) { Text("Close") } },
    )
}

/** A time of day in one word: "Morning", "Midday", "Evening", "Training". */
private fun slotName(slot: Slot): String = slot.name.lowercase().replaceFirstChar { it.uppercase() }

/**
 * The supplements you added (2026-12-01: the same list as on the desktop — one added there is here, one added here is there): each with **Remove** and, for one with a single dose a day, the time of day to move it to; then a form
 * to add one — its name, how many doses a day (1 to 3) and the time of day of each. It is taken every day from the day you add it and has a tick on the Supplements card (and counts in the Vitality card like the others).
 */
@Composable
private fun AddedSupplementsPart(
    added: List<AddedSupplement>,
    onAdd: (String, List<Slot>) -> Unit,
    onRemove: (String) -> Unit,
    onSlot: (AddedSupplement, Slot) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var doses by remember { mutableStateOf(1) }
    var slots by remember { mutableStateOf(listOf(Slot.MORNING, Slot.MIDDAY, Slot.EVENING)) }
    Text("Added by you", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary, modifier = Modifier.padding(top = 4.dp).refId("0.34.40"))
    Text(
        "Supplements of your own — the same list as on the desktop. Each is taken every day from the day you add it and has a tick on the Supplements card.",
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSurfaceVariant,
    )
    if (added.isEmpty()) Text("Nothing added yet.", style = MaterialTheme.typography.bodySmall)
    added.forEachIndexed { index, item ->
        Column(modifier = Modifier.fillMaxWidth().refId("0.34.${111 + index}")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(cardName(item.name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(item.slots.indices.joinToString(" · ") { slotName(item.slotOf(it)) }, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = { onRemove(item.id) }, modifier = Modifier.refId("0.34.${111 + index}.1")) { Text("Remove") }
            }
            if (item.doses == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Slot.entries.forEach { slot ->
                        FilterChip(selected = item.slotOf(0) == slot, onClick = { onSlot(item, slot) }, label = { Text(slotName(slot), fontSize = 11.sp) }, modifier = Modifier.refId("0.34.${111 + index}.${2 + slot.ordinal}"))
                    }
                }
            }
        }
    }
    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplement name") }, singleLine = true, modifier = Modifier.fillMaxWidth().refId("0.34.41"))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Doses a day", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 4.dp))
        (1..3).forEach { n -> FilterChip(selected = doses == n, onClick = { doses = n }, label = { Text("$n") }, modifier = Modifier.refId("0.34.42.$n")) }
    }
    (0 until doses).forEach { i ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (doses > 1) Text("Dose ${i + 1}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 2.dp))
            Slot.entries.forEach { slot ->
                FilterChip(
                    selected = slots[i] == slot,
                    onClick = { slots = slots.toMutableList().also { it[i] = slot } },
                    label = { Text(slotName(slot), fontSize = 11.sp) },
                    modifier = Modifier.refId("0.34.43.${i + 1}.${slot.ordinal + 1}"),
                )
            }
        }
    }
    OutlinedButton(
        enabled = name.isNotBlank(),
        onClick = {
            onAdd(name.trim(), slots.take(doses))
            name = ""
            doses = 1
        },
        modifier = Modifier.refId("0.34.44"),
    ) { Text("Add supplement") }
}

/**
 * The Skin care part: each of the five built-in products with **Remove** (the evening plan then leaves it out: without the Findley treatment the exfoliating nights use the toner, and so on) and, under "Taken off your list",
 * **Put back**; then the products you added (listed only), with Remove, and a form to add one.
 */
@Composable
private fun SkinItemsPart(
    retired: Set<com.example.a2.care.Product>,
    onRetire: (com.example.a2.care.Product) -> Unit,
    onRestore: (com.example.a2.care.Product) -> Unit,
    added: List<Pair<String, String>>,
    onAdd: (String, String) -> Unit,
    onRemoveAdded: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Text(
        "Take a product off your list and the evening plan stops using it: without the Findley treatment the exfoliating nights use the toner, without one serum the other goes on its nights, and nothing already ticked is changed. You can put it back any time. This choice is kept on this phone only.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
    Text("Your products", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary)
    val onList = REMOVABLE_PRODUCTS.filter { it !in retired }
    if (onList.isEmpty()) Text("Nothing left — every product is off your list, so every evening is a rest night.", style = MaterialTheme.typography.bodySmall)
    onList.forEach { product ->
        ProductRow(product.label, "Remove", "0.34.${REMOVABLE_PRODUCTS.indexOf(product) + 11}") { onRetire(product) }
    }
    if (retired.isNotEmpty()) {
        Text("Taken off your list", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary, modifier = Modifier.padding(top = 4.dp))
        REMOVABLE_PRODUCTS.filter { it in retired }.forEach { product ->
            ProductRow(product.label, "Put back", "0.34.${REMOVABLE_PRODUCTS.indexOf(product) + 21}", dim = true) { onRestore(product) }
        }
    }
    Text("Added by you", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.primary, modifier = Modifier.padding(top = 4.dp))
    Text("Anything else on your shelf. These are only listed — the plan doesn't schedule them. The desktop shows the same list.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    if (added.isEmpty()) Text("Nothing added yet.", style = MaterialTheme.typography.bodySmall)
    added.forEachIndexed { index, (productName, productNote) ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (productNote.isNotEmpty()) Text(productNote, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            TextButton(onClick = { onRemoveAdded(productName) }, modifier = Modifier.refId("0.34.${101 + index}")) { Text("Remove") }
        }
    }
    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product name") }, singleLine = true, modifier = Modifier.fillMaxWidth().refId("0.34.31"))
    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("What it's for (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().refId("0.34.32"))
    OutlinedButton(
        enabled = name.isNotBlank(),
        onClick = {
            onAdd(name.trim(), note.trim())
            name = ""
            note = ""
        },
        modifier = Modifier.refId("0.34.33"),
    ) { Text("Add product") }
}

@Composable
private fun ProductRow(label: String, action: String, ref: String, dim: Boolean = false, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (dim) colors.onSurfaceVariant else colors.onSurface, modifier = Modifier.weight(1f))
        TextButton(onClick = onAction, modifier = Modifier.refId(ref)) { Text(action) }
    }
}
