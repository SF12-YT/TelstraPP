package com.sf12.telstrapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.PhoneAccount
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sf12.telstrapp.data.PayphoneDatabase
import com.sf12.telstrapp.data.phoneSearchDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Optional caller-ID service. It never blocks, rejects, or silences calls.
 * The call is allowed immediately; the local directory lookup runs off the
 * Telecom callback thread so it cannot delay ringing.
 */
class IncomingPayphoneCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return

        // Allow the call immediately. Do not wait for Room or notifications.
        respondToCall(callDetails, CallResponse.Builder().build())

        val incomingNumber = callDetails.handle
            ?.takeIf { it.scheme == PhoneAccount.SCHEME_TEL }
            ?.schemeSpecificPart
            ?.takeIf { it.isNotBlank() }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val context = applicationContext

            if (incomingNumber == null) {
                IncomingCallAlert.show(
                    context,
                    title = "This is a private phone number",
                    message = "Caller ID was not provided for this call."
                )
                return@launch
            }

            val digits = incomingNumber.phoneSearchDigits()
            if (digits.isBlank()) {
                IncomingCallAlert.show(
                    context,
                    title = "This is a private phone number",
                    message = "Caller ID was not available in a usable format."
                )
                return@launch
            }

            val lookup = runCatching {
                PayphoneDatabase.getInstance(context)
                    .payphoneDao()
                    .findByPhoneExact(digits)
            }

            if (lookup.isFailure) {
                IncomingCallAlert.show(
                    context,
                    title = "Payphone lookup unavailable",
                    message = "The saved payphone directory could not be opened."
                )
                return@launch
            }

            val matches = lookup.getOrNull().orEmpty()
            when {
                matches.isEmpty() -> IncomingCallAlert.show(
                    context,
                    title = "No payphone match found",
                    message = "The visible caller number is not in this device's saved payphone directory."
                )

                matches.size == 1 -> {
                    val payphone = matches.first()
                    val address = listOf(
                        payphone.address,
                        listOfNotNull(payphone.state.takeIf { it.isNotBlank() }, payphone.postcode?.toString())
                            .joinToString(" ")
                    ).filter { it.isNotBlank() }.joinToString(", ")

                    IncomingCallAlert.show(
                        context,
                        title = "Payphone identified",
                        message = listOf(address, "Offline directory").filter { it.isNotBlank() }
                            .joinToString("\n")
                    )
                }

                else -> {
                    val addresses = matches.take(3).mapIndexed { index, payphone ->
                        "${index + 1}. ${payphone.address}"
                    }.joinToString("\n")
                    val remainder = matches.size - 3
                    val suffix = if (remainder > 0) "\n+ $remainder more matches" else ""
                    IncomingCallAlert.show(
                        context,
                        title = "Multiple payphone matches",
                        message = addresses + suffix + "\nOffline directory"
                    )
                }
            }
        }
    }
}

private object IncomingCallAlert {
    private const val CHANNEL_ID = "incoming_payphone_alerts"
    private const val NOTIFICATION_ID = 0x5450

    fun show(context: Context, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Incoming payphone alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Brief caller-ID matches for numbers in the saved payphone directory."
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setTimeoutAfter(5_000L)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }
}
