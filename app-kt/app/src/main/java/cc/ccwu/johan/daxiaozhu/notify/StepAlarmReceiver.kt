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
import cc.ccwu.johan.daxiaozhu.R
import cc.ccwu.johan.daxiaozhu.data.CryptoUtil
import cc.ccwu.johan.daxiaozhu.data.LocalStore
import cc.ccwu.johan.daxiaozhu.net.ZeppClient
import java.util.Calendar

/**
 * 每日自动刷步数：AlarmManager 精确闹钟（6:30 后随机 0~40 分钟，避开整点批量特征），
 * 开机广播重注册。手动触发走 UI 协程，与这里共用 ZeppClient。
 */
class StepAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_STEP = "cc.ccwu.johan.daxiaozhu.STEP_SYNC"
        private const val PREF = "daxiaozhu_step_alarm"
        private const val KEY_TRIGGER = "next_trigger_at"
        private const val CHANNEL_ID = "step_sync"
        private const val NID = 290

        /** "HH:mm" → 当天分钟数；非法返回 null */
        private fun parseHM(s: String): Int? {
            val m = Regex("""^(\d{1,2}):(\d{2})$""").find(s.trim()) ?: return null
            val h = m.groupValues[1].toInt()
            val mi = m.groupValues[2].toInt()
            if (h !in 0..23 || mi !in 0..59) return null
            return h * 60 + mi
        }

        /** Android 12+ 精确闹钟是特殊权限，没给时系统会把 setExact 降级成普通闹钟 */
        fun canScheduleExact(ctx: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            return am.canScheduleExactAlarms()
        }

        /** 按 settings.stepAutoDaily 开关安排/取消下一次闹钟 */
        fun scheduleNext(ctx: Context) {
            val s = LocalStore(ctx).loadSettings()
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntent(ctx)
            try { am.cancel(pi) } catch (_: Throwable) {}

            if (!s.stepAutoDaily || s.zeppUser.isBlank() || s.zeppPassEnc.isBlank()) return

            // 用户自定义时间段：起止相同 = 固定时刻；区间 = 随机时刻（避开整点批量特征）
            // 时间非法时回退默认 06:30~07:10
            val startMin = parseHM(s.stepDailyStart) ?: 390
            val endMinRaw = parseHM(s.stepDailyEnd) ?: startMin
            val endMin = if (endMinRaw < startMin) startMin else endMinRaw
            val triggerMin = if (endMin > startMin) (startMin..endMin).random() else startMin

            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, triggerMin / 60)
            cal.set(Calendar.MINUTE, triggerMin % 60)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)

            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putLong(KEY_TRIGGER, cal.timeInMillis).apply()

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                }
            } catch (_: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
            }
        }

        private fun pendingIntent(ctx: Context): PendingIntent {
            val it = Intent(ctx, StepAlarmReceiver::class.java).apply { action = ACTION_STEP }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else PendingIntent.FLAG_UPDATE_CURRENT
            return PendingIntent.getBroadcast(ctx, 291, it, flags)
        }

        private fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "步数同步", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "每日自动刷步数的执行结果" }
            )
        }

        private fun notifyResult(ctx: Context, ok: Boolean, msg: String) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureChannel(ctx)
            val open = Intent(ctx, cc.ccwu.johan.daxiaozhu.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else PendingIntent.FLAG_UPDATE_CURRENT
            val pi = PendingIntent.getActivity(ctx, NID, open, pFlags)
            val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(ctx, CHANNEL_ID)
            } else Notification.Builder(ctx)
            b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(if (ok) "出门散个步 ✓" else "步数同步失败")
                .setContentText(msg)
                .setStyle(Notification.BigTextStyle().bigText(msg))
                .setAutoCancel(true)
                .setContentIntent(pi)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                b.setPriority(Notification.PRIORITY_DEFAULT)
            }
            nm.notify(NID, b.build())
        }

        /** 真正执行一次同步（手动/自动共用） */
        fun runSync(ctx: Context): Pair<Boolean, String> {
            val store = LocalStore(ctx)
            val s = store.loadSettings()
            val pass = CryptoUtil.decrypt(s.zeppPassEnc)
            if (s.zeppUser.isBlank() || pass.isBlank()) return false to "还没绑定 Zepp Life 账号"
            // 自动刷用独立的 dailySteps，和 ▶ 快捷按钮的 quickSteps 互不干扰（华米取当日较高值）
            val steps = s.dailySteps
            val res = ZeppClient.sync(s.zeppUser, pass, steps)
            // 🔴 修复「自动刷是假的」之一：成功后回写 lastSteps，
            //    否则设置页「上次成功刷 X 步」永远停在手动刷的那次。
            if (res.ok) store.saveSettings(s.copy(lastSteps = steps))
            // 🔴 自动刷也写历史（来源 auto），这样进页面能看到每天到底刷没刷成功
            store.appendStepRecord(
                cc.ccwu.johan.daxiaozhu.data.StepRecord(
                    System.currentTimeMillis(), if (res.ok) steps else 0, "auto", res.ok, res.msg
                )
            )
            return res.ok to res.msg
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED -> scheduleNext(ctx)
            ACTION_STEP -> {
                val pending = goAsync()
                Thread {
                    try {
                        val (ok, msg) = runSync(ctx)
                        notifyResult(ctx, ok, msg)
                    } finally {
                        scheduleNext(ctx)
                        pending.finish()
                    }
                }.start()
            }
        }
    }
}
