package com.example.turfbook.data

import com.google.firebase.firestore.DocumentSnapshot
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

// ---- Business rules (change here) ----------------------------------------
const val SERVICE_FEE = 20L      // extra Tk added to every customer booking
const val COMPANY_FEE = 20L      // Tk taken from the turf company's share per booking
const val BONUS_COINS = 5L       // coins earned per confirmed booking (1 coin = 1 Tk)
const val HOLD_MINUTES = 5L      // how long a held slot is reserved
const val DAY_START_HOUR = 6     // the turf's "day" runs from 6 AM until 6 AM next morning

/** Time-of-day price group, exactly as on the Ground Alpha slot poster. */
enum class Band(val label: String, val hint: String) {
    DAY("Day", "6:00 AM – 3:50 PM"),
    EVENING("Evening", "4:00 PM – 12:10 AM"),
    LATE("Late night", "12:20 AM – 5:10 AM"),
}

/** Day-of-week price group: Sun–Wed are weekdays, Thu–Sat are weekend. */
enum class DayType(val label: String) {
    WEEKDAY("Sun – Wed"),
    WEEKEND("Thu – Sat"),
}

fun dayTypeOf(date: LocalDate): DayType = when (date.dayOfWeek) {
    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY -> DayType.WEEKEND
    else -> DayType.WEEKDAY
}

/**
 * One bookable slot. Times are minutes after midnight of the turf's "business day".
 * Slots after midnight have startMin >= 1440 (e.g. 12:20 AM = 1460).
 */
data class SlotDef(val no: Int, val startMin: Int, val endMin: Int, val band: Band)

val SLOT_DEFS = listOf(
    SlotDef(0, 360, 450, Band.DAY),        //  6:00 AM –  7:30 AM
    SlotDef(1, 460, 550, Band.DAY),        //  7:40 AM –  9:10 AM
    SlotDef(2, 560, 650, Band.DAY),        //  9:20 AM – 10:50 AM
    SlotDef(3, 660, 750, Band.DAY),        // 11:00 AM – 12:30 PM
    SlotDef(4, 760, 850, Band.DAY),        // 12:40 PM –  2:10 PM
    SlotDef(5, 860, 950, Band.DAY),        //  2:20 PM –  3:50 PM
    SlotDef(6, 960, 1050, Band.EVENING),   //  4:00 PM –  5:30 PM
    SlotDef(7, 1060, 1150, Band.EVENING),  //  5:40 PM –  7:10 PM
    SlotDef(8, 1160, 1250, Band.EVENING),  //  7:20 PM –  8:50 PM
    SlotDef(9, 1260, 1350, Band.EVENING),  //  9:00 PM – 10:30 PM
    SlotDef(10, 1360, 1450, Band.EVENING), // 10:40 PM – 12:10 AM
    SlotDef(11, 1460, 1550, Band.LATE),    // 12:20 AM –  1:50 AM
    SlotDef(12, 1560, 1650, Band.LATE),    //  2:00 AM –  3:30 AM
    SlotDef(13, 1660, 1750, Band.LATE),    //  3:40 AM –  5:10 AM
)

fun priceKey(type: DayType, band: Band): String = "${type.name}_${band.name}"

fun defaultPrices(): Map<String, Long> = mapOf(
    priceKey(DayType.WEEKDAY, Band.DAY) to 2800L,
    priceKey(DayType.WEEKDAY, Band.EVENING) to 4000L,
    priceKey(DayType.WEEKDAY, Band.LATE) to 3500L,
    priceKey(DayType.WEEKEND, Band.DAY) to 3300L,
    priceKey(DayType.WEEKEND, Band.EVENING) to 4500L,
    priceKey(DayType.WEEKEND, Band.LATE) to 4000L,
)

