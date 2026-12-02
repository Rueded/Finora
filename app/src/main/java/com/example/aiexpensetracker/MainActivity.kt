package com.example.aiexpensetracker

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import com.example.aiexpensetracker.service.NotificationListener
import com.example.aiexpensetracker.service.SubscriptionReminderReceiver
import com.example.aiexpensetracker.ui.HomeScreen
import com.example.aiexpensetracker.ui.theme.AiExpenseTrackerTheme
import com.example.aiexpensetracker.viewmodel.HomeViewModel
import com.example.aiexpensetracker.widget.FinoraWidgetProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.concurrent.Executor

class MainActivity : AppCompatActivity() {

    // 🟢 把 viewModel 提出来，让全类都能访问
    private lateinit var viewModel: HomeViewModel

    private fun pokeNotificationService() {
        val context = this
        val isEnabled = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        if (isEnabled) {
            val componentName = ComponentName(context, NotificationListener::class.java)
            val pm = context.packageManager

            try {
                pm.setComponentEnabledSetting(componentName, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                pm.setComponentEnabledSetting(componentName, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                Log.d("MainActivity", "NotificationListener Rebound Triggered")
            } catch (e: Exception) {
                Log.e("MainActivity", "Failed to poke service: ${e.message}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this)[HomeViewModel::class.java]
        viewModel.checkGoogleLogin(this)
        SubscriptionReminderReceiver.scheduleDailyReminder(this)

        handleActionIntent(intent)
        handleSharedIntent(intent)

        val prefs = getSharedPreferences("ai_tracker_prefs", Context.MODE_PRIVATE)
        val savedDarkMode = prefs.getBoolean("dark_mode", true)
        if (prefs.getBoolean("privacy_screen_enabled", false)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        setContent {
            DisposableEffect(prefs) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                    if (key == "privacy_screen_enabled") {
                        if (sp.getBoolean(key, false)) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            var darkTheme by remember { mutableStateOf(savedDarkMode) }
            val toggleTheme = { isDark: Boolean ->
                darkTheme = isDark
                prefs.edit().putBoolean("dark_mode", isDark).apply()
            }

            AiExpenseTrackerTheme(darkTheme = darkTheme) {
                val context = LocalContext.current

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { isGranted ->
                        if (!isGranted) {
                            Toast.makeText(context, "Notifications are needed to track expenses", Toast.LENGTH_LONG).show()
                        }
                    }
                )

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val hasPostPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                        if (!hasPostPermission) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                var hasListenerPermission by remember { mutableStateOf(isNotificationServiceEnabled()) }
                var isUnlocked by remember { mutableStateOf(false) }

                LifecycleEffect(onResume = {
                    hasListenerPermission = isNotificationServiceEnabled()
                    pokeNotificationService()
                    viewModel.autoRestoreOnOpen(this)
                })

                val canAuth = remember { checkBiometricSupport() }
                val appLockEnabled = prefs.getBoolean("app_lock_enabled", true)
                val showHomeScreen = isUnlocked || !canAuth || !appLockEnabled
                val accounts by viewModel.accounts.collectAsState(initial = emptyList())

                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!hasListenerPermission) {
                        PermissionScreen()
                    } else {
                        if (showHomeScreen) {
                            HomeScreen(
                                viewModel = viewModel,
                                isDarkTheme = darkTheme,
                                onToggleTheme = toggleTheme,
                                accountList = accounts.map { it.name },
                                onLanguageChange = { langCode ->
                                    val appLocale = LocaleListCompat.forLanguageTags(langCode)
                                    AppCompatDelegate.setApplicationLocales(appLocale)
                                }
                            )
                        } else {
                            LockScreen(onAuthenticate = { authenticateUser { success -> if (success) isUnlocked = true } })
                        }
                    }
                }
            }
        }
    }

    // 🟢 2. 处理 App 已经在后台运行时收到的通知点击、小组件快捷入口和分享图片
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleActionIntent(intent)
        handleSharedIntent(intent)
    }

    private fun handleActionIntent(intent: Intent?) {
        if (intent == null) return
        val expenseIdFromNotif = intent.getIntExtra("EDIT_EXPENSE_ID", -1)
        if (expenseIdFromNotif != -1) {
            viewModel.triggerEditFromNotification(expenseIdFromNotif)
        }
        val widgetAction = intent.getStringExtra(FinoraWidgetProvider.EXTRA_WIDGET_ACTION)
        if (!widgetAction.isNullOrBlank()) {
            viewModel.triggerWidgetAction(widgetAction)
            intent.removeExtra(FinoraWidgetProvider.EXTRA_WIDGET_ACTION)
        }
    }

    // 🟢 3. 解析图片的专用方法
    private fun handleSharedIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {

            val imageUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            }

            if (imageUri != null) {
                // 拿到图片后，立刻唤醒 ViewModel 里的 AI 开始分析！
                viewModel.scanReceipt(this, imageUri) {
                    // 分析完成后，HomeScreen 会监听到 scannedReceipt 变化并自动弹窗
                }
            }
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }

    private fun checkBiometricSupport(): Boolean {
        val biometricManager = BiometricManager.from(this)
        return when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)) {
            BiometricManager.BIOMETRIC_SUCCESS -> true
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> false
            else -> false
        }
    }

    private fun authenticateUser(onResult: (Boolean) -> Unit) {
        val executor: Executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { super.onAuthenticationSucceeded(result); onResult(true) }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { super.onAuthenticationError(errorCode, errString); onResult(false) }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_name))
            .setSubtitle("Locked / 已锁定")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }
}

@Composable
fun LifecycleEffect(onResume: () -> Unit) {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) onResume() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun LockScreen(onAuthenticate: () -> Unit) {
    LaunchedEffect(Unit) { onAuthenticate() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(80.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF09090B),
            border = BorderStroke(1.dp, Color(0x55D4B475))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(id = R.drawable.ic_finora_emblem),
                    contentDescription = "Finora",
                    modifier = Modifier.size(42.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Finora",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Locked",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onAuthenticate,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 14.dp)
        ) {
            Text("Unlock", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun PermissionScreen() {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        Text(
            text = "Notification Access",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Enable Notification Access so Finora can read payment notifications locally and log transactions automatically.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {}
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Enable Notification Access", style = MaterialTheme.typography.titleMedium)
        }
    }
}