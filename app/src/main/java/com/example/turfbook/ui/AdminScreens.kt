package com.example.turfbook.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.turfbook.data.COMPANY_FEE
import com.example.turfbook.data.DayType
import com.example.turfbook.data.Payment
import com.example.turfbook.data.Repo
import com.example.turfbook.data.SERVICE_FEE
import com.example.turfbook.data.TurfConfig
import com.example.turfbook.data.UserProfile
import com.example.turfbook.data.defaultPrices
import com.example.turfbook.data.priceKey
import kotlinx.coroutines.launch

// =============================================================================
// Admin root
// =============================================================================

@Composable
fun AdminApp(user: UserProfile, config: TurfConfig) {
    var tab by remember { mutableIntStateOf(0) }
    val pending by remember { Repo.paymentsByStatus("pending") }.collectAsState(initial = emptyList())

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Surface1) {
                val items = listOf(
                    "📥" to "Requests${if (pending.isNotEmpty()) " (${pending.size})" else ""}",
                    "⏱" to "Holds",
                    "✅" to "Bookings",
                    "👥" to "Users",
                    "⚙" to "Settings",
                )
                items.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 20.sp) },
                        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> RequestsTab(pending)
                1 -> HoldsTab()
                2 -> BookingsTab()
                3 -> UsersTab()
                else -> SettingsTab(config)
            }
        }
    }
}

// =============================================================================
// Requests: payments waiting for confirmation
// =============================================================================

