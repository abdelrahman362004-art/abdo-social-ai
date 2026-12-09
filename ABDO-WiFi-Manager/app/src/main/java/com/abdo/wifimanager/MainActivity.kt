package com.abdo.wifimanager

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private data class RouterModel(val category:String,val model:String)
private val huaweiModels = listOf(
"DG8045","DG8245V","HG531 V1","HG532e","HG532n","HG630 V2","HG633","HG658 V2","HG659","DN8245V","DN8245W",
"HG8245H","HG8245Q2","HG8245W5","HG8145V5","HG8546M","EG8141A5","EG8145V5","EG8247H5",
"B310s-927","B311-221","B315s-22","B525s-23a","B535-232","B618s-22d","B818-263",
"H112-370 (5G CPE Pro)","H122-373 (5G CPE Pro 2)","H138-380 (5G CPE Pro 3)","H155-381 (5G CPE 5)",
"E5573","E5577","E5785","E5788","E6878-370","WiFi AX2","WiFi AX3","WiFi BE3","WiFi Mesh 3","WiFi Mesh 7","WiFi Q2 Pro"
).map { m -> RouterModel(when { m.startsWith("DG")||m.startsWith("HG53")||m.startsWith("HG6")||m.startsWith("DN") -> "ADSL / VDSL"; m.startsWith("HG8")||m.startsWith("EG") -> "Fiber / ONT"; m.startsWith("B") -> "4G CPE"; m.startsWith("H") -> "5G CPE"; m.startsWith("E") -> "MiFi"; else -> "WiFi / Mesh" },m) }

private val navy=Color(0xFF07111F)
private val panel=Color(0xFF112238)
private val blue=Color(0xFF168BFF)
private val cyan=Color(0xFF35D5F5)
private val muted=Color(0xFF9CB0C8)

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{AbdoWifiApp()}}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AbdoWifiApp(){
 val context= LocalContext.current
 var gateway by remember{mutableStateOf("جارٍ البحث...")}
 var connection by remember{mutableStateOf("جارٍ فحص الشبكة")}
 var model by remember{mutableStateOf("جارٍ التعرف تلقائيًا")}
 var chosen by remember{mutableStateOf<String?>(null)}
 var picker by remember{mutableStateOf(false)}
 var message by remember{mutableStateOf("اتصل بالراوتر لبدء الفحص")}
 suspend fun scan(){
  val info=withContext(Dispatchers.IO){readGateway(context)}
  gateway=info?.first?:"لم يتم العثور على الراوتر"
  connection=info?.second?:"لا يوجد اتصال نشط"
  val found=info?.first?.let{withContext(Dispatchers.IO){detectModel(it)}}
  model=chosen?:found?:"لم يتم التعرف تلقائيًا"
  message=if(found!=null)"تم اكتشاف موديل الراوتر" else "قد لا تعرض صفحة الراوتر الموديل قبل تسجيل الدخول"
 }
 LaunchedEffect(Unit){scan();while(true){delay(15000);scan()}}
 MaterialTheme(colorScheme=darkColorScheme(primary=blue,secondary=cyan,background=navy,surface=panel,onSurface=Color.White,onBackground=Color.White)){
  if(picker) AlertDialog(onDismissRequest={picker=false},containerColor=panel,title={Text("موديلات Huawei")},text={
   LazyColumn(Modifier.heightIn(max=430.dp)){items(huaweiModels.size){i->val r=huaweiModels[i];TextButton(onClick={chosen=r.model;model=r.model;picker=false;message="تم اختيار "+r.model+" يدويًا؛ يلزم اختبار توافقه."},Modifier.fillMaxWidth()){Column(Modifier.fillMaxWidth()){Text(r.model,color=Color.White);Text(r.category,color=muted)}}}}
  },confirmButton={TextButton(onClick={picker=false}){Text("إغلاق")}})
  Scaffold(containerColor=navy,topBar={TopAppBar(title={Row(verticalAlignment=Alignment.CenterVertically){Text("◉",color=cyan,style=MaterialTheme.typography.headlineLarge);Spacer(Modifier.width(10.dp));Column{Text("ABDO WiFi",fontWeight=FontWeight.ExtraBold);Text("إدارة الشبكة الذكية",color=muted,style=MaterialTheme.typography.labelSmall)}}},colors=TopAppBarDefaults.topAppBarColors(containerColor=navy))}){pad->
   LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(bottom=28.dp)){
    item{Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF102D4D))){Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("لوحة التحكم",color=muted);Row(verticalAlignment=Alignment.CenterVertically){Text("⌁",color=cyan,style=MaterialTheme.typography.displayLarge);Spacer(Modifier.width(12.dp));Column{Text("شبكتك تحت السيطرة",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.ExtraBold);Text("إدارة ومراقبة اتصال الراوتر",color=muted)}};Text("●  "+connection,color=cyan);Button(onClick={openAdmin(context,gateway)},enabled=isIp(gateway),modifier=Modifier.fillMaxWidth()){Text("فتح لوحة تحكم الراوتر ↗")}}}}
    item{Header("الراوتر المتصل","اكتشاف تلقائي");Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(20.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Info("عنوان الراوتر",gateway);Info("نوع الاتصال",connection);Info("موديل Huawei",model);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={picker=true},Modifier.weight(1f)){Text("اختيار الموديل")};Button(onClick={message="جارٍ تحديث بيانات الراوتر";},Modifier.weight(1f)){Text("تحديث ↻")}}}}}
    item{Header("أوامر الإدارة","زر مستقل لكل أمر");Column(verticalArrangement=Arrangement.spacedBy(9.dp)){Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Cmd("📱","الأجهزة المتصلة",Modifier.weight(1f)){message="جلب قائمة الأجهزة غير مربوط بعد بواجهة الراوتر."};Cmd("📊","استهلاك الأجهزة",Modifier.weight(1f)){message="قراءة الاستهلاك الحقيقي لكل جهاز غير متاحة بعد."}};Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Cmd("⏱","حد الاستهلاك",Modifier.weight(1f)){message="تحديد الحدود يحتاج دعمًا من Firmware الراوتر."};Cmd("🔔","التنبيهات",Modifier.weight(1f)){message="التنبيهات تنتظر ربط بيانات الاستهلاك."}};Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Cmd("⛔","إيقاف جهاز",Modifier.weight(1f)){message="الحظر الفعلي غير مربوط بعد."};Cmd("🔓","السماح لجهاز",Modifier.weight(1f)){message="إعادة السماح غير مربوطة بعد."}};Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){Cmd("📶","إعدادات Wi-Fi",Modifier.weight(1f),true){openAdmin(context,gateway)};Cmd("⚙","إعدادات الراوتر",Modifier.weight(1f),true){openAdmin(context,gateway)}}}}
    item{Header("الأجهزة على الشبكة","Wi-Fi و LAN");Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(20.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){Text("▣",color=cyan,style=MaterialTheme.typography.displayMedium);Text("قائمة الأجهزة ستظهر هنا",fontWeight=FontWeight.Bold);Text("لن نعرض أجهزة أو أرقام استهلاك وهمية. يلزم ربط مصدر البيانات من الراوتر.",color=muted)}}}
    item{Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF182B40)),shape=RoundedCornerShape(16.dp)){Text(message,Modifier.padding(14.dp),color=cyan,style=MaterialTheme.typography.bodySmall)};Spacer(Modifier.height(6.dp));Text("الأزرار الخاصة بالأجهزة والاستهلاك والحدود والحظر توضح أماكن الأوامر، لكنها غير مفعّلة فعليًا حتى ربط واجهة الإدارة الرسمية واختبارها على موديل الراوتر.",color=muted,style=MaterialTheme.typography.labelSmall)}
   }
  }
 }
}

