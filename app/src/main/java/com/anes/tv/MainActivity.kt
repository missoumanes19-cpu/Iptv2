package com.anes.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import com.anes.tv.ui.AnesApp
import com.anes.tv.ui.AnesTheme
import com.anes.tv.ui.PinLockScreen
import com.anes.tv.features.ParentalGate

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(newBase.withAppLocale())

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val palette by vm.palette.collectAsStateWithLifecycle()
            AnesTheme(palette) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val gate = remember { ParentalGate(this@MainActivity) }
                    var unlocked by rememberSaveable { mutableStateOf(!gate.isConfigured) }
                    if (unlocked) AnesApp(vm) else PinLockScreen { entered ->
                        val valid = gate.verify(entered.toCharArray())
                        if (valid) unlocked = true
                        valid
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshFavorites() // the player can change favorites
    }
}
