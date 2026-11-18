package com.example.turfbook.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.turfbook.data.SLOT_DEFS
import kotlinx.coroutines.delay
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// ---- Small reusable UI pieces ------------------------------------------------

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface1),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun StatusBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun AppChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Green else Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF04210F) else Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )
    }
}

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    color: Color = Green,
    textColor: Color = Color(0xFF04210F),
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = textColor)
        } else {
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
}

/** Current time in millis, refreshed every [intervalMs]. */
@Composable
fun rememberNow(intervalMs: Long = 1000L): State<Long> =
    produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(intervalMs)
        }
    }

// ---- Helpers ------------------------------------------------------------------

fun toast(ctx: Context, message: String) {
    Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
}

/** Minutes after midnight -> "7:40 AM". Uses Locale.US so digits stay 0-9 on phones set to Bangla. */
fun minLabel(totalMin: Int): String {
    val m = totalMin % 1440
    val h24 = m / 60
    val mm = m % 60
    val suffix = if (h24 < 12) "AM" else "PM"
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    return String.format(Locale.US, "%d:%02d %s", h12, mm, suffix)
}

fun slotTimes(slotNo: Int): String {
    val d = SLOT_DEFS[slotNo]
    return "${minLabel(d.startMin)} – ${minLabel(d.endMin)}"
}

/** Slots after midnight belong to the previous evening's booking day; say so clearly. */
fun slotNote(slotNo: Int): String =
    if (SLOT_DEFS[slotNo].startMin >= 1440) " (after midnight)" else ""

fun slotWhen(date: String, slotNo: Int): String =
    "${prettyDate(date)} • ${slotTimes(slotNo)}${slotNote(slotNo)}"

fun openMaps(ctx: Context, lat: Double, lng: Double) {
    val url = "https://www.google.com/maps/search/?api=1&query=$lat,$lng"
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        toast(ctx, "Could not open Maps")
    }
}

fun prettyDate(date: String): String {
    val d = LocalDate.parse(date)
    val dow = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    val month = d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    return "$dow, ${d.dayOfMonth} $month"
}

fun formatCountdown(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

/** Opens a WhatsApp chat with a ready-typed message. Accepts 01XXXXXXXXX or 8801XXXXXXXXX. */
fun openWhatsApp(ctx: Context, number: String, text: String) {
    var digits = number.filter { it.isDigit() }
    if (digits.startsWith("0")) digits = "88$digits"
    val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    val url = "https://wa.me/$digits?text=$encoded"
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        toast(ctx, "Could not open WhatsApp")
    }
}
