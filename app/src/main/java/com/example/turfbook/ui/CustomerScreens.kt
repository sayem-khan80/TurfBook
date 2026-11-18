package com.example.turfbook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.turfbook.data.BONUS_COINS
import com.example.turfbook.data.Band
import com.example.turfbook.data.DayType
import com.example.turfbook.data.HOLD_MINUTES
import com.example.turfbook.data.Payment
import com.example.turfbook.data.Repo
import com.example.turfbook.data.SERVICE_FEE
import com.example.turfbook.data.SLOT_DEFS
import com.example.turfbook.data.Slot
import com.example.turfbook.data.TurfConfig
import com.example.turfbook.data.UserProfile
import com.example.turfbook.data.businessToday
import com.example.turfbook.data.priceFor
import com.example.turfbook.data.priceKey
import com.example.turfbook.data.slotId
import com.example.turfbook.data.slotStartMillis
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// =============================================================================
// Customer root
// =============================================================================

@Composable
fun CustomerApp(user: UserProfile, config: TurfConfig) {
    var tab by remember { mutableIntStateOf(0) }
    var checkoutId by remember { mutableStateOf<String?>(null) }
    val holds by remember(user.uid) { Repo.myHoldsFlow(user.uid) }.collectAsState(initial = emptyList())
    val now by rememberNow(1000L)

    val activeHold = holds.firstOrNull { it.status == "held" && it.holdExpiresAt > now }
    val checkoutSlot = holds.firstOrNull { it.id == checkoutId && it.status == "held" }

    if (checkoutSlot != null) {
        BackHandler { checkoutId = null }
        CheckoutScreen(
            slot = checkoutSlot,
            user = user,
            config = config,
            now = now,
            onDone = { checkoutId = null; tab = 1 },
            onBack = { checkoutId = null },
        )
    } else {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Surface1) {
                    val items = listOf("⚽" to "Book", "📋" to "My bookings", "👤" to "Account")
                    items.forEachIndexed { i, (icon, label) ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Text(icon, fontSize = 20.sp) },
                            label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    0 -> BookTab(
                        user = user,
                        config = config,
                        activeHold = activeHold,
                        now = now,
                        onOpenCheckout = { checkoutId = it },
                    )
                    1 -> MyBookingsTab(user)
                    else -> AccountTab(user, config)
                }
            }
        }
    }
}

// =============================================================================
// Book tab: turf info, price list, date picker, slots
// =============================================================================

private enum class SlotState { Available, MyHold, OtherHold, Pending, Booked, Passed }

private fun slotState(slot: Slot?, myUid: String, now: Long, passed: Boolean): SlotState {
    if (passed) return SlotState.Passed
    if (slot == null) return SlotState.Available
    return when (slot.status) {
        "cancelled" -> SlotState.Available
        "held" -> when {
            slot.holdExpiresAt <= now -> SlotState.Available
            slot.uid == myUid -> SlotState.MyHold
            else -> SlotState.OtherHold
        }
        "pending" -> SlotState.Pending
        else -> SlotState.Booked
    }
}