@Composable
private fun RequestsTab(pending: List<Payment>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cancelTarget by remember { mutableStateOf<Payment?>(null) }
    val sorted = pending.sortedBy { it.createdAt }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Payment requests") }
        item {
            Text(
                "Check each TrxID and amount in your bKash / Nagad / Rocket account before confirming.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        if (sorted.isEmpty()) {
            item { Text("No pending requests right now.", color = Muted) }
        }
        items(sorted) { p ->
            AppCard {
                Text("${p.userName}  •  ${p.phone}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(slotWhen(p.date, p.slotNo), color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Text("Expected: Tk ${p.payable} via ${p.method}", color = Amber, fontWeight = FontWeight.SemiBold)
                Text("TrxID: ${p.trxId}", color = Color.White, fontSize = 15.sp)
                Text("Sent from: ${p.senderNumber}", color = Muted, fontSize = 13.sp)
                if (p.coinsUsed > 0L) {
                    Text("Coins used: ${p.coinsUsed} (Tk ${p.price + SERVICE_FEE} total)", color = Muted, fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    Repo.confirmPayment(p)
                                    toast(ctx, "Booking confirmed")
                                } catch (e: Exception) {
                                    toast(ctx, "Failed: ${e.localizedMessage}")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color(0xFF04210F)),
                    ) { Text("Confirm", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { cancelTarget = p },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Cancel", color = Danger, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    cancelTarget?.let { p ->
        ConfirmDialog(
            title = "Cancel this booking?",
            text = "${p.userName} — ${slotWhen(p.date, p.slotNo)}. The slot becomes free again.",
            onDismiss = { cancelTarget = null },
            onConfirm = {
                cancelTarget = null
                scope.launch {
                    try {
                        Repo.cancelPayment(p)
                        toast(ctx, "Booking cancelled")
                    } catch (e: Exception) {
                        toast(ctx, "Failed: ${e.localizedMessage}")
                    }
                }
            },
        )
    }
}

@Composable
private fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Yes", color = Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("No") } },
    )
}

// =============================================================================
// Holds: reject fake holds
// =============================================================================

@Composable
private fun HoldsTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val holds by remember { Repo.heldSlotsFlow() }.collectAsState(initial = emptyList())
    val users by remember { Repo.usersFlow() }.collectAsState(initial = emptyList())
    val now by rememberNow(1000L)
    val live = holds.filter { it.holdExpiresAt > now }.sortedBy { it.holdExpiresAt }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Active holds") }
        item {
            Text(
                "Customers who started a booking but have not paid yet. Reject a hold if you think it is fake — you can also block the user from the Users tab.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        if (live.isEmpty()) {
            item { Text("No active holds.", color = Muted) }
        }
        items(live) { s ->
            val owner = users.firstOrNull { it.uid == s.uid }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(owner?.name ?: "Unknown user", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(owner?.phone ?: "", color = Muted, fontSize = 13.sp)
                        Text(slotWhen(s.date, s.slotNo), color = Muted, fontSize = 14.sp)
                    }
                    StatusBadge(formatCountdown(s.holdExpiresAt - now), Amber)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                Repo.rejectHold(s.id)
                                toast(ctx, "Hold rejected")
                            } catch (e: Exception) {
                                toast(ctx, "Failed: ${e.localizedMessage}")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Reject hold", color = Danger, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// =============================================================================
// Bookings: confirmed list + income summary
// =============================================================================

@Composable
private fun BookingsTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val confirmed by remember { Repo.paymentsByStatus("confirmed") }.collectAsState(initial = emptyList())
    var cancelTarget by remember { mutableStateOf<Payment?>(null) }

    val sorted = confirmed.sortedWith(compareByDescending<Payment> { it.date }.thenByDescending { it.slotNo })
    val n = confirmed.size.toLong()
    val cash = confirmed.sumOf { it.payable }
    val turfPrices = confirmed.sumOf { it.price }
    val serviceIncome = n * SERVICE_FEE
    val companyIncome = n * COMPANY_FEE
    val gross = serviceIncome + companyIncome
    val bonusCost = n * BONUS_COINS
    val net = gross - bonusCost
    val turfShare = turfPrices - companyIncome

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Income") }
        item {
            AppCard {
                IncomeRow("Confirmed bookings", "$n")
                IncomeRow("Cash received from customers", "Tk $cash")
                IncomeRow("Customer service fee (Tk $SERVICE_FEE each)", "Tk $serviceIncome")
                IncomeRow("Turf company fee (Tk $COMPANY_FEE each)", "Tk $companyIncome")
                IncomeRow("Gross income", "Tk $gross", Green)
                IncomeRow("Bonus coins issued (Tk $BONUS_COINS each)", "− Tk $bonusCost")
                IncomeRow("Net income", "Tk $net", Amber, bold = true)
                Spacer(Modifier.height(8.dp))
                IncomeRow("Turf owner's share (prices − company fee)", "Tk $turfShare")
                Text(
                    "Coins customers spend reduce the cash they pay; that amount comes out of your income.",
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
        }
        item { SectionTitle("Confirmed bookings") }
        if (sorted.isEmpty()) {
            item { Text("Nothing confirmed yet.", color = Muted) }
        }
        items(sorted) { p ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(slotWhen(p.date, p.slotNo), color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${p.userName}  •  ${p.phone}", color = Muted, fontSize = 13.sp)
                        Text("Tk ${p.payable} • TrxID ${p.trxId}", color = Muted, fontSize = 13.sp)
                    }
                    TextButton(onClick = { cancelTarget = p }) { Text("Cancel", color = Danger) }
                }
            }
        }
    }

    cancelTarget?.let { p ->
        ConfirmDialog(
            title = "Cancel confirmed booking?",
            text = "${p.userName} — ${slotWhen(p.date, p.slotNo)}. The slot is freed and the bonus coins are taken back. Refund the customer yourself if they paid.",
            onDismiss = { cancelTarget = null },
            onConfirm = {
                cancelTarget = null
                scope.launch {
                    try {
                        Repo.cancelPayment(p)
                        toast(ctx, "Booking cancelled")
                    } catch (e: Exception) {
                        toast(ctx, "Failed: ${e.localizedMessage}")
                    }
                }
            },
        )
    }
}

@Composable
private fun IncomeRow(label: String, value: String, color: Color = Color.White, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1f), color = Muted, fontSize = 13.sp)
        Text(value, color = color, fontSize = 14.sp, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium)
    }
}

// =============================================================================
// Users: approve / block
// =============================================================================

