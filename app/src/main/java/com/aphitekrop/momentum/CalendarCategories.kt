package com.aphitekrop.momentum
import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Category(val name:String,val shade:Long,val active:Boolean=true)
object CategoryStore {
 val palette=listOf(0xFFBBA4F5,0xFF75B9F5,0xFF45C9B0,0xFFF29AB9,0xFFF1B85D,0xFF8ACB79,0xFFB4A0D0,0xFFE88E70,0xFF9CAFC3)
 fun load(c:Context):List<Category> = runCatching {val raw=Store.prefs(c).getString("categories",null)?:return categories.mapIndexed{i,n->Category(n,palette[i%palette.size])};val a=JSONArray(raw);(0 until a.length()).map{val j=a.getJSONObject(it);Category(j.getString("name"),j.getLong("shade"),j.getBoolean("active"))}}.getOrDefault(categories.mapIndexed{i,n->Category(n,palette[i%palette.size])})
 fun save(c:Context,items:List<Category>){val a=JSONArray();items.forEach{a.put(JSONObject().put("name",it.name).put("shade",it.shade).put("active",it.active))};Store.prefs(c).edit().putString("categories",a.toString()).apply()}
 fun color(items:List<Category>,name:String)=Color(items.find{it.name==name}?.shade?:0xFF9CAFC3)
}
@Composable fun MonthGrid(month:YearMonth,entries:List<Entry>,cats:List<Category>,change:(YearMonth)->Unit,open:(LocalDate)->Unit){
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
 Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick={change(month.minusMonths(1))}){Text("‹")};Text(month.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("ru"))),modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);TextButton(onClick={change(month.plusMonths(1))}){Text("›")}}
 Row{listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach{Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,fontSize=11.sp)}}}
 val offset=month.atDay(1).dayOfWeek.value-1
 val weeks=(offset+month.lengthOfMonth()+6)/7
 repeat(weeks){week->Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){repeat(7){col->
 val day=week*7+col-offset+1
 if(day !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f).height(78.dp)) else {
 val date=month.atDay(day);val tasks=entries.filter{it.at!=0L&&dateOf(it.at)==date}.sortedBy{it.at}
 val shape=RoundedCornerShape(8.dp)
 Column(Modifier.weight(1f).height(78.dp).background(MaterialTheme.colorScheme.surfaceVariant,shape).border(1.dp,if(date==LocalDate.now())MaterialTheme.colorScheme.primary else Color.Transparent,shape).clickable{open(date)}.padding(4.dp)){
 Text(day.toString(),fontSize=12.sp,color=if(date==LocalDate.now())MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
 tasks.take(2).forEach{e->Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(5.dp).background(CategoryStore.color(cats,e.category),RoundedCornerShape(3.dp)));Spacer(Modifier.width(2.dp));Text((if(e.done)"✓ " else "")+e.title,fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}}
 if(tasks.size>2)Text("+${tasks.size-2}",fontSize=9.sp)
 }
 }
 }}}
 TextButton(onClick={change(YearMonth.now())}){Text("Текущий месяц")}
 }
}
@Composable fun CategoryEditor(cats:List<Category>,close:()->Unit,save:(List<Category>,String?,String?)->Unit){
 var editing by remember{mutableStateOf<Category?>(null)}
 var name by remember{mutableStateOf("")}
 var shade by remember{mutableLongStateOf(CategoryStore.palette.first())}
 AlertDialog(onDismissRequest=close,title={Text("Категории")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
 cats.forEach{cat->Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(12.dp).background(Color(cat.shade),RoundedCornerShape(6.dp)));Text(cat.name+if(cat.active)"" else " (архив)",modifier=Modifier.weight(1f).padding(start=6.dp),fontSize=13.sp);TextButton(onClick={editing=cat;name=cat.name;shade=cat.shade}){Text("✎")};TextButton(enabled=!cat.active||cats.count{it.active}>1,onClick={save(cats.map{if(it.name==cat.name)it.copy(active=!it.active) else it},null,null)}){Text(if(cat.active)"−" else "+")}}}
 HorizontalDivider()
 Text(if(editing==null)"Новая категория" else "Редактирование")
 OutlinedTextField(name,{name=it},label={Text("Название")},singleLine=true)
 Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){CategoryStore.palette.forEach{v->Box(Modifier.size(26.dp).background(Color(v),RoundedCornerShape(13.dp)).border(if(shade==v)3.dp else 0.dp,MaterialTheme.colorScheme.onSurface,RoundedCornerShape(13.dp)).clickable{shade=v})}}
 Button(enabled=name.isNotBlank()&&cats.none{it.name.equals(name.trim(),true)&&it.name!=editing?.name},onClick={val old=editing;val next=Category(name.trim(),shade,old?.active?:true);save(if(old==null)cats+next else cats.map{if(it.name==old.name)next else it},old?.name,next.name);editing=null;name=""}){Text("Сохранить категорию")}
 }},confirmButton={TextButton(onClick=close){Text("Готово")}})
}
