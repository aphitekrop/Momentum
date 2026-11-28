package com.aphitekrop.momentum
import android.app.*
import android.content.*
import android.os.Build
object Reminders {
 fun pending(c:Context,id:String)=PendingIntent.getBroadcast(c,id.hashCode(),Intent(c,ReminderReceiver::class.java).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
 fun cancel(c:Context,id:String){c.getSystemService(AlarmManager::class.java).cancel(pending(c,id))}
 fun schedule(c:Context,e:Entry){cancel(c,e.id);if(e.done||e.at<=System.currentTimeMillis())return;val a=c.getSystemService(AlarmManager::class.java);if(Build.VERSION.SDK_INT<31||a.canScheduleExactAlarms())a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,e.at,pending(c,e.id)) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,e.at,pending(c,e.id))}
}
class ReminderReceiver:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){val e=Store.load(c).find{it.id==i.getStringExtra("id")&&!it.done}?:return;val n=c.getSystemService(NotificationManager::class.java);n.createNotificationChannel(NotificationChannel("tasks","Напоминания",NotificationManager.IMPORTANCE_HIGH));val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE);if(Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)n.notify(e.id.hashCode(),Notification.Builder(c,"tasks").setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(e.title).setContentText(e.category).setContentIntent(open).setAutoCancel(true).build())}}
class BootReceiver:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){Store.load(c).forEach{Reminders.schedule(c,it)};MomentumWidget.refresh(c)}}
