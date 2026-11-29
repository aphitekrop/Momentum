// Copyright (c) 2026 aphitekrop. All rights reserved.
// https://github.com/aphitekrop/Momentum
package com.aphitekrop.momentum
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

data class Entry(val id:String=UUID.randomUUID().toString(),val title:String="",val category:String="Личное",val kind:String="Задача",val note:String="",val at:Long=0,val done:Boolean=false,val priority:Boolean=false,val repeatMask:Int=0,val series:String="",val repeatMode:String="days",val repeatLimit:Int=365,val checks:List<CheckItem> = emptyList())
data class CheckItem(val text:String,val done:Boolean=false)
fun readChecks(j:JSONObject):List<CheckItem>{val a=j.optJSONArray("checks")?:return emptyList();return (0 until a.length()).map{val x=a.getJSONObject(it);CheckItem(x.getString("text"),x.optBoolean("done"))}}
object Store {
 fun prefs(c:Context)=c.getSharedPreferences("momentum",0)
 fun load(c:Context):List<Entry> = runCatching { val a=JSONArray(prefs(c).getString("entries","[]")); (0 until a.length()).map { val j=a.getJSONObject(it); Entry(j.getString("id"),j.getString("title"),j.getString("category"),j.getString("kind"),j.optString("note"),j.optLong("at"),j.optBoolean("done"),j.optBoolean("priority"),j.optInt("repeatMask"),j.optString("series"),j.optString("repeatMode","days"),j.optInt("repeatLimit",365),readChecks(j)) } }.getOrDefault(emptyList())
 fun save(c:Context, entries:List<Entry>) { val a=JSONArray(); entries.forEach { e->a.put(JSONObject().put("id",e.id).put("title",e.title).put("category",e.category).put("kind",e.kind).put("note",e.note).put("at",e.at).put("done",e.done).put("priority",e.priority).put("repeatMask",e.repeatMask).put("series",e.series).put("repeatMode",e.repeatMode).put("repeatLimit",e.repeatLimit).put("checks",JSONArray(e.checks.map{JSONObject().put("text",it.text).put("done",it.done)}))) }; prefs(c).edit().putString("entries",a.toString()).apply(); MomentumWidget.refresh(c) }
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
 var backup by remember { mutableStateOf(false) }
 var manage by remember { mutableStateOf(false) }
 var month by remember { mutableStateOf(YearMonth.now()) }
 var detail by remember { mutableStateOf(false) }
 var tab by remember { mutableIntStateOf(0) }
 var viewing by remember { mutableStateOf<String?>(null) }
 var typeFilter by remember { mutableStateOf("Все типы") }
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
 val generated=(1..span).asSequence().map{start.plusDays(it.toLong())}.filter{(first.repeatMask and (1 shl (it.dayOfWeek.value-1)))!=0}.take(if(first.repeatMode=="count")(first.repeatLimit-1).coerceAtLeast(0) else Int.MAX_VALUE).map{d->first.copy(id=UUID.randomUUID().toString(),at=d.toInstant().toEpochMilli(),done=false,checks=first.checks.map{it.copy(done=false)})}.toList()
 val fresh=generated.filter{g->entries.none{it.series==series&&it.at==g.at}}
 entries=entries+fresh;Store.save(c,entries);fresh.forEach{Reminders.schedule(c,it)}
 }
 }
 fun remove(e:Entry){entries=entries.filterNot{it.id==e.id};Store.save(c,entries);Reminders.cancel(c,e.id)}
 val dark=theme=="dark"||(theme=="system"&&isSystemInDarkTheme())
 MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFBBA4F5),background=Color.Black,surface=Color(0xFF181818),surfaceVariant=Color(0xFF242424)) else lightColorScheme(primary=Color(0xFF6946AD),background=Color(0xFFF7F7F7),surface=Color.White,surfaceVariant=Color(0xFFEDEDED))){
 if(editor==null&&viewing==null){
 Scaffold(topBar={TopAppBar(title={Text("Momentum")},actions={TextButton(onClick={theme=when(theme){"system"->"dark";"dark"->"light";else->"system"};Store.prefs(c).edit().putString("theme",theme).apply()}){Text(when(theme){"dark"->"Тёмная";"light"->"Светлая";else->"Системная"})}})},bottomBar={NavigationBar { listOf("Сегодня","Календарь","Задачи","Проекты","Прогресс").forEachIndexed { i,s->NavigationBarItem(selected=tab==i,onClick={tab=i;category="";if(i==1)detail=false},icon={Text(listOf("⌂","▦","✓","▤","▥")[i],modifier=Modifier.semantics{contentDescription=s},style=MaterialTheme.typography.headlineSmall)}) } }},floatingActionButton={FloatingActionButton(onClick={editor=Entry(category=category.ifBlank{cats.firstOrNull{it.active}?.name?:"Личное"},at=if(tab==1)(if(detail)selected else if(month==YearMonth.now())LocalDate.now() else month.atDay(1)).atTime(9,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else 0)}){Text("+")}}){pad->
 val today=LocalDate.now()
 val overdue=entries.count{!it.done&&it.at>0&&it.at<System.currentTimeMillis()&&it.kind!="Заметка"}
 val daily=entries.filter{it.at==0L||dateOf(it.at)==today||(!it.done&&dateOf(it.at)<today)}
 val visible=entries.filter{e->when(tab){0->e.at==0L||dateOf(e.at)==today||(!e.done&&dateOf(e.at)<today);1->detail&&e.at!=0L&&dateOf(e.at)==selected;2->(filter=="Все"||filter=="Активные"&&!e.done||filter=="Готовые"&&e.done||filter=="Просроченные"&&!e.done&&e.at>0&&e.at<System.currentTimeMillis()&&e.kind!="Заметка")&&(typeFilter=="Все типы"||e.kind==typeFilter)&&(e.title.contains(search,true)||e.note.contains(search,true)||e.checks.any{it.text.contains(search,true)});3->e.category==category;else->false}}.sortedWith(compareBy<Entry>{it.done}.thenByDescending{it.priority}.thenBy{if(it.at==0L)Long.MAX_VALUE else it.at})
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
 if(tab==2){item{OutlinedTextField(search,{search=it},label={Text("Поиск")},modifier=Modifier.fillMaxWidth());Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Все типы","Задача","План","Событие","Заметка","Чек-лист","Привычка").forEach{k->FilterChip(selected=typeFilter==k,onClick={typeFilter=k},label={Text(k)})}};Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Все","Активные","Готовые","Просроченные").forEach{f->FilterChip(selected=filter==f,onClick={filter=f},label={Text(f)})}}}}
 if(tab==3&&category.isBlank()){item{TextButton(onClick={manage=true}){Text("Управление категориями")}};items(cats.filter{it.active}.map{it.name}){cat->Card(onClick={category=cat},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text(cat,color=CategoryStore.color(cats,cat));Text("Активные: "+entries.count{it.category==cat&&!it.done}+" · Выполнено: "+entries.count{it.category==cat&&it.done},style=MaterialTheme.typography.bodySmall);Text("Просрочено: "+entries.count{it.category==cat&&!it.done&&it.at>0&&it.at<System.currentTimeMillis()&&it.kind!="Заметка"},style=MaterialTheme.typography.bodySmall)}}}}
 if(tab==3&&category.isNotBlank()){item{TextButton(onClick={category=""}){Text("‹ Все проекты")};Text(category)}}
 if(tab==4){item{TextButton(onClick={backup=true}){Text("Резервная копия и восстановление")}};item{TextButton(onClick={val m=c.getSystemService(android.appwidget.AppWidgetManager::class.java);if(m.isRequestPinAppWidgetSupported){m.requestPinAppWidget(android.content.ComponentName(c,MomentumWidget::class.java),null,null)}else{android.widget.Toast.makeText(c,"Удерживай пустое место рабочего стола → Виджеты → Momentum",android.widget.Toast.LENGTH_LONG).show()}}){Text("＋ Добавить виджет на экран")}};items(cats.map{it.name}){cat->Text(cat+": "+entries.count{it.category==cat&&it.done}+" / "+entries.count{it.category==cat})};item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){TextButton(onClick={runCatching{c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/aphitekrop/Momentum")))}}){Text("© 2026 aphitekrop · GitHub",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}}
 items(visible,key={it.id}){e->Card(onClick={viewing=e.id},modifier=Modifier.fillMaxWidth(),shape=androidx.compose.foundation.shape.RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(checked=e.done,onCheckedChange={update(e.copy(done=it,checks=e.checks.map{x->x.copy(done=it)}))});Column(Modifier.weight(1f)){Text((if(e.priority)"★ " else "")+e.title);Text(e.category+" · "+e.kind+" · "+stamp(e.at),style=MaterialTheme.typography.bodySmall,color=CategoryStore.color(cats,e.category));if(e.note.isNotBlank())Text(e.note,style=MaterialTheme.typography.bodySmall,maxLines=2);if(e.checks.isNotEmpty()){Text("Пункты: "+e.checks.count{it.done}+" / "+e.checks.size);LinearProgressIndicator(progress={e.checks.count{it.done}.toFloat()/e.checks.size},modifier=Modifier.fillMaxWidth())}}}}}
 if(visible.isEmpty()&&(tab!=1||detail)&&tab!=4&&(tab!=3||category.isNotBlank()))item{Text("Пока ничего нет. Нажми +, чтобы добавить.")}
 }
 }
 }
 if(manual) AlertDialog(onDismissRequest={manual=false},title={Text("Длительность фокуса")},text={OutlinedTextField(manualText,{manualText=it.filter{ch->ch.isDigit()}.take(3)},label={Text("Минуты (1–720)")},keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))},confirmButton={TextButton(enabled=(manualText.toIntOrNull()?:0) in 1..720,onClick={minutes=manualText.toInt();end=0;paused=0;persistFocus();manual=false}){Text("Сохранить")}},dismissButton={TextButton(onClick={manual=false}){Text("Отмена")}})
 if(backup) BackupDialog(c,{backup=false},{entries=Store.load(c);cats=CategoryStore.load(c);theme=Store.prefs(c).getString("theme","system")!!;minutes=Store.prefs(c).getInt("focusMinutes",25);end=0;paused=0;persistFocus()})
 if(manage) CategoryEditor(cats,{manage=false},{next,oldName,newName->cats=next;CategoryStore.save(c,next);if(oldName!=null&&newName!=null){entries=entries.map{if(it.category==oldName)it.copy(category=newName) else it};Store.save(c,entries)}})
 if(editor==null)entries.find{it.id==viewing}?.let{e->EntryView(c,e,CategoryStore.color(cats,e.category),{viewing=null},{editor=e},{update(it)},{val copy=e.copy(id=UUID.randomUUID().toString(),done=false,series="",repeatMask=0,checks=e.checks.map{it.copy(done=false)});editor=copy;viewing=null})}
 editor?.let{original->EntryEditor(c,original,cats.filter{it.active}.map{it.name},{editor=null},{saveEdited(it);viewing=it.id;editor=null},{remove(original);editor=null;viewing=null})}
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun EntryEditor(c:Context,e:Entry,activeCategories:List<String>,close:()->Unit,save:(Entry)->Unit,delete:()->Unit){
 var title by remember(e.id){mutableStateOf(e.title)};var note by remember(e.id){mutableStateOf(e.note)};var cat by remember(e.id){mutableStateOf(e.category)};var kind by remember(e.id){mutableStateOf(e.kind)};var at by remember(e.id){mutableLongStateOf(e.at)};var priority by remember(e.id){mutableStateOf(e.priority)};var repeatMask by remember(e.id){mutableIntStateOf(e.repeatMask)}
 var checks by remember(e.id){mutableStateOf(e.checks)}
 var newCheck by remember(e.id){mutableStateOf("")}
 var mode by remember(e.id){mutableStateOf(e.repeatMode)}
 var limit by remember(e.id){mutableStateOf(e.repeatLimit.toString())}
 val valid=title.isNotBlank()&&(repeatMask==0||(at!=0L&&(limit.toIntOrNull()?:0) in 1..365))
 val commit={save(e.copy(title=title.trim(),note=note,category=cat,kind=kind,at=at,priority=priority,repeatMask=repeatMask,repeatMode=mode,repeatLimit=limit.toIntOrNull()?:365,checks=checks,done=if(kind!="Заметка"&&checks.isNotEmpty())checks.all{it.done} else e.done))}
 androidx.activity.compose.BackHandler(onBack=close)
 Scaffold(topBar={TopAppBar(title={Text(if(e.title.isBlank())"Новая запись" else "Запись")},navigationIcon={TextButton(onClick=close){Text("‹")}},actions={TextButton(enabled=valid,onClick=commit){Text("Готово")}})},bottomBar={Surface{Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){if(e.title.isNotBlank())TextButton(onClick=delete){Text("Удалить",color=MaterialTheme.colorScheme.error)};TextButton(onClick=close){Text("Отмена")};Button(enabled=valid,onClick=commit){Text("Сохранить")}}}}){padding->Column(Modifier.padding(padding).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 TextField(title,{title=it},placeholder={Text("Название")},modifier=Modifier.fillMaxWidth(),textStyle=MaterialTheme.typography.headlineSmall,colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent));TextField(note,{note=it},placeholder={Text("Напишите что-нибудь")},modifier=Modifier.fillMaxWidth().heightIn(min=140.dp),colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent));HorizontalDivider()
 Text("Тип записи",style=MaterialTheme.typography.titleMedium)
 Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Задача","План","Событие","Заметка","Чек-лист","Привычка").forEach{k->FilterChip(selected=kind==k,onClick={kind=k},label={Text(k)})}}
 if(kind!="Заметка"){Text(if(kind=="План")"Этапы плана" else "Подзадачи и пункты",style=MaterialTheme.typography.titleMedium);Text("Пункты · "+checks.count{it.done}+" / "+checks.size,style=MaterialTheme.typography.titleMedium);checks.forEachIndexed{i,x->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(x.done,{v->checks=checks.mapIndexed{j,y->if(i==j)y.copy(done=v) else y}});TextField(x.text,{v->checks=checks.mapIndexed{j,y->if(i==j)y.copy(text=v) else y}},modifier=Modifier.weight(1f),singleLine=true);TextButton(onClick={checks=checks.filterIndexed{j,_->j!=i}}){Text("×")}}};OutlinedTextField(newCheck,{newCheck=it},label={Text("Новый пункт или список строк")},modifier=Modifier.fillMaxWidth());TextButton(enabled=newCheck.isNotBlank(),onClick={checks=checks+newCheck.lines().filter{it.isNotBlank()}.map{CheckItem(it.trim())};newCheck=""}){Text("＋ Добавить пункты")}}
 HorizontalDivider();Text("Категория",style=MaterialTheme.typography.titleMedium)
 Row(Modifier.horizontalScroll(rememberScrollState())){(activeCategories+listOf(cat)).distinct().forEach{k->FilterChip(selected=cat==k,onClick={cat=k},label={Text(k)})}}
 HorizontalDivider();Text("Расписание и напоминание",style=MaterialTheme.typography.titleMedium)
 TextButton(onClick={val d=if(at==0L)LocalDate.now() else dateOf(at);DatePickerDialog(c,{_,y,m,day->TimePickerDialog(c,{_,h,min->at=LocalDate.of(y,m+1,day).atTime(h,min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()},9,0,true).show()},d.year,d.monthValue-1,d.dayOfMonth).show()}){Text("Дата и напоминание: "+stamp(at))}
 HorizontalDivider();Text("Повтор каждую неделю",style=MaterialTheme.typography.titleSmall)
 Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed{i,d->val bit=1 shl i;FilterChip(selected=(repeatMask and bit)!=0,onClick={repeatMask=repeatMask xor bit},label={Text(d)})}}
 if(repeatMask!=0){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(selected=mode=="count",onClick={mode="count";limit="10"},label={Text("Количество")});FilterChip(selected=mode=="days",onClick={mode="days";limit="30"},label={Text("Период")})};OutlinedTextField(limit,{limit=it.filter{ch->ch.isDigit()}.take(3)},label={Text(if(mode=="count")"Всего записей, включая первую" else "Дней, включая первый")},keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number),isError=(limit.toIntOrNull()?:0) !in 1..365,modifier=Modifier.fillMaxWidth());Text("От 1 до 365. Повторы только в выбранные дни недели.",style=MaterialTheme.typography.bodySmall)}
 TextButton(onClick={at=0;repeatMask=0}){Text("Убрать дату")};HorizontalDivider();Text("Приоритет",style=MaterialTheme.typography.titleMedium);Row(verticalAlignment=Alignment.CenterVertically){Checkbox(priority,{priority=it});Text("Высокий приоритет")}
 }}
}