@Composable private fun Header(t:String,s:String){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(t,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(s,color=muted,style=MaterialTheme.typography.labelSmall)}}
@Composable private fun Info(k:String,v:String){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(k,color=muted,modifier=Modifier.weight(1f));Text(v,fontWeight=FontWeight.SemiBold)}}
@Composable private fun Cmd(icon:String,title:String,modifier:Modifier,active:Boolean=false,action:()->Unit){OutlinedButton(onClick=action,modifier=modifier.height(78.dp),enabled=active,shape=RoundedCornerShape(17.dp),contentPadding=PaddingValues(6.dp)){Column(horizontalAlignment=Alignment.CenterHorizontally){Text(icon,style=MaterialTheme.typography.titleLarge);Text(title,style=MaterialTheme.typography.labelMedium)}}}
private fun isIp(s:String)=s.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))
private fun detectModel(g:String):String?{val body=buildString{listOf("/","/html/index.html","/index.html").forEach{p->var c:HttpURLConnection?=null;try{c=(URL("http://"+g+p).openConnection() as HttpURLConnection).apply{connectTimeout=1600;readTimeout=1600};if(c.responseCode in 200..399)append(c.inputStream.bufferedReader().use{it.readText().take(100000)})}catch(_:Exception){}finally{c?.disconnect()}}};return huaweiModels.firstOrNull{Regex("(?i)(?<![A-Z0-9])"+Regex.escape(it.model.substringBefore(" ("))+"(?![A-Z0-9])").containsMatchIn(body)}?.model}
@Suppress("DEPRECATION")
private fun readGateway(ctx:Context):Pair<String,String>?{return try{val cm=ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager;val n=cm.activeNetwork?:return null;val g=cm.getLinkProperties(n)?.routes?.firstOrNull{it.isDefaultRoute}?.gateway?.hostAddress?:return null;val c=cm.getNetworkCapabilities(n);g to when{c?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true->"Wi-Fi";c?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)==true->"Ethernet / كابل";c?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)==true->"بيانات الهاتف";else->"شبكة أخرى"}}catch(_:Exception){null}}
private fun openAdmin(ctx:Context,g:String){if(isIp(g))runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("http://"+g)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}}
