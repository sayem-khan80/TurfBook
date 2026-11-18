package com.example.turfbook.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

/** All Firebase access lives here. */
object Repo {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    // ---- Auth -------------------------------------------------------------
    // Customers sign in with phone + password. Firebase needs an email, so we
    // turn the phone number into a private fake email address.
    private fun emailFor(phone: String) = "$phone@turfbook.app"

    fun logout() = auth.signOut()

    suspend fun login(phone: String, password: String) {
        auth.signInWithEmailAndPassword(emailFor(phone), password).await()
    }

    suspend fun register(name: String, phone: String, nid: String, password: String) {
        val result = auth.createUserWithEmailAndPassword(emailFor(phone), password).await()
        val uid = result.user!!.uid
        db.collection("users").document(uid).set(
            mapOf(
                "name" to name,
                "phone" to phone,
                "nid" to nid,
                "status" to "pending",
                "role" to "customer",
                "coins" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    // ---- Live data ----------------------------------------------------------
    private fun Query.live(): Flow<QuerySnapshot> = callbackFlow {
        val reg = addSnapshotListener { snap, err ->
            if (err != null) {
                close(err)
            } else if (snap != null) {
                trySend(snap)
            }
        }
        awaitClose { reg.remove() }
    }

    fun userFlow(uid: String): Flow<UserState> = callbackFlow {
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, err ->
            if (err != null || snap == null) {
                trySend(UserState.Missing)
            } else if (snap.exists()) {
                trySend(UserState.Ready(snap.toUser()))
            } else {
                trySend(UserState.Missing)
            }
        }
        awaitClose { reg.remove() }
    }

    fun configFlow(): Flow<TurfConfig> = callbackFlow {
        val reg = db.collection("config").document("turf").addSnapshotListener { snap, err ->
            if (err == null && snap != null) trySend(snap.toConfig())
        }
        awaitClose { reg.remove() }
    }

    fun slotsFlow(date: String): Flow<List<Slot>> =
        db.collection("slots").whereEqualTo("date", date).live()
            .map { qs -> qs.documents.map { it.toSlot() } }
            .catch { emit(emptyList()) }

    fun myHoldsFlow(uid: String): Flow<List<Slot>> =
        db.collection("slots").whereEqualTo("uid", uid).live()
            .map { qs -> qs.documents.map { it.toSlot() } }
            .catch { emit(emptyList()) }

    fun myPaymentsFlow(uid: String): Flow<List<Payment>> =
        db.collection("payments").whereEqualTo("uid", uid).live()
            .map { qs -> qs.documents.map { it.toPayment() } }
            .catch { emit(emptyList()) }

    fun paymentsByStatus(status: String): Flow<List<Payment>> =
        db.collection("payments").whereEqualTo("status", status).live()
            .map { qs -> qs.documents.map { it.toPayment() } }
            .catch { emit(emptyList()) }

    fun heldSlotsFlow(): Flow<List<Slot>> =
        db.collection("slots").whereEqualTo("status", "held").live()
            .map { qs -> qs.documents.map { it.toSlot() } }
            .catch { emit(emptyList()) }

    fun usersFlow(): Flow<List<UserProfile>> =
        db.collection("users").live()
            .map { qs -> qs.documents.map { it.toUser() } }
            .catch { emit(emptyList()) }

    // ---- Customer actions ---------------------------------------------------
    /** Reserve a slot for HOLD_MINUTES. Fails if somebody else already has it. */
    suspend fun holdSlot(date: String, slotNo: Int, uid: String): Result<Unit> = runCatching {
        val ref = db.collection("slots").document(slotId(date, slotNo))
        db.runTransaction(Transaction.Function<Boolean> { tx ->
            val snap = tx.get(ref)
            val now = System.currentTimeMillis()
            if (snap.exists()) {
                val status = snap.getString("status")
                val expiry = snap.getTimestamp("holdExpiresAt")?.toDate()?.time ?: 0L
                val free = status == "cancelled" || (status == "held" && expiry < now)
                if (!free) throw IllegalStateException("taken")
            }
            tx.set(
                ref,
                mapOf(
                    "date" to date,
                    "slotNo" to slotNo,
                    "uid" to uid,
                    "status" to "held",
                    "holdExpiresAt" to Timestamp(Date(now + HOLD_MINUTES * 60_000L)),
                )
            )
            true
        }).await()
        Unit
    }

    suspend fun releaseHold(slotId: String) {
        db.collection("slots").document(slotId).delete().await()
    }

    /** Customer sent money and entered the TrxID: lock the slot as "pending" for the admin. */
    suspend fun submitPayment(
        slot: Slot,
        user: UserProfile,
        price: Long,
        coinsUsed: Long,
        payable: Long,
        method: String,
        trxId: String,
        senderNumber: String,
    ) {
        val batch = db.batch()
        batch.update(db.collection("slots").document(slot.id), "status", "pending")
        batch.set(
            db.collection("payments").document(),
            mapOf(
                "uid" to user.uid,
                "slotId" to slot.id,
                "date" to slot.date,
                "slotNo" to slot.slotNo,
                "price" to price,
                "serviceFee" to SERVICE_FEE,
                "coinsUsed" to coinsUsed,
                "payable" to payable,
                "method" to method,
                "trxId" to trxId,
                "senderNumber" to senderNumber,
                "status" to "pending",
                "userName" to user.name,
                "phone" to user.phone,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        )
        if (coinsUsed > 0L) {
            batch.update(db.collection("users").document(user.uid), "coins", FieldValue.increment(-coinsUsed))
        }
        batch.commit().await()
    }

    // ---- Admin actions ------------------------------------------------------
    suspend fun confirmPayment(p: Payment) {
        val batch = db.batch()
        batch.update(db.collection("slots").document(p.slotId), "status", "confirmed")
        batch.update(db.collection("payments").document(p.id), "status", "confirmed")
        batch.update(db.collection("users").document(p.uid), "coins", FieldValue.increment(BONUS_COINS))
        batch.commit().await()
    }

    /** Cancel a pending or confirmed booking. Refunds spent coins (and takes back the bonus if it was confirmed). */
    suspend fun cancelPayment(p: Payment) {
        val delta = p.coinsUsed - (if (p.status == "confirmed") BONUS_COINS else 0L)
        val batch = db.batch()
        batch.update(db.collection("slots").document(p.slotId), "status", "cancelled")
        batch.update(db.collection("payments").document(p.id), "status", "cancelled")
        if (delta != 0L) {
            batch.update(db.collection("users").document(p.uid), "coins", FieldValue.increment(delta))
        }
        batch.commit().await()
    }

    suspend fun rejectHold(slotId: String) {
        db.collection("slots").document(slotId).update("status", "cancelled").await()
    }

    suspend fun setUserStatus(uid: String, status: String) {
        db.collection("users").document(uid).update("status", status).await()
    }

    suspend fun saveConfig(config: TurfConfig) {
        db.collection("config").document("turf").set(config.toMap()).await()
    }
}
