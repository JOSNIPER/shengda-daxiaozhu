package cc.ccwu.johan.daxiaozhu.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import cc.ccwu.johan.daxiaozhu.MainActivity
import cc.ccwu.johan.daxiaozhu.R
import cc.ccwu.johan.daxiaozhu.data.AlarmEntry
import org.json.JSONArray
import org.json.JSONObject

class ClassAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val PREF = "daxiaozhu_class_alarms"
        private const val KEY_JSON = "alarms_json"
        private const val CHANNEL_ID = "class_remind"
        private const val ACTION_NOTIFY = "cc.ccwu.johan.daxiaozhu.CLASS_REMIND"

        fun syncAlarms(ctx: Context, list: List<AlarmEntry>) {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(JSONObject().apply {
                    put("id", e.id)
                    put("triggerAtMs", e.triggerAtMs)
                    put("title", e.title)
                    put("body", e.body)
                })
            }
            val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val oldJson = sp.getString(KEY_JSON, "[]") ?: "[]"
            cancelFromJson(ctx, oldJson)
            val nextJson = arr.toString()
            sp.edit().putString(KEY_JSON, nextJson).apply()
            scheduleFromJson(ctx, nextJson)
        }

        private fun cancelFromJson(ctx: Context, json: String) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optInt("id", i + 1)
                    val pi = buildPendingIntent(ctx, id, "", "", PendingIntent.FLAG_NO_CREATE)
                    if (pi != null) {
                        am.cancel(pi)
                        pi.cancel()
                    }
                }
            } catch (_: Throwable) {}
        }

        private fun scheduleFromJson(ctx: Context, json: String) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            ensureChannel(ctx)
            try {
                val arr = JSONArray(json)
                val now = System.currentTimeMillis()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val at = o.optLong("triggerAtMs", 0L)
                    if (at <= now) continue
                    val id = o.optInt("id", i + 1)
                    val title = o.optString("title")
                    val body = o.optString("body")
                    if (title.isEmpty()) continue
                    val pi = buildPendingIntent(ctx, id, title, body, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                        } else {
                            am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
                        }
                    } catch (_: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                        } else {
                            am.set(AlarmManager.RTC_WAKEUP, at, pi)
                        }
                    }
                }
            } catch (_: Throwable) {}
        }

        private fun buildPendingIntent(
            ctx: Context, id: Int, title: String, body: String, baseFlag: Int
        ): PendingIntent? {
            val it = Intent(ctx, ClassAlarmReceiver::class.java).apply {
                action = ACTION_NOTIFY
                putExtra("nid", id)
                putExtra("title", title)
                putExtra("body", body)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                baseFlag or PendingIntent.FLAG_IMMUTABLE
            } else {
                baseFlag
            }
            return PendingIntent.getBroadcast(ctx, id, it, flags)
        }

        private fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val ch = NotificationChannel(CHANNEL_ID, "课前提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "上课前的课程与备忘提醒，提前时间可在设置里改"
            }
            nm.createNotificationChannel(ch)
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val it = intent ?: return
        if (it.action == Intent.ACTION_BOOT_COMPLETED) {
            val saved = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_JSON, "[]") ?: "[]"
            scheduleFromJson(ctx, saved)
            return
        }
        if (it.action == ACTION_NOTIFY) {
            val nid = it.getIntExtra("nid", 100)
            val title = it.getStringExtra("title") ?: return
            val body = it.getStringExtra("body") ?: ""
            showNotification(ctx, nid, title, body)
        }
    }

    @Suppress("DEPRECATION")
    private fun showNotification(ctx: Context, nid: Int, title: String, body: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(ctx, nid, open, pFlags)

        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, CHANNEL_ID)
        } else {
            Notification.Builder(ctx)
        }
        b.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            b.setPriority(Notification.PRIORITY_HIGH)
            b.setDefaults(Notification.DEFAULT_ALL)
        }
        nm.notify(nid, b.build())
    }
}
