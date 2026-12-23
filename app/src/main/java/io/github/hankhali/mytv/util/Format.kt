package io.github.hankhali.mytv.util

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Time of day in the box's 12/24-hour setting. */
fun formatClock(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

/** "14:05" today, "22 Dec 14:05" on other days. */
fun formatUpdated(context: Context, millis: Long): String {
    val time = formatClock(context, millis)
    if (DateUtils.isToday(millis)) return time
    return SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis)) + " " + time
}

fun formatDate(millis: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))

fun formatExpiry(expiresAt: Long?): String =
    if (expiresAt == null) "No expiry date" else "Expires ${formatDate(expiresAt)}"
