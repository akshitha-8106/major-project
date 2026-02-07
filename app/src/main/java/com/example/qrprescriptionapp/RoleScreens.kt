package com.example.qrprescriptionapp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp




// -------------------------------------------------------
// Helper to generate QR Bitmap
// -------------------------------------------------------
fun generateQrBitmap(data: String, size: Int): Bitmap {
    val writer = QRCodeWriter()
    val bitMatrix = writer.encode(data, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
        }
    }
    return bmp
}

// -------------------------------------------------------
// Save encrypted prescription to patient Firestore
// -------------------------------------------------------
fun saveEncryptedForPatient(
    db: FirebaseFirestore,
    doctorUid: String,
    patientId: String,
    payload: String,
    onSuccess: () -> Unit,
    onError: (Exception) -> Unit
) {
    db.collection("patient_ids").document(patientId).get()
        .addOnSuccessListener { doc ->
            val patientUid = doc.getString("uid")
            if (patientUid.isNullOrBlank()) {
                onError(IllegalArgumentException("Invalid Patient ID"))
                return@addOnSuccessListener
            }

            val data = mapOf(
                "patientUid" to patientUid,
                "doctorUid" to doctorUid,
                "patientId" to patientId,
                "encrypted" to payload,
                "createdAt" to FieldValue.serverTimestamp()
            )

            db.collection("prescriptions").add(data)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener(onError)
        }
        .addOnFailureListener(onError)
}

// -------------------------------------------------------
// Doctor Home Screen
// -------------------------------------------------------
@Composable
fun DoctorHome(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val doctorUid = auth.currentUser?.uid
    var patientId by remember { mutableStateOf("") }
    var diagnosis by remember { mutableStateOf("") }
    var medications by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showQr by remember { mutableStateOf(false) }

    if (doctorUid == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Not logged in")
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Doctor Home", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onLogout) { Text("Logout") }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = patientId,
            onValueChange = { patientId = it.trim().uppercase() },
            label = { Text("Patient ID (e.g., P-XXXX)") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = diagnosis,
            onValueChange = { diagnosis = it },
            label = { Text("Diagnosis") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = medications,
            onValueChange = { medications = it },
            label = { Text("Medications (one per line)") },
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
        )

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (optional)") },
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
        )

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (patientId.isBlank() || diagnosis.isBlank()) {
                    Toast.makeText(context, "Enter Patient ID & Diagnosis", Toast.LENGTH_SHORT).show()
                    return@Button
                }

                val plain = JSONObject().apply {
                    put("patientId", patientId)
                    put("doctorUid", doctorUid)
                    put("diagnosis", diagnosis)
                    put("medications", medications)
                    put("notes", notes)
                    put("ts", System.currentTimeMillis())
                }.toString()

                val payload = Crypto.encryptToQrPayload(plain, passphrase = patientId)

                saveEncryptedForPatient(
                    db, doctorUid, patientId, payload,
                    onSuccess = {
                        Toast.makeText(context, "Sent to patient!", Toast.LENGTH_SHORT).show()
                        qrBitmap = generateQrBitmap(payload, 900)
                        showQr = true
                    },
                    onError = { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show() }
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Encrypt & Send Prescription")
        }
    }

    if (showQr && qrBitmap != null) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            confirmButton = { TextButton(onClick = { showQr = false }) { Text("Close") } },
            title = { Text("Encrypted Prescription QR") },
            text = {
                Image(
                    bitmap = qrBitmap!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                )
            }
        )
    }
}

