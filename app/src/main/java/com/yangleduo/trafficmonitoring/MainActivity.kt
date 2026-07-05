package com.yangleduo.trafficmonitoring

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.yangleduo.trafficmonitoring.ui.TrafficViewModel
import com.yangleduo.trafficmonitoring.ui.TrafficViewModelFactory
import com.yangleduo.trafficmonitoring.ui.screen.DashboardScreen
import com.yangleduo.trafficmonitoring.ui.screen.SplashScreen
import com.yangleduo.trafficmonitoring.ui.theme.TrafficMonitoringTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val phonePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.syncNow()
        }
    }

    private lateinit var viewModel: TrafficViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        val appContainer = (application as TrafficMonitorApplication).appContainer
        viewModel = ViewModelProvider(
            this,
            TrafficViewModelFactory(appContainer)
        )[TrafficViewModel::class.java]
        requestPhonePermissionIfNeeded()
        enableEdgeToEdge()
        setContent {
            TrafficMonitoringTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }

                if (showSplash) {
                    SplashScreen(onSplashFinished = { showSplash = false })
                } else {
                    DashboardScreen(viewModel = viewModel)
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED) return
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun requestPhonePermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            == PackageManager.PERMISSION_GRANTED) return
        phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
    }
}
