package com.example.qrprescriptionapp

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom

object PatientIdGenerator {
    private val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // avoid confusing chars
    private val rng = SecureRandom()

    fun newId(): String {
        val sb = StringBuilder("P-")
        repeat(8) { sb.append(alphabet[rng.nextInt(alphabet.length)]) }
        return sb.toString()
    }
}

/**
 * Ensures the user has a single, permanent Patient ID.
 * 1️⃣ If already stored in users/{uid}.patientId — reuses it.
 * 2️⃣ Else, generates new one, saves in both patient_ids/{id} and users/{uid}.
 */
fun ensurePatientId(
    db: FirebaseFirestore,
    uid: String,
    onSuccess: (String) -> Unit,
    onError: (Exception) -> Unit
) {
    val usersRef = db.collection("users").document(uid)

    usersRef.get().addOnSuccessListener { snap ->
        val existing = snap.getString("patientId")
        if (!existing.isNullOrBlank()) {
            onSuccess(existing)
            return@addOnSuccessListener
        }

        fun attempt(tries: Int) {
            val candidate = PatientIdGenerator.newId()
            val pidRef = db.collection("patient_ids").document(candidate)

            db.runTransaction { txn ->
                val pidDoc = txn.get(pidRef)
                if (pidDoc.exists()) throw IllegalStateException("collision")
                txn.set(pidRef, mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                txn.set(usersRef, mapOf("patientId" to candidate), SetOptions.merge())
                candidate
            }.addOnSuccessListener { onSuccess(it) }
                .addOnFailureListener { e ->
                    if (tries < 5) attempt(tries + 1) else onError(e)
                }
        }

        attempt(0)
    }.addOnFailureListener(onError)
}
