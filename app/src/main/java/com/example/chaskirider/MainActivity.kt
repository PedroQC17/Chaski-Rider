package com.example.chaskirider

import android.content.Intent
import androidx.compose.runtime.*
import com.example.chaskirider.platform.OfferNotifier
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.chaskirider.navigation.AppNavigation
import com.example.chaskirider.ui.theme.ChaskiRiderTheme

class MainActivity : ComponentActivity() {
    private var foodOfferRequest by mutableStateOf(0L)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(OfferNotifier.EXTRA_FOOD_OFFER, false)) {
            foodOfferRequest++
            intent.removeExtra(OfferNotifier.EXTRA_FOOD_OFFER)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent.getBooleanExtra(OfferNotifier.EXTRA_FOOD_OFFER, false)) {
            foodOfferRequest++
            intent.removeExtra(OfferNotifier.EXTRA_FOOD_OFFER)
        }

        setContent {
            ChaskiRiderTheme {
                AppNavigation(foodOfferRequest = foodOfferRequest)
            }
        }
    }
}
