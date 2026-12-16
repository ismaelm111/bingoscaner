package com.example.bingo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.bingo.ads.AdMobManager
import com.example.bingo.billing.BillingManager
import com.example.bingo.theme.BingoTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    BillingManager.initialize(this)
    if (!BillingManager.isAdFree.value) {
      AdMobManager.initialize(this)
    }

    enableEdgeToEdge()
    setContent {
      BingoTheme { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() } }
    }
  }
}
