package com.abdo.wifimanager

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class DemoDevice(val name: String, val ip: String, val mac: String, val used: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AbdoWifiApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AbdoWifiApp() {
    val context = LocalContext.current
    var gateway by remember { mutableStateOf("جارٍ اكتشاف الراوتر...") }
    var connection by remember { mutableStateOf("جارٍ فحص الاتصال") }
    var model by remember { mutableStateOf("غير معروف حتى الآن") }
    var packageGb by remember { mutableStateOf("200") }
    var notice by remember { mutableStateOf("نسخة تجريبية — بيانات الأجهزة والاستهلاك أمثلة فقط") }
    val devices = remember {
        listOf(
            DemoDevice("هاتف تجريبي 1", "192.168.8.101", "00:11:22:33:44:51", "4.2 GB"),
            DemoDevice("كمبيوتر تجريبي", "192.168.8.102", "00:11:22:33:44:52", "12.5 GB"),
            DemoDevice("هاتف تجريبي 2", "192.168.8.103", "00:11:22:33:44:53", "1.7 GB")
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            val result = withContext(Dispatchers.IO) { readGateway(context) }
            gateway = result?.first ?: "لم يتم اكتشاف بوابة الشبكة"
            connection = result?.second ?: "لا يوجد اتصال نشط أو تعذر قراءة البوابة"
            model = if (result != null) "Huawei — لم يتم تأكيد الموديل" else "غير متاح"
            delay(5000)
        }
    }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(topBar = {
            TopAppBar(title = {
                Column {
                    Text("ABDO WiFi Manager", fontWeight = FontWeight.Bold)
                    Text("إدارة ومراقبة الشبكة", style = MaterialTheme.typography.labelSmall)
                }
            })
        }) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text("حالة الراوتر", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("عنوان البوابة: $gateway")
                            Text("نوع الاتصال: $connection")
                            Text("الموديل: $model")
                            Text(notice, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Text("إعدادات الباقة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = packageGb,
                        onValueChange = { packageGb = it.filter(Char::isDigit) },
                        label = { Text("حجم الباقة بالجيجابايت") },
                        singleLine = true
                    )
                    Button(onClick = { notice = "تم حفظ الإعداد محليًا في هذه النسخة التجريبية." }) {
                        Text("حفظ")
                    }
                }
                item {
                    Text("الأجهزة (بيانات توضيحية)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                items(devices) { device ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(device.name, fontWeight = FontWeight.Bold)
                            Text("IP: ${device.ip}")
                            Text("MAC: ${device.mac}")
                            Text("استهلاك تجريبي: ${device.used}")
                            Text("حد الاستهلاك والفصل التلقائي غير متصلين بالراوتر في هذه النسخة.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Text(
                        "تنبيه: التطبيق يكتشف بوابة الاتصال فقط. لا يقرأ استهلاك الأجهزة الحقيقي ولا يحظرها. تنفيذ ذلك يعتمد على موديل Huawei وإصدار البرنامج الثابت وواجهات الإدارة الرسمية المتاحة.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun readGateway(context: Context): Pair<String, String>? {
    return try {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return null
        val properties = manager.getLinkProperties(network)
        val gateway = properties?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
            ?: return null
        val caps = manager.getNetworkCapabilities(network)
        val type = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet / كابل"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "بيانات الهاتف"
            else -> "شبكة أخرى"
        }
        gateway to type
    } catch (_: Exception) {
        null
    }
}
