package com.aphitekrop.momentum
import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.widget.RemoteViews
class MomentumWidget:AppWidgetProvider(){
 override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){refresh(c)}
 companion object {fun refresh(c:Context){val m=AppWidgetManager.getInstance(c);val entries=Store.load(c).filter{!it.done}.sortedBy{if(it.at==0L)Long.MAX_VALUE else it.at};val v=RemoteViews(c.packageName,R.layout.widget);v.setTextViewText(R.id.widget_text,entries.take(3).joinToString("\n"){it.title+" · "+stamp(it.at)}.ifBlank{"Нет активных задач"});v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE));m.updateAppWidget(ComponentName(c,MomentumWidget::class.java),v)}}
}