/** Today's date for the turf. Between midnight and 6 AM we are still on the previous business day. */
fun businessToday(): LocalDate {
    val now = LocalDateTime.now()
    return if (now.hour < DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()
}

fun slotStartMillis(date: LocalDate, slotNo: Int): Long =
    date.atStartOfDay(ZoneId.systemDefault())
        .plusMinutes(SLOT_DEFS[slotNo].startMin.toLong())
        .toInstant()
        .toEpochMilli()

// ---- Models ---------------------------------------------------------------
data class TurfConfig(
    val name: String = "Ground Alpha",
    val address: String = "Hassem Road, Dhaka",
    val facilities: List<String> = emptyList(),
    val lat: Double = 23.6990159,
    val lng: Double = 90.4618687,
    val adminWhatsApp: String = "",
    val payNumber: String = "",
    val prices: Map<String, Long> = defaultPrices(),
)

fun priceFor(config: TurfConfig, date: LocalDate, slotNo: Int): Long {
    val key = priceKey(dayTypeOf(date), SLOT_DEFS[slotNo].band)
    return config.prices[key] ?: defaultPrices().getValue(key)
}

data class UserProfile(
    val uid: String,
    val name: String,
    val phone: String,
    val nid: String,
    val status: String,   // pending | approved | blocked
    val role: String,     // customer | admin
    val coins: Long,
)

sealed interface UserState {
    data object Loading : UserState
    data object Missing : UserState
    data class Ready(val user: UserProfile) : UserState
}

data class Slot(
    val id: String,
    val date: String,
    val slotNo: Int,
    val uid: String,
    val status: String,        // held | pending | confirmed | cancelled
    val holdExpiresAt: Long,
)

fun slotId(date: String, slotNo: Int): String = "${date}_$slotNo"

data class Payment(
    val id: String,
    val uid: String,
    val slotId: String,
    val date: String,
    val slotNo: Int,
    val price: Long,
    val serviceFee: Long,
    val coinsUsed: Long,
    val payable: Long,
    val method: String,
    val trxId: String,
    val senderNumber: String,
    val status: String,        // pending | confirmed | cancelled
    val userName: String,
    val phone: String,
    val createdAt: Long,
)

// ---- Firestore mapping ----------------------------------------------------
fun DocumentSnapshot.toUser() = UserProfile(
    uid = id,
    name = getString("name") ?: "",
    phone = getString("phone") ?: "",
    nid = getString("nid") ?: "",
    status = getString("status") ?: "pending",
    role = getString("role") ?: "customer",
    coins = getLong("coins") ?: 0L,
)

fun DocumentSnapshot.toSlot() = Slot(
    id = id,
    date = getString("date") ?: "",
    slotNo = (getLong("slotNo") ?: 0L).toInt(),
    uid = getString("uid") ?: "",
    status = getString("status") ?: "",
    holdExpiresAt = getTimestamp("holdExpiresAt")?.toDate()?.time ?: 0L,
)

fun DocumentSnapshot.toPayment() = Payment(
    id = id,
    uid = getString("uid") ?: "",
    slotId = getString("slotId") ?: "",
    date = getString("date") ?: "",
    slotNo = (getLong("slotNo") ?: 0L).toInt(),
    price = getLong("price") ?: 0L,
    serviceFee = getLong("serviceFee") ?: 0L,
    coinsUsed = getLong("coinsUsed") ?: 0L,
    payable = getLong("payable") ?: 0L,
    method = getString("method") ?: "",
    trxId = getString("trxId") ?: "",
    senderNumber = getString("senderNumber") ?: "",
    status = getString("status") ?: "",
    userName = getString("userName") ?: "",
    phone = getString("phone") ?: "",
    createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
)

fun DocumentSnapshot.toConfig(): TurfConfig {
    if (!exists()) return TurfConfig()
    val base = TurfConfig()
    val rawPrices = get("prices") as? Map<*, *>
    val prices = HashMap<String, Long>(defaultPrices())
    rawPrices?.forEach { (k, v) ->
        if (k is String && v is Number) prices[k] = v.toLong()
    }
    val facilities = (get("facilities") as? List<*>)?.filterIsInstance<String>() ?: base.facilities
    return TurfConfig(
        name = getString("name") ?: base.name,
        address = getString("address") ?: base.address,
        facilities = facilities,
        lat = getDouble("lat") ?: base.lat,
        lng = getDouble("lng") ?: base.lng,
        adminWhatsApp = getString("adminWhatsApp") ?: "",
        payNumber = getString("payNumber") ?: "",
        prices = prices,
    )
}

fun TurfConfig.toMap(): Map<String, Any> = mapOf(
    "name" to name,
    "address" to address,
    "facilities" to facilities,
    "lat" to lat,
    "lng" to lng,
    "adminWhatsApp" to adminWhatsApp,
    "payNumber" to payNumber,
    "prices" to prices,
)