// -------------------------------------------------------
// Patient Home Screen
// -------------------------------------------------------
@Composable
fun PatientHome(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    onLogout: () -> Unit = {}
) {
    val uid = auth.currentUser?.uid
    val context = LocalContext.current
    var patientId by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(uid) {
        if (uid != null) {
            ensurePatientId(
                db, uid,
                onSuccess = { patientId = it; loading = false },
                onError = { loading = false }
            )
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Patient Home", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onLogout) { Text("Logout") }
        }

        Spacer(Modifier.height(12.dp))
        Text("Your Patient ID:")
        Text(patientId ?: "Loading...", style = MaterialTheme.typography.headlineSmall)

        Spacer(Modifier.height(12.dp))
        if (patientId != null) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            Button(
                onClick = {
                    cm.setPrimaryClip(ClipData.newPlainText("Patient ID", patientId!!))
                    Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Copy Patient ID") }
        }

        Spacer(Modifier.height(24.dp))
        Divider()
        Spacer(Modifier.height(12.dp))
        Text("My Prescriptions", style = MaterialTheme.typography.titleMedium)

        if (loading) Text("Loading...") else PatientPrescriptionsList(uid ?: "", patientId)
    }
}

// -------------------------------------------------------
// Patient Prescription List (Decrypt + QR Display)
// -------------------------------------------------------
@Composable
fun PatientPrescriptionsList(
    uid: String,
    patientIdForPassphrase: String?,
    db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    data class Item(val id: String, val encrypted: String, val ts: com.google.firebase.Timestamp?)
    val context = LocalContext.current

    var items by remember { mutableStateOf(listOf<Item>()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(uid) {
        db.collection("prescriptions")
            .whereEqualTo("patientUid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                items = snap.documents.mapNotNull {
                    val enc = it.getString("encrypted") ?: return@mapNotNull null
                    Item(it.id, enc, it.getTimestamp("createdAt"))
                }
                loading = false
            }
    }

    if (loading) {
        Text("Loading prescriptions...")
        return
    }

    if (items.isEmpty()) {
        Text("No prescriptions yet.")
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items.size) { i ->
            val it = items[i]
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    val date = it.ts?.toDate()?.let { d ->
                        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(d)
                    } ?: "—"
                    Text("Date: $date")

                    Spacer(Modifier.height(6.dp))

                    var showDetails by remember { mutableStateOf(false) }
                    var decryptedText by remember { mutableStateOf("") }
                    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

                    TextButton(onClick = {
                        try {
                            val plain = Crypto.decryptFromQrPayload(it.encrypted, patientIdForPassphrase ?: "")
                            val obj = JSONObject(plain)
                            decryptedText = buildString {
                                appendLine("🩺 Diagnosis: ${obj.optString("diagnosis")}")
                                appendLine("💊 Medications:\n${obj.optString("medications")}")
                                appendLine("🗒 Notes:\n${obj.optString("notes")}")
                                appendLine("🕒 Date: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(obj.optLong("ts"))}")
                            }
                            qrBitmap = generateQrBitmap(it.encrypted, 800)
                            showDetails = true
                        } catch (e: Exception) {
                            Toast.makeText(context, "Decrypt failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }) { Text("Decrypt") }

                    if (showDetails) {
                        AlertDialog(
                            onDismissRequest = { showDetails = false },
                            confirmButton = {
                                TextButton(onClick = { showDetails = false }) { Text("Close") }
                            },
                            title = { Text("Prescription Details") },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = decryptedText,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Text("Show this QR to your pharmacist:")
                                    Spacer(Modifier.height(8.dp))
                                    if (qrBitmap != null) {
                                        Image(
                                            bitmap = qrBitmap!!.asImageBitmap(),
                                            contentDescription = "Prescription QR",
                                            modifier = Modifier
                                                .size(250.dp)
                                                .padding(8.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
// -------------------------------------------------------
// Pharmacist Home Screen – scans QR and decrypts
// -------------------------------------------------------
@Composable
fun PharmacistHome(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val qrResult = remember { mutableStateOf<String?>(null) }

    // 🔹 Launcher to start QR scanner and get result
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val qr = result.data?.getStringExtra("qr")
        if (!qr.isNullOrEmpty()) {
            qrResult.value = qr
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Pharmacist Home", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onLogout) { Text("Logout") }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "Scan the patient's prescription QR to view details.",
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                val intent = Intent(context, QrScannerActivity::class.java)
                launcher.launch(intent)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Open QR Scanner")
        }

        Spacer(Modifier.height(30.dp))

        // 🔹 Show decrypted text if available
        qrResult.value?.let { encrypted ->
            val decrypted = remember(encrypted) {
                try {
                    Crypto.decryptToPlainText(encrypted, "P-LU5MYZJ8") // temporary test, use actual scanned patientId
                } catch (e: Exception) {
                    "Invalid or unreadable QR"
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "Decrypted Prescription:",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = decrypted,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