@Composable
private fun BookTab(
    user: UserProfile,
    config: TurfConfig,
    activeHold: Slot?,
    now: Long,
    onOpenCheckout: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { businessToday() }
    val days = remember { (0..6).map { today.plusDays(it.toLong()) } }
    var selected by remember { mutableStateOf(today) }
    var showPrices by remember { mutableStateOf(false) }
    val dateStr = selected.toString()
    val slots by remember(dateStr) { Repo.slotsFlow(dateStr) }.collectAsState(initial = emptyList())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Turf header
        item {
            AppCard {
                Text(config.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                if (config.address.isNotBlank()) {
                    Text(config.address, color = Muted, fontSize = 14.sp)
                }
                if (config.facilities.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        config.facilities.joinToString("  •  "),
                        color = Green,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Row {
                    TextButton(onClick = { showPrices = !showPrices }) {
                        Text(if (showPrices) "Hide price list" else "View price list", color = Amber)
                    }
                    TextButton(onClick = { openMaps(ctx, config.lat, config.lng) }) {
                        Text("📍 Directions", color = Blue)
                    }
                }
                if (showPrices) PriceTable(config)
            }
        }

        // Active hold banner
        if (activeHold != null) {
            item {
                AppCard {
                    Text("You are holding a slot", color = Amber, fontWeight = FontWeight.Bold)
                    Text(
                        slotWhen(activeHold.date, activeHold.slotNo),
                        color = Color.White,
                        fontSize = 15.sp,
                    )
                    Text("Time left: ${formatCountdown(activeHold.holdExpiresAt - now)}", color = Muted)
                    Spacer(Modifier.height(10.dp))
                    BigButton("Continue to payment", color = Amber, textColor = Color(0xFF241A00)) {
                        onOpenCheckout(activeHold.id)
                    }
                }
            }
        }

        // Date picker
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(days) { d ->
                    val dow = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    AppChip(text = "$dow ${d.dayOfMonth}", selected = d == selected) { selected = d }
                }
            }
        }

        item { SectionTitle("Available slots") }

        items(SLOT_DEFS) { def ->
            val id = slotId(dateStr, def.no)
            val slot = slots.firstOrNull { it.id == id }
            val passed = now >= slotStartMillis(selected, def.no)
            val state = slotState(slot, user.uid, now, passed)
            val price = priceFor(config, selected, def.no)

            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            slotTimes(def.no),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Tk $price  •  ${def.band.label}${slotNote(def.no)}",
                            color = if (state == SlotState.Available) Green else Muted,
                            fontSize = 14.sp,
                        )
                    }
                    when (state) {
                        SlotState.Available -> Button(
                            onClick = {
                                if (activeHold != null) {
                                    toast(ctx, "Finish or release your current hold first.")
                                } else {
                                    scope.launch {
                                        Repo.holdSlot(dateStr, def.no, user.uid).fold(
                                            onSuccess = { onOpenCheckout(id) },
                                            onFailure = { toast(ctx, "This slot was just taken. Please pick another.") },
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color(0xFF04210F)),
                        ) { Text("Hold", fontWeight = FontWeight.Bold) }
                        SlotState.MyHold -> StatusBadge("Your hold", Amber)
                        SlotState.OtherHold -> StatusBadge("On hold", Muted)
                        SlotState.Pending -> StatusBadge("Pending", Blue)
                        SlotState.Booked -> StatusBadge("Booked", Danger)
                        SlotState.Passed -> StatusBadge("Passed", Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceTable(config: TurfConfig) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Spacer(Modifier.weight(1.2f))
            Band.values().forEach { b ->
                Text(b.label, Modifier.weight(1f), color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        DayType.values().forEach { t ->
            Row {
                Text(t.label, Modifier.weight(1.2f), color = Color.White, fontSize = 14.sp)
                Band.values().forEach { b ->
                    val price = config.prices[priceKey(t, b)] ?: 0L
                    Text("Tk $price", Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
                }
            }
        }
        Text(
            Band.values().joinToString("  •  ") { "${it.label}: ${it.hint}" },
            color = Muted,
            fontSize = 12.sp,
        )
        Text(
            "Each slot is 1 hour 30 minutes. After-midnight slots belong to the previous day's booking.",
            color = Muted,
            fontSize = 12.sp,
        )
    }
}

// =============================================================================
// Checkout: 5-minute hold, pay by send-money, TrxID -> WhatsApp
// =============================================================================

@Composable
fun CheckoutScreen(
    slot: Slot,
    user: UserProfile,
    config: TurfConfig,
    now: Long,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val date = LocalDate.parse(slot.date)
    val price = priceFor(config, date, slot.slotNo)
    val total = price + SERVICE_FEE
    var useCoins by remember { mutableStateOf(user.coins > 0L) }
    val coinsUsed = if (useCoins) minOf(user.coins, total) else 0L
    val payable = total - coinsUsed
    val needsPayment = payable > 0L

    var method by remember { mutableStateOf("bKash") }
    var trx by remember { mutableStateOf("") }
    var sender by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val remaining = slot.holdExpiresAt - now
    val expired = remaining <= 0L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← Back", color = Green) }
        }

        // Countdown
        AppCard {
            Text(
                if (expired) "Hold expired" else "Slot held for you",
                color = if (expired) Danger else Amber,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (expired) "0:00" else formatCountdown(remaining),
                color = if (!expired && remaining < 60_000L) Danger else Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "Finish payment within $HOLD_MINUTES minutes or the slot is released to others.",
                color = Muted,
                fontSize = 13.sp,
            )
        }

        // Slot + price
        AppCard {
            Text(prettyDate(slot.date), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "${slotTimes(slot.slotNo)}${slotNote(slot.slotNo)}",
                color = Muted,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(10.dp))
            PriceRow("Turf price (${SLOT_DEFS[slot.slotNo].band.label})", "Tk $price")
            PriceRow("Service fee", "Tk $SERVICE_FEE")
            if (coinsUsed > 0L) PriceRow("Bonus coins used", "− Tk $coinsUsed", Green)
            Spacer(Modifier.height(6.dp))
            PriceRow("You pay", "Tk $payable", Amber, big = true)
        }

        if (user.coins > 0L) {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Use bonus coins", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("You have ${user.coins} coins (1 coin = Tk 1)", color = Muted, fontSize = 13.sp)
                    }
                    Switch(checked = useCoins, onCheckedChange = { useCoins = it })
                }
            }
        }

        if (needsPayment) {
            AppCard {
                Text("How to pay", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("bKash", "Nagad", "Rocket", "Other").forEach { m ->
                        AppChip(m, selected = method == m) { method = m }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "1. Open your $method app and choose Send Money.\n" +
                        "2. Send Tk $payable to ${config.payNumber.ifBlank { "(number not set yet)" }}.\n" +
                        "3. Enter the Transaction ID (TrxID) below and tap the button.",
                    color = Muted,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = trx,
                    onValueChange = { trx = it.trim().uppercase().take(20) },
                    label = { Text("Transaction ID (TrxID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sender,
                    onValueChange = { sender = it.filter { c -> c.isDigit() }.take(11) },
                    label = { Text("Number you sent money from") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
            }
        } else {
            AppCard {
                Text("Your bonus coins cover the full amount. No payment needed.", color = Green)
            }
        }

        BigButton(
            text = if (needsPayment) "Submit & send proof on WhatsApp" else "Confirm booking request",
            enabled = !expired,
            busy = busy,
            onClick = {
                if (needsPayment && (trx.length < 6 || sender.length != 11)) {
                    toast(ctx, "Enter the TrxID and the 11-digit number you paid from.")
                } else {
                    scope.launch {
                        busy = true
                        try {
                            val trxText = if (needsPayment) trx else "COINS"
                            val senderText = if (needsPayment) sender else "-"
                            Repo.submitPayment(slot, user, price, coinsUsed, payable, method, trxText, senderText)
                            val message = "Turf booking payment\n" +
                                "Name: ${user.name}\n" +
                                "Phone: ${user.phone}\n" +
                                "Date: ${prettyDate(slot.date)}\n" +
                                "Time: ${slotTimes(slot.slotNo)}${slotNote(slot.slotNo)}\n" +
                                "Amount: Tk $payable ($method)\n" +
                                "TrxID: $trxText\n" +
                                "Paid from: $senderText\n" +
                                "Ref: ${slot.id}"
                            if (config.adminWhatsApp.isBlank()) {
                                toast(ctx, "Submitted. Admin WhatsApp number is not set yet.")
                            } else {
                                openWhatsApp(ctx, config.adminWhatsApp, message)
                            }
                            onDone()
                        } catch (e: Exception) {
                            busy = false
                            toast(ctx, "Could not submit. Your hold may have expired. (${e.localizedMessage})")
                        }
                    }
                }
            },
        )

        TextButton(
            onClick = {
                scope.launch {
                    try {
                        Repo.releaseHold(slot.id)
                    } catch (e: Exception) {
                        // ignore: the hold simply expires on its own
                    }
                    onBack()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Release this slot", color = Danger) }
    }
}

@Composable
private fun PriceRow(label: String, value: String, color: Color = Color.White, big: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), color = if (big) Color.White else Muted, fontSize = if (big) 17.sp else 14.sp)
        Text(value, color = color, fontSize = if (big) 20.sp else 14.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Medium)
    }
}

// =============================================================================
// My bookings
// =============================================================================

@Composable
private fun MyBookingsTab(user: UserProfile) {
    val payments by remember(user.uid) { Repo.myPaymentsFlow(user.uid) }.collectAsState(initial = emptyList())
    val sorted = payments.sortedByDescending { it.createdAt }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("My bookings") }
        if (sorted.isEmpty()) {
            item { Text("No bookings yet. Pick a slot on the Book tab.", color = Muted) }
        }
        items(sorted) { p -> BookingCard(p) }
    }
}

@Composable
private fun BookingCard(p: Payment) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(prettyDate(p.date), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("${slotTimes(p.slotNo)}${slotNote(p.slotNo)}", color = Muted, fontSize = 14.sp)
            }
            when (p.status) {
                "confirmed" -> StatusBadge("Confirmed", Green)
                "cancelled" -> StatusBadge("Cancelled", Danger)
                else -> StatusBadge("Waiting for admin", Blue)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Paid: Tk ${p.payable} (${p.method})  •  TrxID ${p.trxId}", color = Muted, fontSize = 13.sp)
        if (p.status == "pending") {
            Text(
                "Your slot is reserved until the admin checks your payment.",
                color = Blue,
                fontSize = 13.sp,
            )
        }
        if (p.status == "confirmed") {
            Text("+$BONUS_COINS bonus coins earned", color = Green, fontSize = 13.sp)
        }
    }
}

// =============================================================================
// Account
// =============================================================================

@Composable
private fun AccountTab(user: UserProfile, config: TurfConfig) {
    val ctx = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("Account")
        AppCard {
            Text(user.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(user.phone, color = Muted, fontSize = 15.sp)
        }
        AppCard {
            Text("Bonus coins", color = Muted, fontSize = 14.sp)
            Text("${user.coins}", color = Amber, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "You earn $BONUS_COINS coins (Tk $BONUS_COINS) on every confirmed booking. Use them to reduce your next payment.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        OutlinedButton(
            onClick = { openMaps(ctx, config.lat, config.lng) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("📍 Directions to ${config.name}", color = Blue) }
        if (config.adminWhatsApp.isNotBlank()) {
            OutlinedButton(
                onClick = { openWhatsApp(ctx, config.adminWhatsApp, "Hello, I need help with my turf booking.") },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Contact admin on WhatsApp", color = Green) }
        }
        OutlinedButton(
            onClick = { Repo.logout() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Log out", color = Danger) }
    }
}