fun backupText(c:Context):String {val p=Store.prefs(c);return JSONObject().put("format","Momentum").put("version",1).put("entries",JSONArray(p.getString("entries","[]"))).put("categories",p.getString("categories",null)?: "").put("theme",p.getString("theme","system")).put("focusMinutes",p.getInt("focusMinutes",25)).toString()}
fun restoreBackup(c:Context,raw:String){
 val j=JSONObject(raw);require(j.getString("format")=="Momentum"&&j.getInt("version")==1)
 val a=j.getJSONArray("entries");val ids=mutableSetOf<String>()
 for(i in 0 until a.length()){val x=a.getJSONObject(i);require(ids.add(x.getString("id")));x.getString("title");x.getString("category");x.getString("kind");readChecks(x)}
 val cats=j.getString("categories");if(cats.isNotEmpty()){val arr=JSONArray(cats);for(i in 0 until arr.length()){val x=arr.getJSONObject(i);x.getString("name");x.getLong("shade");x.getBoolean("active")}}
 val theme=j.getString("theme");require(theme in listOf("system","dark","light"));val minutes=j.getInt("focusMinutes");require(minutes in 1..720)
 Store.load(c).forEach{Reminders.cancel(c,it.id)}
 val p=Store.prefs(c).edit().putString("entries",a.toString()).putString("theme",theme).putInt("focusMinutes",minutes).putLong("focusEnd",0).putLong("focusPaused",0)
 if(cats.isEmpty())p.remove("categories") else p.putString("categories",cats)
 check(p.commit());Store.load(c).forEach{Reminders.schedule(c,it)};MomentumWidget.refresh(c)
}
@Composable fun BackupDialog(c:Context,close:()->Unit,restored:()->Unit){
 var raw by remember{mutableStateOf("")};var message by remember{mutableStateOf("")};var confirm by remember{mutableStateOf(false)}
 val clipboard=c.getSystemService(android.content.ClipboardManager::class.java)
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)message=runCatching{c.contentResolver.openOutputStream(uri)?.use{it.write(backupText(c).toByteArray(Charsets.UTF_8))}?:error("Файл недоступен");"Копия сохранена"}.getOrElse{"Ошибка сохранения: "+it.message}}
 val importFile=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)message=runCatching{raw=c.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}?:error("Файл недоступен");confirm=true;"Файл прочитан"}.getOrElse{"Ошибка чтения: "+it.message}}
 AlertDialog(onDismissRequest=close,title={Text("Резервная копия")},text={Column(Modifier.verticalScroll(rememberScrollState())){
 Text("Сохрани файл вне приложения перед удалением. Копия содержит личные записи без шифрования.")
 TextButton(onClick={export.launch("Momentum-backup.json")}){Text("Сохранить файл")}
 TextButton(onClick={importFile.launch(arrayOf("application/json","text/plain","application/octet-stream"))}){Text("Открыть файл")}
 TextButton(onClick={clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Momentum backup",backupText(c)));message="Скопировано. Сохрани текст вне приложения."}){Text("Копировать данные")}
 TextButton(onClick={raw=clipboard.primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty()}){Text("Вставить данные")}
 OutlinedTextField(raw,{raw=it},label={Text("Текст резервной копии")},maxLines=4,modifier=Modifier.fillMaxWidth())
 TextButton(enabled=raw.isNotBlank(),onClick={confirm=true}){Text("Восстановить данные")}
 Text(message)
 }},confirmButton={TextButton(onClick=close){Text("Готово")}})
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Заменить текущие данные?")},text={Text("Восстановление заменит задачи и категории. Сначала сохрани текущую копию, если она нужна.")},confirmButton={TextButton(onClick={confirm=false;message=runCatching{restoreBackup(c,raw);restored();"Данные восстановлены"}.getOrElse{"Ошибка восстановления: "+it.message}}){Text("Заменить")}},dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun EntryView(c:Context,e:Entry,color:Color,close:()->Unit,edit:()->Unit,update:(Entry)->Unit,duplicate:()->Unit){
 androidx.activity.compose.BackHandler(onBack=close)
 Scaffold(topBar={TopAppBar(title={Text(e.kind)},navigationIcon={IconButton(onClick=close){Text("‹",style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics{contentDescription="Назад"})}},actions={IconButton(onClick=edit){Text("✎",style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics{contentDescription="Редактировать"})}})}){pad->
 Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
 Text(e.title,style=MaterialTheme.typography.headlineLarge)
 Text(e.category,color=color)
 if(e.kind!="Заметка"){Row(verticalAlignment=Alignment.CenterVertically){Checkbox(e.done,{v->update(e.copy(done=v,checks=e.checks.map{it.copy(done=v)}))});Text(if(e.done)"Выполнено" else if(e.at>0&&e.at<System.currentTimeMillis())"Просрочено" else "Активно")}}
 if(e.note.isNotBlank()){HorizontalDivider();Text("Описание",style=MaterialTheme.typography.titleMedium);androidx.compose.foundation.text.selection.SelectionContainer{Text(e.note)}}
 if(e.checks.isNotEmpty()){HorizontalDivider();Text(if(e.kind=="План")"Этапы плана" else "Пункты",style=MaterialTheme.typography.titleMedium);Text("${e.checks.count{it.done}} / ${e.checks.size}");LinearProgressIndicator(progress={e.checks.count{it.done}.toFloat()/e.checks.size},modifier=Modifier.fillMaxWidth());e.checks.forEachIndexed{i,x->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(x.done,{v->val next=e.checks.mapIndexed{j,y->if(i==j)y.copy(done=v) else y};update(e.copy(checks=next,done=next.all{it.done}))});Text(x.text,modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge.copy(textDecoration=if(x.done)androidx.compose.ui.text.style.TextDecoration.LineThrough else androidx.compose.ui.text.style.TextDecoration.None))}}}
 HorizontalDivider();Text("Расписание",style=MaterialTheme.typography.titleMedium);Text(stamp(e.at))
 if(e.repeatMask!=0){Text("Повтор: "+listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").filterIndexed{i,_->(e.repeatMask and (1 shl i))!=0}.joinToString(", "));Text(if(e.repeatMode=="count")"Серия: ${e.repeatLimit} записей" else "Период: ${e.repeatLimit} дней")}
 Text(if(e.priority)"Высокий приоритет" else "Обычный приоритет")
 HorizontalDivider()
 TextButton(onClick={val clip=c.getSystemService(android.content.ClipboardManager::class.java);clip.setPrimaryClip(android.content.ClipData.newPlainText(e.title,listOf(e.title,e.note,e.checks.joinToString("\n"){(if(it.done)"[x] " else "[ ] ")+it.text}).filter{it.isNotBlank()}.joinToString("\n")));android.widget.Toast.makeText(c,"Запись скопирована",android.widget.Toast.LENGTH_SHORT).show()}){Text("Копировать запись")}
 TextButton(onClick=duplicate){Text("Создать копию")}
 }
 }
}