@Composable
private fun UsersTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val users by remember { Repo.usersFlow() }.collectAsState(initial = emptyList())
    val customers = users.filter { it.role != "admin" }
        .sortedWith(compareBy<UserProfile> { if (it.status == "pending") 0 else 1 }.thenBy { it.name.lowercase() })

    fun setStatus(uid: String, status: String) {
        scope.launch {
            try {
                Repo.setUserStatus(uid, status)
            } catch (e: Exception) {
                toast(ctx, "Failed: ${e.localizedMessage}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Customers") }
        item {
            Text(
                "Check the phone and NID, then approve. Approved customers can book slots.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        if (customers.isEmpty()) {
            item { Text("No customers yet.", color = Muted) }
        }
        items(customers) { u ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(u.phone, color = Muted, fontSize = 14.sp)
                        Text("NID: ${u.nid}", color = Muted, fontSize = 13.sp)
                        Text("Coins: ${u.coins}", color = Muted, fontSize = 13.sp)
                    }
                    when (u.status) {
                        "approved" -> StatusBadge("Approved", Green)
                        "blocked" -> StatusBadge("Blocked", Danger)
                        else -> StatusBadge("Pending", Amber)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (u.status != "approved") {
                        Button(
                            onClick = { setStatus(u.uid, "approved") },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color(0xFF04210F)),
                        ) { Text(if (u.status == "blocked") "Unblock" else "Approve", fontWeight = FontWeight.Bold) }
                    }
                    if (u.status != "blocked") {
                        OutlinedButton(
                            onClick = { setStatus(u.uid, "blocked") },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("Block", color = Danger, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Settings: turf info, contact numbers, price table
// =============================================================================

@Composable
private fun SettingsTab(config: TurfConfig) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(config) { mutableStateOf(config.name) }
    var address by remember(config) { mutableStateOf(config.address) }
    var facilities by remember(config) { mutableStateOf(config.facilities.joinToString(", ")) }
    var whatsapp by remember(config) { mutableStateOf(config.adminWhatsApp) }
    var payNumber by remember(config) { mutableStateOf(config.payNumber) }
    val priceText = remember(config) {
        mutableStateMapOf<String, String>().apply {
            for (t in DayType.values()) {
                for (b in Band.values()) {
                    val k = priceKey(t, b)
                    put(k, (config.prices[k] ?: defaultPrices()[k] ?: 0L).toString())
                }
            }
        }
    }
    var saving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("Turf settings")
        AppCard {
            SettingField("Turf name", name) { name = it }
            SettingField("Address", address) { address = it }
            SettingField("Facilities (comma separated)", facilities) { facilities = it }
        }
        AppCard {
            Text("Contact & payment", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            SettingField("Admin WhatsApp (e.g. 8801XXXXXXXXX)", whatsapp, KeyboardType.Phone) { whatsapp = it.filter { c -> c.isDigit() }.take(13) }
            SettingField("bKash / Nagad number customers send money to", payNumber, KeyboardType.Phone) { payNumber = it.filter { c -> c.isDigit() }.take(13) }
        }
        AppCard {
            Text("Prices (Tk per 90-minute slot)", color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                Band.values().joinToString("  •  ") { "${it.label}: ${it.hint}" },
                color = Muted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            for (t in DayType.values()) {
                Text(
                    t.label,
                    color = Green,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (b in Band.values()) {
                        val k = priceKey(t, b)
                        OutlinedTextField(
                            value = priceText[k] ?: "",
                            onValueChange = { v -> priceText[k] = v.filter { c -> c.isDigit() }.take(6) },
                            label = { Text(b.label, fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }
        }

        BigButton(text = "Save settings", busy = saving) {
            val prices = HashMap<String, Long>()
            for (t in DayType.values()) {
                for (b in Band.values()) {
                    val k = priceKey(t, b)
                    prices[k] = priceText[k]?.toLongOrNull() ?: 0L
                }
            }
            val newConfig = config.copy(
                name = name.trim().ifBlank { "Ground Alpha" },
                address = address.trim(),
                facilities = facilities.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                adminWhatsApp = whatsapp.trim(),
                payNumber = payNumber.trim(),
                prices = prices,
            )
            scope.launch {
                saving = true
                try {
                    Repo.saveConfig(newConfig)
                    toast(ctx, "Settings saved")
                } catch (e: Exception) {
                    toast(ctx, "Failed: ${e.localizedMessage}")
                } finally {
                    saving = false
                }
            }
        }

        OutlinedButton(
            onClick = { Repo.logout() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) { Text("Log out", color = Danger) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingField(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
    )
}
