package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.SignInButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

class Login : BaseActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var cbShowPassword: CheckBox
    private lateinit var btnLogin: Button
    private lateinit var btnSignup: Button
    private lateinit var txtForgot: TextView
    private lateinit var googleSignInClient: GoogleSignInClient

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account: GoogleSignInAccount = task.getResult(com.google.android.gms.common.api.ApiException::class.java)
            val idToken = account.idToken
            if (!idToken.isNullOrEmpty()) {
                firebaseAuthWithGoogle(idToken)
            } else {
                Log.e("GoogleSignIn", "Google sign-in succeeded but ID token was null. Check web_client_id.")
                Toast.makeText(this, "Google sign-in failed: Null ID token", Toast.LENGTH_LONG).show()
            }
        } catch (e: com.google.android.gms.common.api.ApiException) {
            Log.e("GoogleSignIn", "Google sign-in failed with ApiException code: ${e.statusCode}", e)
            val reason = when (e.statusCode) {
                10 -> "Developer error (code 10): Ensure SHA-1 is added in Firebase Console."
                12500 -> "Sign-in failed (code 12500): Check Google Play Services or account."
                7 -> "Network error: Please check internet connection."
                else -> e.localizedMessage ?: "Status code: ${e.statusCode}"
            }
            Toast.makeText(this, "Google sign-in error: $reason", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.w("GoogleSignIn", "Google sign-in failed", e)
            Toast.makeText(this, "Google sign-in failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)

        applySystemBarInsets(findViewById(R.id.main), applyIme = true)

        // Configure Google Sign-In
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Initialize Views
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        cbShowPassword = findViewById(R.id.cbShowPassword)
        btnLogin = findViewById(R.id.btnLogin)
        btnSignup = findViewById(R.id.btnSignup)
        txtForgot = findViewById(R.id.txtForgot)

        // Show/Hide Password CheckBox
        cbShowPassword.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                etPassword.transformationMethod = HideReturnsTransformationMethod.getInstance()
            } else {
                etPassword.transformationMethod = PasswordTransformationMethod.getInstance()
            }
            etPassword.setSelection(etPassword.text.length)
        }

        // Google Sign-In Button
        findViewById<Button?>(R.id.btnGoogleSignInAlt)?.setOnClickListener {
            launchGoogleSignIn()
        }

        // Email/Password Login Button
        btnLogin.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, getString(R.string.enter_email_password), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        Toast.makeText(this, getString(R.string.login_successful), Toast.LENGTH_SHORT).show()
                        FirebaseAuth.getInstance().currentUser
                            ?.getIdToken(true)
                            ?.addOnSuccessListener { result ->
                                Log.d("FIREBASE_TOKEN", result.token ?: "NO TOKEN")
                            }
                        startActivity(Intent(this, Dashboard::class.java))
                        finish()
                    } else {
                        Toast.makeText(
                            this,
                            task.exception?.message ?: getString(R.string.authentication_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        }

        // Sign Up Button
        btnSignup.setOnClickListener {
            startActivity(Intent(this@Login, RegActivity::class.java))
        }

        // Forgot Password
        txtForgot.setOnClickListener {
            startActivity(Intent(this@Login, repass::class.java))
        }
    }

    private fun launchGoogleSignIn() {
        googleSignInClient.signOut().addOnCompleteListener {
            val signInIntent = googleSignInClient.signInIntent
            googleSignInLauncher.launch(signInIntent)
        }
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    Log.d("GoogleSignIn", "signInWithCredential:success")
                    Toast.makeText(this, "Welcome! Signed in with Google.", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, Dashboard::class.java))
                    finish()
                } else {
                    Log.w("GoogleSignIn", "signInWithCredential:failure", task.exception)
                    Toast.makeText(this, "Authentication failed: ${task.exception?.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
    }
}
