package com.example.qrprescriptionapp

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun AuthScreen(
    auth: FirebaseAuth = FirebaseAuth.getInstance(),
    db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("patient") }             // default role
    var isLogin by remember { mutableStateOf(true) }               // login/register toggle
    var loggedInRole by remember { mutableStateOf<String?>(null) } // logged in role
    val context = LocalContext.current

    // Auto-login check
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { snap ->
                    val r = snap.getString("role")
                    loggedInRole = r
                    if (r == "patient") {
                        ensurePatientId(db, uid, onSuccess = {}, onError = {})
                    }
                }
        }
    }

    // If logged in, show their role home screen
    loggedInRole?.let {
        when (it) {
            "doctor" -> DoctorHome(onLogout = {
                auth.signOut()
                loggedInRole = null
            })
            "patient" -> PatientHome(onLogout = {
                auth.signOut()
                loggedInRole = null
            })
            "pharmacist" -> PharmacistHome(onLogout = {
                auth.signOut()
                loggedInRole = null
            })
            else -> Text("Unknown role: $it")
        }
        return
    }

    // Login/Register screen
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center
    ) {
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        if (!isLogin) {
            Spacer(Modifier.height(12.dp))
            Text("Select Role")
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                listOf("doctor", "patient", "pharmacist").forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = role == r, onClick = { role = r })
                        Spacer(Modifier.width(4.dp))
                        Text(r.replaceFirstChar { it.uppercase() })
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                val e = email.trim()
                val p = password

                if (isLogin) {
                    // LOGIN
                    auth.signInWithEmailAndPassword(e, p)
                        .addOnCompleteListener { t ->
                            if (t.isSuccessful) {
                                val uid = t.result?.user?.uid
                                if (uid != null) {
                                    db.collection("users").document(uid).get()
                                        .addOnSuccessListener { snap ->
                                            val r = snap.getString("role")
                                            loggedInRole = r
                                            if (r == "patient") {
                                                ensurePatientId(db, uid, {}, {})
                                            }
                                            Toast.makeText(context, "Login success", Toast.LENGTH_SHORT).show()
                                        }
                                        .addOnFailureListener {
                                            Toast.makeText(context, "Could not fetch role", Toast.LENGTH_LONG).show()
                                        }
                                }
                            } else {
                                Toast.makeText(context, t.exception?.message ?: "Login failed", Toast.LENGTH_LONG).show()
                            }
                        }
                } else {
                    // REGISTER
                    auth.createUserWithEmailAndPassword(e, p)
                        .addOnCompleteListener { t ->
                            if (t.isSuccessful) {
                                val uid = t.result?.user?.uid ?: return@addOnCompleteListener

                                val data = mapOf("email" to e, "role" to role)
                                db.collection("users").document(uid).set(data)
                                    .addOnSuccessListener {
                                        if (role == "patient") {
                                            ensurePatientId(db, uid, {}, {})
                                        }
                                        loggedInRole = role
                                        Toast.makeText(context, "Registered!", Toast.LENGTH_SHORT).show()
                                    }
                                    .addOnFailureListener {
                                        Toast.makeText(context, "Failed to store role", Toast.LENGTH_LONG).show()
                                    }
                            } else {
                                Toast.makeText(context, t.exception?.message ?: "Register failed", Toast.LENGTH_LONG).show()
                            }
                        }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isLogin) "Login" else "Register")
        }

        TextButton(
            onClick = { isLogin = !isLogin },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isLogin) "No account? Register" else "Already have an account? Login")
        }
    }
}
