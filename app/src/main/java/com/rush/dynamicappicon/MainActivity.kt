package com.rush.dynamicappicon

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BOOTSTRAP_KEY = booleanPreferencesKey("icon_bootstrap_done")

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize the default icon on first launch, then start the background rotation.
        // Both operations are safe to run off the main thread.
        lifecycleScope.launch {
            ensureInitialIcon(applicationContext)
            IconChangeWorker.schedule(applicationContext)
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    IconDashboardScreen()
                }
            }
        }
    }

    /**
     * Initializes the default launcher icon on the very first launch.
     * We track this state in DataStore to ensure it only runs once per install.
     */
    private suspend fun ensureInitialIcon(context: Context) {
        val prefs = context.iconDataStore.data.first()
        val alreadyBootstrapped = prefs[BOOTSTRAP_KEY] ?: false
        if (alreadyBootstrapped) return

        withContext(Dispatchers.IO) {
            IconManager.applyIcon(context, IconManager.IconVariant.DEFAULT)
            IconPrefs.write(context, IconManager.IconVariant.DEFAULT)
            context.iconDataStore.edit { it[BOOTSTRAP_KEY] = true }
        }
    }
}

@Composable
fun IconDashboardScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var current by remember { mutableStateOf<IconManager.IconVariant?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        current = IconPrefs.read(context)
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "App Icon",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Choose a custom icon for your home screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            Spacer(Modifier.height(48.dp))

            // Grid of icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconManager.IconVariant.cycle.forEach { variant ->
                    val isSelected = current == variant
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = !isBusy) {
                                if (!isSelected) {
                                    isBusy = true
                                    scope.launch {
                                        // Disabling the active launcher alias kills the app process on Android 10+.
                                        // We finish() the activity first for a smoother UX before pulling the trigger.
                                        val willKillApp = current == IconManager.IconVariant.DEFAULT
                                        if (willKillApp) {
                                            Toast.makeText(context, "Applying icon... App will close.", Toast.LENGTH_LONG).show()
                                            (context as? Activity)?.finish()
                                            delay(500)
                                        }

                                        val ok = withContext(Dispatchers.IO) {
                                            IconManager.applyIcon(context, variant)
                                        }
                                        if (ok) {
                                            IconPrefs.write(context, variant)
                                            current = variant
                                        }
                                        isBusy = false
                                    }
                                }
                            }
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = variant.getIconRes()),
                            contentDescription = variant.getDisplayName(),
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = variant.getDisplayName(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(64.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 80.dp)
                        .padding(16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Crossfade(targetState = isBusy) { busy ->
                        if (busy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text = "Applying new icon...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = "Note: It may take a few seconds for your launcher to update the icon.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun IconManager.IconVariant.getIconRes(): Int = when (this) {
    IconManager.IconVariant.DEFAULT -> R.mipmap.ic_launcher_default_foreground
    IconManager.IconVariant.DIWALI -> R.mipmap.ic_launcher_diwali_foreground
    IconManager.IconVariant.INDEPENDENCE -> R.mipmap.ic_launcher_independence_foreground
}

private fun IconManager.IconVariant.getDisplayName(): String = when (this) {
    IconManager.IconVariant.DEFAULT -> "Default Icon"
    IconManager.IconVariant.DIWALI -> "Diwali Special"
    IconManager.IconVariant.INDEPENDENCE -> "Jai Hind"
}