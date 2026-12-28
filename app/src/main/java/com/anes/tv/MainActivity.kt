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
import com.anes.tv.data.Store
import com.anes.tv.features.ParentalGate
import com.anes.tv.ui.AnesApp
import com.anes.tv.ui.AnesTheme
import com.anes.tv.ui.LanguageScreen
import com.anes.tv.ui.PinLockScreen

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(newBase.withAppLocale())

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Store(this)
        com.anes.tv.ui.UiScale.load(settings)
        // Notification permission is required on Android 13+ for visible download progress.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 42)
        }
        // Android 9 and older need permission to save into the public Download folder.
        if (android.os.Build.VERSION.SDK_INT in 23..28 &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 41)
        }
        com.anes.tv.features.DownloadQueue.init(applicationContext, com.anes.tv.data.buildHttpClient(settings), settings)
        setContent {
            val palette by vm.palette.collectAsStateWithLifecycle()
            val uiStyle by vm.uiStyle.collectAsStateWithLifecycle()
            val store = remember { Store(this@MainActivity) }
            // First run: ask for the language before anything else.
            var langChosen by remember { mutableStateOf(store.languageChosen) }
            var deviceChosen by remember { mutableStateOf(store.deviceType.isNotEmpty()) }
            AnesTheme(palette, uiStyle) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!langChosen) {
                        LanguageScreen { tag ->
                            store.language = tag
                            store.languageChosen = true
                            langChosen = true
                            recreate() // re-apply the locale in attachBaseContext
                        }
                    } else if (!deviceChosen) {
                        com.anes.tv.ui.DeviceSetupScreen(store) { deviceChosen = true }
                    } else {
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
    }

    override fun onResume() {
        super.onResume()
        vm.refreshFavorites() // the player can change favorites
    }
}
