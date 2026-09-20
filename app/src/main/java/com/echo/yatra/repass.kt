package com.echo.yatra

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth

class repass : BaseActivity() {
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        enableEdgeToEdge()
        setContentView(R.layout.activity_repass)
        applySystemBarInsets(findViewById(R.id.main), applyIme = true)

        val etEmail = findViewById<EditText>(R.id.reemail)
        val btnSend = findViewById<Button>(R.id.btnotp)
        val btnback = findViewById<Button>(R.id.btnback)

        btnSend.setOnClickListener {
            val email = etEmail.text.toString().trim()

            if (email.isEmpty()) {
                etEmail.error = getString(R.string.error_enter_email)
                return@setOnClickListener
            }

            auth.sendPasswordResetEmail(email)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Toast.makeText(this, getString(R.string.password_reset_sent), Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        Toast.makeText(this, task.exception?.message ?: getString(R.string.password_reset_failed), Toast.LENGTH_LONG).show()
                    }
                }
        }

        btnback.setOnClickListener {
            finish()
        }
    }
}