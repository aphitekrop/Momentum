// Copyright (c) 2026 aphitekrop. All rights reserved.
// https://github.com/aphitekrop/Momentum
package com.aphitekrop.momentum
import android.os.Bundle
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID

data class Entry(val id:String=UUID.randomUUID().toString(),val title:String="",val category:String="Личное",val kind:String="Задача",val note:String="",val at:Long=0,val done:Boolean=false,val priority:Boolean=false,val repeatMask:Int=0,val series:String="",val repeatMode:String="days",val repeatLimit:Int=365)
object Store {
 fun prefs(c:Context)=c.getSharedPreferences("momentum",0)
 fun load(c:Context):List<Entry> = runCatching { val a=JSONArray(prefs(c).getString("entries","[]")); (0 until a.length()).map { val j=a.getJSONObject(it); Entry(j.getString("id"),j.getString("title"),j.getString("category"),j.getString("kind"),j.optString("note"),j.optLong("at"),j.optBoolean("done"),j.optBoolean("priority"),j.optInt("repeatMask"),j.optString("series"),j.optString("repeatMode","days"),j.optInt("repeatLimit",365)) } }.getOrDefault(emptyList())
 fun save(c:Context, entries:List<Entry>) { val a=JSONArray(); entries.forEach { e->a.put(JSONObject().put("id",e.id).put("title",e.title).put("category",e.category).put("kind",e.kind).put("note",e.note).put("at",e.at).put("done",e.done).put("priority",e.priority).put("repeatMask",e.repeatMask).put("series",e.series).put("repeatMode",e.repeatMode).put("repeatLimit",e.repeatLimit)) }; prefs(c).edit().putString("entries",a.toString()).apply(); MomentumWidget.refresh(c) }
}
val categories=listOf("Работа","Учёба","IT и кибербезопасность","Roost","Итальянский язык","Саморазвитие","Дом","Покупки","Личное")
fun dateOf(t:Long)=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()
fun stamp(t:Long)=if(t==0L) "Без даты" else Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))
class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState); if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),1); setContent { Momentum(this) }}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Momentum(c:Context){
 var entries by remember { mutableStateOf(Store.load(c)) }
 var theme by remember { mutableStateOf(Store.prefs(c).getString("theme","system")!!) }
 var cats by remember { mutableStateOf(CategoryStore.load(c)) }
 var manage by remember { mutableStateOf(false) }
 var month by remember { mutableStateOf(YearMonth.now()) }
 var detail by remember { mutableStateOf(false) }
 var tab by remember { mutableIntStateOf(0) }
 var editor by remember { mutableStateOf<Entry?>(null) }
 var selected by remember { mutableStateOf(LocalDate.now()) }
 var category by remember { mutableStateOf("") }
 var filter by remember { mutableStateOf("Все") }
 var search by remember { mutableStateOf("") }
 var end by remember { mutableLongStateOf(Store.prefs(c).getLong("focusEnd",0)) }
 var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
 var minutes by remember { mutableIntStateOf(Store.prefs(c).getInt("focusMinutes",25)) }
 var paused by remember { mutableLongStateOf(Store.prefs(c).getLong("focusPaused",0)) }
 var manual by remember { mutableStateOf(false) }
 var manualText by remember { mutableStateOf("") }
 fun persistFocus(){Store.prefs(c).edit().putLong("focusEnd",end).putLong("focusPaused",paused).putInt("focusMinutes",minutes).apply()}
 LaunchedEffect(end){ while(end>System.currentTimeMillis()){now=System.currentTimeMillis();delay(1000)};now=System.currentTimeMillis() }
 fun update(e:Entry){
 entries=entries.filterNot{it.id==e.id}+e;Store.save(c,entries);Reminders.schedule(c,e)
 }
 fun saveEdited(e:Entry){
 val old=entries.find{it.id==e.id}
 val series=e.series.ifBlank{e.id}
 if(old!=null&&old.repeatMask==e.repeatMask&&old.at==e.at&&old.repeatMode==e.repeatMode&&old.repeatLimit==e.repeatLimit&&old.series.isNotBlank()){update(e);return}
 val removed=entries.filter{it.id!=e.id&&it.series==series&&!it.done&&it.at>=System.currentTimeMillis()}
 removed.forEach{Reminders.cancel(c,it.id)}
 entries=entries.filterNot{it in removed}
 val first=e.copy(series=if(e.repeatMask!=0)series else "")
 update(first)
 if(first.repeatMask!=0&&first.at!=0L){
 val start=Instant.ofEpochMilli(first.at).atZone(ZoneId.systemDefault())
 val span=if(first.repeatMode=="count")first.repeatLimit*7 else first.repeatLimit-1
 val generated=(1..span).asSequence().map{start.plusDays(it.toLong())}.filter{(first.repeatMask and (1 shl (it.dayOfWeek.value-1)))!=0}.take(if(first.repeatMode=="count")(first.repeatLimit-1).coerceAtLeast(0) else Int.MAX_VALUE).map{d->first.copy(id=UUID.randomUUID().toString(),at=d.toInstant().toEpochMilli(),done=false)}.toList()
 val fresh=generated.filter{g->entries.none{it.series==series&&it.at==g.at}}
 entries=entries+fresh;Store.save(c,entries);fresh.forEach{Reminders.schedule(c,it)}
 }
 }
 fun remove(e:Entry){entries=entries.filterNot{it.id==e.id};Store.save(c,entries);Reminders.cancel(c,e.id)}
 val dark=theme=="dark"||(theme=="system"&&isSystemInDarkTheme())
 MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFBBA4F5),background=Color.Black,surface=Color(0xFF181818),surfaceVariant=Color(0xFF242424)) else lightColorScheme(primary=Color(0xFF6946AD),background=Color(0xFFF7F7F7),surface=Color.White,surfaceVariant=Color(0xFFEDEDED))){
 if(editor==null){
 Scaffold(topBar={TopAppBar(title={Text("Momentum")},actions={TextButton(onClick={theme=when(theme){"system"->"dark";"dark"->"light";else->"system"};Store.prefs(c).edit().putString("theme",theme).apply()}){Text(when(theme){"dark"->"Тёмная";"light"->"Светлая";else->"Системная"})}})},bottomBar={NavigationBar { listOf("Сегодня","Календарь","Задачи","Проекты","Прогресс").forEachIndexed { i,s->NavigationBarItem(selected=tab==i,onClick={tab=i;category="";if(i==1)detail=false},icon={Text(listOf("⌂","▦","✓","▤","▥")[i],modifier=Modifier.semantics{contentDescription=s},style=MaterialTheme.typography.headlineSmall)}) } }},floatingActionButton={FloatingActionButton(onClick={editor=Entry(category=category.ifBlank{cats.firstOrNull{it.active}?.name?:"Личное"},at=if(tab==1)(if(detail)selected else if(month==YearMonth.now())LocalDate.now() else month.atDay(1)).atTime(9,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else 0)}){Text("+")}}){pad->
 val today=LocalDate.now()
 val overdue=entries.count{!it.done&&it.at>0&&it.at<System.currentTimeMillis()&&it.kind!="Заметка"}
 val daily=entries.filter{it.at==0L||dateOf(it.at)==today||(!it.done&&dateOf(it.at)<today)}
 val visible=entries.filter{e->when(tab){0->e.at==0L||dateOf(e.at)==today||(!e.done&&dateOf(e.at)<today);1->detail&&e.at!=0L&&dateOf(e.at)==selected;2->(filter=="Все"||filter=="Активные"&&!e.done||filter=="Готовые"&&e.done)&&e.title.contains(search,true);3->e.category==category;else->false}}.sortedWith(compareBy<Entry>{it.done}.thenByDescending{it.priority}.thenBy{if(it.at==0L)Long.MAX_VALUE else it.at})
 LazyColumn(Modifier.padding(pad).fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=90.dp)){
 item { Text(listOf("Мой день","Расписание","Задачи и заметки","Проекты","Прогресс")[tab],style=MaterialTheme.typography.headlineMedium) }
 if(tab==0||tab==4){item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Сегодня: "+daily.count{it.done}+" / "+daily.size);LinearProgressIndicator(progress={if(daily.isEmpty())0f else daily.count{it.done}.toFloat()/daily.size},modifier=Modifier.fillMaxWidth());Text("Всего выполнено: "+entries.count{it.done})}}}}
 if(tab==0){item{Text("Просрочено: $overdue",color=if(overdue>0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.titleMedium)};item{Card(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
 Text("Фокус",style=MaterialTheme.typography.titleLarge)
 val running=end>now
 val left=if(running)((end-now+999)/1000) else if(paused>0)(paused+999)/1000 else if(end>0)0 else minutes*60L
 Text("%02d:%02d".format(left/60,left%60),style=MaterialTheme.typography.headlineLarge)
 Row(Modifier.horizontalScroll(rememberScrollState())){listOf(5,25,50).forEach{m->FilterChip(selected=minutes==m,enabled=!running&&paused==0L,onClick={minutes=m;end=0;persistFocus()},label={Text("$m мин")})};TextButton(enabled=!running&&paused==0L,onClick={manualText=minutes.toString();manual=true}){Text("Своё время")}}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
 Button(onClick={val t=System.currentTimeMillis();now=t;if(end>t){paused=end-t;end=0}else{end=t+if(paused>0)paused else minutes*60000L;paused=0};persistFocus()}){Text(if(running)"Пауза" else if(paused>0)"Продолжить" else "Начать")}
 if(!running&&(paused>0||end>0))OutlinedButton(onClick={end=0;paused=0;persistFocus()}){Text("Сброс")}
 }
 }}}

 item{Text("Задачи дня · активные: "+daily.count{!it.done}+" · выполнено: "+daily.count{it.done},style=MaterialTheme.typography.titleMedium)}
 }
 if(tab==1){item{if(detail){Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={detail=false}){Text("‹ Месяц")};Text(selected.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))}}else{MonthGrid(month,entries,cats,{month=it},{selected=it;detail=true})}}}
 if(tab==2){item{OutlinedTextField(search,{search=it},label={Text("Поиск")},modifier=Modifier.fillMaxWidth());Row{listOf("Все","Активные","Готовые").forEach{f->FilterChip(selected=filter==f,onClick={filter=f},label={Text(f)})}}}}
 if(tab==3&&category.isBlank()){item{TextButton(onClick={manage=true}){Text("Управление категориями")}};items(cats.filter{it.active}.map{it.name}){cat->Card(onClick={category=cat},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(cat,color=CategoryStore.color(cats,cat));Text("Активные: "+entries.count{it.category==cat&&!it.done}+" · Выполнено: "+entries.count{it.category==cat&&it.done},style=MaterialTheme.typography.bodySmall);Text("Просрочено: "+entries.count{it.category==cat&&!it.done&&it.at>0&&it.at<System.currentTimeMillis()&&it.kind!="Заметка"},style=MaterialTheme.typography.bodySmall)}}}}
 if(tab==3&&category.isNotBlank()){item{TextButton(onClick={category=""}){Text("‹ Все проекты")};Text(category)}}
 if(tab==4){item{TextButton(onClick={val m=c.getSystemService(android.appwidget.AppWidgetManager::class.java);if(m.isRequestPinAppWidgetSupported){m.requestPinAppWidget(android.content.ComponentName(c,MomentumWidget::class.java),null,null)}else{android.widget.Toast.makeText(c,"Удерживай пустое место рабочего стола → Виджеты → Momentum",android.widget.Toast.LENGTH_LONG).show()}}){Text("＋ Добавить виджет на экран")}};items(cats.map{it.name}){cat->Text(cat+": "+entries.count{it.category==cat&&it.done}+" / "+entries.count{it.category==cat})};item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){TextButton(onClick={runCatching{c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/aphitekrop/Momentum")))}}){Text("© 2026 aphitekrop · GitHub",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
 items(visible,key={it.id}){e->Card(onClick={editor=e},modifier=Modifier.fillMaxWidth(),shape=androidx.compose.foundation.shape.RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(checked=e.done,onCheckedChange={update(e.copy(done=it))});Column(Modifier.weight(1f)){Text((if(e.priority)"★ " else "")+e.title);Text(e.category+" · "+e.kind+" · "+stamp(e.at),style=MaterialTheme.typography.bodySmall,color=CategoryStore.color(cats,e.category));if(e.note.isNotBlank())Text(e.note,style=MaterialTheme.typography.bodySmall)}}}}
 if(visible.isEmpty()&&(tab!=1||detail)&&tab!=4&&(tab!=3||category.isNotBlank()))item{Text("Пока ничего нет. Нажми +, чтобы добавить.")}
 }
 }
 }
 if(manual) AlertDialog(onDismissRequest={manual=false},title={Text("Длительность фокуса")},text={OutlinedTextField(manualText,{manualText=it.filter{ch->ch.isDigit()}.take(3)},label={Text("Минуты (1–720)")},keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))},confirmButton={TextButton(enabled=(manualText.toIntOrNull()?:0) in 1..720,onClick={minutes=manualText.toInt();end=0;paused=0;persistFocus();manual=false}){Text("Сохранить")}},dismissButton={TextButton(onClick={manual=false}){Text("Отмена")}})
 if(manage) CategoryEditor(cats,{manage=false},{next,oldName,newName->cats=next;CategoryStore.save(c,next);if(oldName!=null&&newName!=null){entries=entries.map{if(it.category==oldName)it.copy(category=newName) else it};Store.save(c,entries)}})
 editor?.let{original->EntryEditor(c,original,cats.filter{it.active}.map{it.name},{editor=null},{saveEdited(it);editor=null},{remove(original);editor=null})}
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun EntryEditor(c:Context,e:Entry,activeCategories:List<String>,close:()->Unit,save:(Entry)->Unit,delete:()->Unit){
 var title by remember(e.id){mutableStateOf(e.title)};var note by remember(e.id){mutableStateOf(e.note)};var cat by remember(e.id){mutableStateOf(e.category)};var kind by remember(e.id){mutableStateOf(e.kind)};var at by remember(e.id){mutableLongStateOf(e.at)};var priority by remember(e.id){mutableStateOf(e.priority)};var repeatMask by remember(e.id){mutableIntStateOf(e.repeatMask)}
 var mode by remember(e.id){mutableStateOf(e.repeatMode)}
 var limit by remember(e.id){mutableStateOf(e.repeatLimit.toString())}
 val valid=title.isNotBlank()&&(repeatMask==0||(at!=0L&&(limit.toIntOrNull()?:0) in 1..365))
 val commit={save(e.copy(title=title.trim(),note=note,category=cat,kind=kind,at=at,priority=priority,repeatMask=repeatMask,repeatMode=mode,repeatLimit=limit.toIntOrNull()?:365))}
 androidx.activity.compose.BackHandler(onBack=close)
 Scaffold(topBar={TopAppBar(title={Text(if(e.title.isBlank())"Новая запись" else "Запись")},navigationIcon={TextButton(onClick=close){Text("‹")}},actions={TextButton(enabled=valid,onClick=commit){Text("Готово")}})},bottomBar={Surface{Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){if(e.title.isNotBlank())TextButton(onClick=delete){Text("Удалить",color=MaterialTheme.colorScheme.error)};TextButton(onClick=close){Text("Отмена")};Button(enabled=valid,onClick=commit){Text("Сохранить")}}}}){padding->Column(Modifier.padding(padding).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 TextField(title,{title=it},placeholder={Text("Название")},modifier=Modifier.fillMaxWidth(),textStyle=MaterialTheme.typography.headlineSmall,colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent));TextField(note,{note=it},placeholder={Text("Напишите что-нибудь")},modifier=Modifier.fillMaxWidth().heightIn(min=140.dp),colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent));HorizontalDivider()
 Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Задача","Событие","Заметка","Чек-лист","Привычка").forEach{k->FilterChip(selected=kind==k,onClick={kind=k},label={Text(k)})}}
 Row(Modifier.horizontalScroll(rememberScrollState())){(activeCategories+listOf(cat)).distinct().forEach{k->FilterChip(selected=cat==k,onClick={cat=k},label={Text(k)})}}
 TextButton(onClick={val d=if(at==0L)LocalDate.now() else dateOf(at);DatePickerDialog(c,{_,y,m,day->TimePickerDialog(c,{_,h,min->at=LocalDate.of(y,m+1,day).atTime(h,min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()},9,0,true).show()},d.year,d.monthValue-1,d.dayOfMonth).show()}){Text("Дата и напоминание: "+stamp(at))}
 Text("Повтор каждую неделю",style=MaterialTheme.typography.titleSmall)
 Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed{i,d->val bit=1 shl i;FilterChip(selected=(repeatMask and bit)!=0,onClick={repeatMask=repeatMask xor bit},label={Text(d)})}}
 if(repeatMask!=0){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(selected=mode=="count",onClick={mode="count";limit="10"},label={Text("Количество")});FilterChip(selected=mode=="days",onClick={mode="days";limit="30"},label={Text("Период")})};OutlinedTextField(limit,{limit=it.filter{ch->ch.isDigit()}.take(3)},label={Text(if(mode=="count")"Всего записей, включая первую" else "Дней, включая первый")},keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number),isError=(limit.toIntOrNull()?:0) !in 1..365,modifier=Modifier.fillMaxWidth());Text("От 1 до 365. Повторы только в выбранные дни недели.",style=MaterialTheme.typography.bodySmall)}
 TextButton(onClick={at=0;repeatMask=0}){Text("Убрать дату")};Row(verticalAlignment=Alignment.CenterVertically){Checkbox(priority,{priority=it});Text("Высокий приоритет")}
 }}
}
