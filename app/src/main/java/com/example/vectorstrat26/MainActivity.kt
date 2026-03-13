                                                                                                                 package com.example.vectorstrat26

import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.rememberNavController
import com.example.vectorstrat26.navigation.NavGraph
import com.example.vectorstrat26.ui.theme.VectorStrat26Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hide status bar and nav bar for a true fullscreen experience.
        // Bars reappear temporarily on edge swipe, then auto-hide.
        window.insetsController?.let {
            it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            VectorStrat26Theme {
                val navController = rememberNavController()
                NavGraph(navController = navController)
            }
        }
    }
}