package com.echo.yatra

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

import com.google.firebase.auth.FirebaseAuth

class MainActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        applySystemBarInsets(findViewById(R.id.main))

        Handler(Looper.getMainLooper()).postDelayed({
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser != null) {
                // User is already signed in, navigate to dashboard
                val intent = Intent(this, Dashboard::class.java)
                startActivity(intent)
            } else {
                // User is not signed in, navigate to Login
                val intent = Intent(this, Login::class.java)
                startActivity(intent)
            }
            finish() // Prevent returning to splash screen
        }, 1000) // 1 seconds
    }
}