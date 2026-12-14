package com.anes.tv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(this)
        com.anes.tv.features.CrashLog.install(this)
        val settings = Store(this)
        com.anes.tv.features.DownloadQueue.init(applicationContext, com.anes.tv.data.buildHttpClient(settings), settings)
        requestNeededPermissions()
        setContent {
            val palette by vm.palette.collectAsStateWithLifecycle()
            val uiStyle by vm.uiStyle.collectAsStateWithLifecycle()
            val store = remember { Store(this@MainActivity) }
            // First run: ask for the language before anything else.
            var langChosen by remember { mutableStateOf(store.languageChosen) }
            AnesTheme(palette, uiStyle) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!langChosen) {
                        LanguageScreen { tag ->
                            store.language = tag
                            store.languageChosen = true
                            langChosen = true
                            recreate() // re-apply the locale in attachBaseContext
                        }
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

    /** Notifications (radio controls, Android 13+) and storage (downloads to Movies, Android 6-9). Denial only changes where files go. */
    private fun requestNeededPermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT < 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
    }

    override fun onResume() {
        super.onResume()
        vm.refreshFavorites() // the player can change favorites
    }
}
