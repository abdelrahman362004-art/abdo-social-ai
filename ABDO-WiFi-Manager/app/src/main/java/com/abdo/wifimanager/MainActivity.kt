package com.abdo.wifimanager

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import java.net.HttpURLConnection
import java.net.URL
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


private data class RouterModel(val category: String, val model: String)
private val huaweiModels = listOf(
    RouterModel("ADSL / VDSL", "DG8045"), RouterModel("ADSL / VDSL", "DG8245V"),
    RouterModel("ADSL / VDSL", "HG531 V1"), RouterModel("ADSL / VDSL", "HG532e"),
    RouterModel("ADSL / VDSL", "HG532n"), RouterModel("ADSL / VDSL", "HG630 V2"),
    RouterModel("ADSL / VDSL", "HG633"), RouterModel("ADSL / VDSL", "HG658 V2"),
    RouterModel("ADSL / VDSL", "HG659"), RouterModel("ADSL / VDSL", "DN8245V"),
    RouterModel("ADSL / VDSL", "DN8245W"),
    RouterModel("Fiber / ONT", "HG8245H"), RouterModel("Fiber / ONT", "HG8245Q2"),
    RouterModel("Fiber / ONT", "HG8245W5"), RouterModel("Fiber / ONT", "HG8145V5"),
    RouterModel("Fiber / ONT", "HG8546M"), RouterModel("Fiber / ONT", "EG8141A5"),
    RouterModel("Fiber / ONT", "EG8145V5"), RouterModel("Fiber / ONT", "EG8247H5"),
    RouterModel("4G / 4G+ CPE", "B310s-927"), RouterModel("4G / 4G+ CPE", "B311-221"),
    RouterModel("4G / 4G+ CPE", "B315s-22"), RouterModel("4G / 4G+ CPE", "B525s-23a"),
    RouterModel("4G / 4G+ CPE", "B535-232"), RouterModel("4G / 4G+ CPE", "B618s-22d"),
    RouterModel("4G / 4G+ CPE", "B818-263"),
    RouterModel("5G CPE", "H112-370 (5G CPE Pro)"), RouterModel("5G CPE", "H122-373 (5G CPE Pro 2)"),
    RouterModel("5G CPE", "H138-380 (5G CPE Pro 3)"), RouterModel("5G CPE", "H155-381 (5G CPE 5)"),
    RouterModel("MiFi 4G", "E5573"), RouterModel("MiFi 4G", "E5577"),
    RouterModel("MiFi 4G", "E5785"), RouterModel("MiFi 4G", "E5788"),
    RouterModel("MiFi 5G", "E6878-370"),
    RouterModel("WiFi / Mesh", "WiFi AX2"), RouterModel("WiFi / Mesh", "WiFi AX3"),
    RouterModel("WiFi / Mesh", "WiFi BE3"), RouterModel("WiFi / Mesh", "WiFi Mesh 3"),
    RouterModel("WiFi / Mesh", "WiFi Mesh 7"), RouterModel("WiFi / Mesh", "WiFi Q2 Pro")
)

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
    var model by remember { mutableStateOf("لم يتم اختيار الموديل") }
    var selectedModel by remember { mutableStateOf<String?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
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
            val detected = result?.first?.let { withContext(Dispatchers.IO) { detectHuaweiModel(it) } }
            model = selectedModel ?: detected ?: if (result != null) "لم يتم التعرف تلقائيًا — قد لا تعرض صفحة الراوتر الموديل" else "غير متاح"
            if (detected != null && selectedModel == null) notice = "تم التعرف تلقائيًا على موديل الراوتر من صفحة الإدارة."
            delay(5000)
        }
    }

    if (showModelPicker) {
        AlertDialog(
            onDismissRequest = { showModelPicker = false },
            title = { Text("اختار موديل Huawei") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(huaweiModels) { router ->
                        TextButton(onClick = {
                            selectedModel = router.model
                            model = router.model
                            showModelPicker = false
                            notice = "تم اختيار " + router.model + ". اختيار الموديل لا يعني أن التحكم الفعلي مدعوم بعد."
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(router.model, fontWeight = FontWeight.SemiBold)
                                Text(router.category, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModelPicker = false }) { Text("إغلاق") } }
        )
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
                            Text("الموديل المكتشف تلقائيًا: $model")
                            OutlinedButton(onClick = { showModelPicker = true }) { Text("اختيار يدوي (احتياطي)") }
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


private fun detectHuaweiModel(gateway: String): String? {
    val pages = listOf("/", "/html/index.html", "/index.html")
    val pageText = buildString {
        for (path in pages) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("http://$gateway$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1800
                    readTimeout = 1800
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "ABDO-WiFi-Manager/0.6")
                }
                if (connection.responseCode in 200..399) {
                    append(connection.inputStream.bufferedReader().use { it.readText().take(180_000) })
                }
            } catch (_: Exception) {
                // Some routers block unauthenticated status-page requests.
            } finally {
                connection?.disconnect()
            }
        }
    }
    if (pageText.isBlank()) return null
    val normalized = pageText.replace("&nbsp;", " ").replace("&quot;", "\"")
    return huaweiModels.firstOrNull { router ->
        Regex("(?i)(?<![A-Z0-9])" + Regex.escape(router.model.substringBefore(" (")) + "(?![A-Z0-9])")
            .containsMatchIn(normalized)
    }?.model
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
