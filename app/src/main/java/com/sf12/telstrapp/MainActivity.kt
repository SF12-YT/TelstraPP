package com.sf12.telstrapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sf12.telstrapp.data.PayphoneEntity
import java.util.Locale

private val TelstraBlue = Color(0xFF0D54FF)
private val TelstraCoral = Color(0xFFF44E1A)
private val TelstraNavy = Color(0xFF131A35)
private val TelstraCream = Color(0xFFF5EDE2)
private val PageBackground = Color(0xFFF5F7FC)
private val MutedText = Color(0xFF68718A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TelstraPPTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = PageBackground
                ) {
                    PayphoneHome()
                }
            }
        }
    }
}

@Composable
private fun TelstraPPTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.lightColorScheme(
            primary = TelstraBlue,
            onPrimary = Color.White,
            secondary = TelstraCoral,
            onSecondary = Color.White,
            background = PageBackground,
            surface = Color.White,
            onSurface = TelstraNavy,
            error = Color(0xFFB3261E)
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayphoneHome(viewModel: PayphoneViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var phoneMode by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var radiusKm by remember { mutableFloatStateOf(10f) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.searchCurrentLocation((radiusKm * 1000).toInt())
        }
    }

    val roleManager = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)
        } else null
    }
    var screeningRoleHeld by remember {
        mutableStateOf(roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true)
    }
    val screeningRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        screeningRoleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true) {
            screeningRoleLauncher.launch(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            )
        }
    }
    val enableIncomingCallAlerts: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                screeningRoleLauncher.launch(
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                )
            }
        }
    }

    Scaffold(
        containerColor = PageBackground,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(TelstraBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("T", color = Color.White, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy((-3).dp)) {
                            Text("TelstraPP", fontWeight = FontWeight.Bold, color = Color.White)
                            Text("PAYPHONE FINDER", color = Color(0xFFD8E4FF), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TelstraNavy,
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TelstraCream)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, tint = TelstraCoral)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Find a public payphone", fontWeight = FontWeight.Bold, color = TelstraNavy)
                        Text(
                            "Search nearby locations or look up numbers you've already collected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TelstraNavy
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Incoming-call alerts", fontWeight = FontWeight.Bold, color = TelstraNavy)
                        Text(
                            when {
                                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ->
                                    "Automatic caller identification requires Android 10 or later."
                                screeningRoleHeld ->
                                    "Enabled. TelstraPP can identify eligible incoming numbers using your saved payphone directory."
                                else ->
                                    "Show a brief heads-up alert when an incoming number matches a saved payphone."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
                        ) {
                            Button(
                                onClick = enableIncomingCallAlerts,
                                enabled = !screeningRoleHeld,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = TelstraBlue),
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Default.Phone, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (screeningRoleHeld) "Incoming alerts enabled" else "Enable incoming-call alerts")
                            }
                        }
                        Text(
                            "Android controls which calls are shared with caller-ID services. Calls saved in Contacts and calls marked private, unknown or unavailable may not be passed to TelstraPP. Enabling this may replace another call-screening app.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedText
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .background(Color(0xFFF0F3FA))
                                .padding(4.dp)
                        ) {
                            ModeButton(
                                label = "Location",
                                selected = !phoneMode,
                                icon = Icons.Default.LocationOn,
                                modifier = Modifier.weight(1f)
                            ) { phoneMode = false }
                            ModeButton(
                                label = "Phone number",
                                selected = phoneMode,
                                icon = Icons.Default.Phone,
                                modifier = Modifier.weight(1f)
                            ) { phoneMode = true }
                        }

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = {
                                Text(
                                    if (phoneMode) "Phone number, address or cabinet ID"
                                    else "Suburb, postcode, street or coordinates"
                                )
                            },
                            placeholder = {
                                Text(if (phoneMode) "e.g. 02 9251 7856" else "e.g. Sydney NSW or -33.86,151.20")
                            },
                            leadingIcon = {
                                Icon(
                                    if (phoneMode) Icons.Default.Phone else Icons.Default.Search,
                                    contentDescription = null
                                )
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (phoneMode) KeyboardType.Phone else KeyboardType.Text
                            )
                        )

                        if (!phoneMode) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Search radius", fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        "${radiusKm.toInt()} km",
                                        color = TelstraBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = radiusKm,
                                    onValueChange = { radiusKm = it },
                                    valueRange = 1f..20f,
                                    steps = 18
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("1 km", style = MaterialTheme.typography.labelSmall, color = MutedText)
                                    Text("20 km", style = MaterialTheme.typography.labelSmall, color = MutedText)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (phoneMode) {
                                    viewModel.searchPhoneNumber(query)
                                } else {
                                    viewModel.searchLocation(query, (radiusKm * 1000).toInt())
                                }
                            },
                            enabled = !state.isLoading && query.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = TelstraBlue),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (phoneMode) "Search phone number" else "Search location")
                        }

                        if (!phoneMode) {
                            Button(
                                onClick = {
                                    val hasPermission =
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                    if (hasPermission) {
                                        viewModel.searchCurrentLocation((radiusKm * 1000).toInt())
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                enabled = !state.isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFEAF0FF),
                                    contentColor = TelstraBlue
                                ),
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Use current location")
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(TelstraCoral)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "${state.cachedCount} payphones cached on this device",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedText
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Offline Australian directory",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TelstraNavy
                        )
                        Text(
                            "Collects payphones around major cities and regional centres across every state and territory. It is a regional sweep, not a guarantee that every remote payphone is covered.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${state.scanCompletedAreas} / ${state.scanTotalAreas} areas",
                                fontWeight = FontWeight.SemiBold,
                                color = TelstraBlue
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${state.cachedCount} saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedText
                            )
                        }
                        val scanProgress = if (state.scanTotalAreas == 0) 0f
                            else state.scanCompletedAreas.toFloat() / state.scanTotalAreas.toFloat()
                        LinearProgressIndicator(
                            progress = scanProgress.coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth(),
                            color = TelstraBlue,
                            trackColor = Color(0xFFE8EDF7)
                        )
                        state.scanArea?.let { area ->
                            Text("Current area: $area", style = MaterialTheme.typography.labelMedium, color = TelstraNavy)
                        }
                        state.scanMessage?.let { message ->
                            Text(message, style = MaterialTheme.typography.bodySmall, color = MutedText)
                        }
                        Button(
                            onClick = {
                                if (state.scanIsRunning) viewModel.pauseNationwideScan()
                                else viewModel.startNationwideScan()
                            },
                            enabled = state.scanIsRunning || !state.isLoading,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.scanIsRunning) TelstraNavy else TelstraBlue
                            ),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Text(
                                when {
                                    state.scanIsRunning -> "Pause directory scan"
                                    state.scanCompletedAreas >= state.scanTotalAreas && state.scanCompletedAreas > 0 -> "Refresh regional directory"
                                    state.scanCompletedAreas > 0 -> "Resume directory scan"
                                    else -> "Build offline directory"
                                }
                            )
                        }
                    }
                }
            }

            if (state.isLoading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = TelstraBlue, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Searching payphones…", color = MutedText)
                    }
                }
            }

            state.error?.let { message ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0EA)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            message,
                            modifier = Modifier.padding(14.dp),
                            color = Color(0xFF8D3217),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            if (state.results.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (state.isPhoneSearch) "Number lookup" else "Payphones found",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TelstraNavy
                        )
                        Text(
                            "${state.results.size} shown · ${state.searchLabel.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                        state.lastUpdated?.let {
                            Text("Service information: $it", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        }
                    }
                }
                items(state.results, key = { "${it.cabinetId}|${it.fnn}" }) { payphone ->
                    PayphoneCard(payphone = payphone) {
                        val geoUri = Uri.parse(
                            "geo:${payphone.latitude},${payphone.longitude}?q=${payphone.latitude},${payphone.longitude}(${Uri.encode(payphone.address)})"
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                        }
                    }
                }
            } else if (!state.isLoading && state.error == null) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFEAF0FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = TelstraBlue, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Your payphone results will appear here", fontWeight = FontWeight.SemiBold, color = TelstraNavy)
                        Text(
                            "Location searches fetch records from Telstra. Phone-number searches check your cache first, then search likely geographic areas online.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                    }
                }
            }

            if (state.hasMore) {
                item {
                    Button(
                        onClick = viewModel::loadMore,
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = TelstraNavy),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Text("Load more payphones")
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) TelstraBlue else MutedText, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (selected) TelstraNavy else MutedText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun PayphoneCard(payphone: PayphoneEntity, onMapClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(payphone.address.ifBlank { "Address unavailable" }, fontWeight = FontWeight.Bold, color = TelstraNavy)
                    Text(
                        listOfNotNull(
                            payphone.state.takeIf { it.isNotBlank() },
                            payphone.postcode?.toString()
                        ).joinToString(" "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText
                    )
                }
                IconButton(onClick = onMapClick) {
                    Icon(Icons.Default.Map, contentDescription = "Open in maps", tint = TelstraBlue)
                }
            }

            Divider(color = Color(0xFFE9EDF5))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Phone, contentDescription = null, tint = TelstraCoral, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(formatFnn(payphone.fnn), fontWeight = FontWeight.Bold, color = TelstraNavy)
                if (payphone.distanceMeters != null) {
                    Spacer(Modifier.weight(1f))
                    Text(formatDistance(payphone.distanceMeters), color = TelstraBlue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }

            if (payphone.cli.isNotBlank()) {
                Text("CLI: ${payphone.cli}", style = MaterialTheme.typography.bodySmall, color = MutedText)
            }
            if (payphone.phoneAttributes.isNotBlank()) {
                Text(
                    payphone.phoneAttributes.replace(",", "  ·  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF43506E)
                )
            }
            Text(
                "Cabinet ${payphone.cabinetId}",
                style = MaterialTheme.typography.labelSmall,
                color = MutedText
            )
        }
    }
}

private fun formatFnn(value: String): String =
    value.removePrefix("PH:").trim().ifBlank { "Number unavailable" }

private fun formatDistance(metres: Int): String =
    if (metres >= 1000) String.format(Locale.getDefault(), "%.1f km away", metres / 1000.0)
    else "$metres m away"
