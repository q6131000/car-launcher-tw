package com.maomao.carlauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.BatteryManager
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var clockText: TextView
    private lateinit var dateText: TextView
    private lateinit var speedText: TextView
    private lateinit var gpsText: TextView
    private lateinit var weatherText: TextView
    private lateinit var radioPanel: View
    private lateinit var stationText: TextView
    private lateinit var btnPlayPause: Button
    private lateinit var statusText: TextView
    private lateinit var homeCards: View
    private lateinit var cardPlayPause: Button
    private lateinit var fmStationText: TextView
    private var statusWeather = ""
    private var statusGps = "GPS 定位中"

    private var lastLocation: Location? = null
    private var lastWeatherAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    // ---- 收音機：台灣電台清單（串流網址於 2026-12-29 逐一驗證可連線）----
    // 開車最實用的警廣放第一台，一開收音機就是路況。想換台改這裡即可。
    private val stations = listOf(
        "警廣全國治安交通網 FM104.9" to "https://stream.pbs.gov.tw/live/PBS/playlist.m3u8",
        "中廣流行網 i like radio" to "https://n03.rcs.revma.com/aw9uqyxy2tzuv",
        "中廣音樂網 i radio" to "https://n03.rcs.revma.com/ndk05tyy2tzuv",
        "飛碟電台 UFO" to "https://n10.rcs.revma.com/em90w4aeewzuv",
        "ICRT FM100.7" to "https://n27a-eu.rcs.revma.com/nkdfurztxp3vv",
        "News98 九八新聞台" to "https://n17a-eu.rcs.revma.com/pntx1639ntzuv",
        "中廣新聞網" to "https://n03.rcs.revma.com/78fm9wyy2tzuv",
        "亞洲電台 AsiaFM" to "https://n13.rcs.revma.com/xpgtqc74hv8uv"
    )
    private var stationIndex = 0
    private var player: MediaPlayer? = null
    private var isPlaying = false

    // ---- 6 個快捷鍵預設值（長按可更換）----
    private val defaultShortcuts = listOf(
        "Google 地圖" to "com.google.android.apps.maps",
        "YouTube" to "com.google.android.youtube",
        "Spotify" to "com.spotify.music",
        "LINE" to "jp.naver.line.android",
        "Chrome" to "com.android.chrome",
        "設定" to "com.android.settings"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        clockText = findViewById(R.id.clockText)
        dateText = findViewById(R.id.dateText)
        speedText = findViewById(R.id.speedText)
        gpsText = findViewById(R.id.gpsText)
        weatherText = findViewById(R.id.weatherText)
        radioPanel = findViewById(R.id.radioPanel)
        stationText = findViewById(R.id.stationText)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        statusText = findViewById(R.id.statusText)
        homeCards = findViewById(R.id.homeCards)
        cardPlayPause = findViewById(R.id.cardPlayPause)
        fmStationText = findViewById(R.id.fmStationText)

        setupWebView()
        setupButtons()
        setupShortcuts()
        startClock()
        requestLocationPermission()
        showHome()
    }

    // ---------- WebView / 地圖 / YouTube ----------

    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setGeolocationEnabled(true)
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?, callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }
        }
    }

    private fun showHome() {
        radioPanel.visibility = View.GONE
        webView.visibility = View.GONE
        homeCards.visibility = View.VISIBLE
    }

    private fun showMap(query: String? = null) {
        radioPanel.visibility = View.GONE
        homeCards.visibility = View.GONE
        webView.visibility = View.VISIBLE
        val url = if (query.isNullOrBlank()) {
            val lat = lastLocation?.latitude ?: 25.0330
            val lon = lastLocation?.longitude ?: 121.5654
            "https://maps.google.com/maps?q=$lat,$lon&z=15&output=embed"
        } else {
            "https://maps.google.com/maps?q=${encode(query)}&output=embed"
        }
        // Google Maps Embed 只能放在 iframe 裡，直接 loadUrl 會顯示錯誤訊息
        val html = """
            <html><head><meta name="viewport" content="width=device-width, initial-scale=1">
            <style>html,body{margin:0;padding:0;height:100%}iframe{border:0;width:100%;height:100%}</style>
            </head><body><iframe src="$url" allowfullscreen loading="lazy"></iframe></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://maps.google.com/", html, "text/html", "UTF-8", null)
    }

    /** 優先開啟車機上的 YouTube App（原生版），沒裝才退回 WebView 網頁版 */
    private fun showYoutube(query: String? = null) {
        radioPanel.visibility = View.GONE
        homeCards.visibility = View.GONE
        webView.visibility = View.VISIBLE
        val uri = if (query.isNullOrBlank()) Uri.parse("https://www.youtube.com/")
        else Uri.parse("https://www.youtube.com/results?search_query=${encode(query)}")
        val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.youtube")
        }
        try {
            startActivity(appIntent)
        } catch (e: Exception) {
            val url = if (query.isNullOrBlank()) "https://m.youtube.com/"
            else "https://m.youtube.com/results?search_query=${encode(query)}"
            webView.loadUrl(url)
        }
    }

    private fun updateStatusBar() {
        val time = SimpleDateFormat("HH:mm", Locale.TAIWAN).format(Date())
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val mv = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val volt = if (mv > 0) "🔋 ${"%.1f".format(mv / 1000f)}V  " else ""
        val radio = if (isPlaying) "  📻 ${stations[stationIndex].first}" else ""
        statusText.text = "$volt📍 $statusGps$statusWeather$radio  $time"
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    // ---------- 按鈕 ----------

    private fun setupButtons() {
        findViewById<Button>(R.id.btnHome).setOnClickListener { showHome() }
        findViewById<Button>(R.id.btnBack).setOnClickListener { onBackPressed() }
        findViewById<View>(R.id.cardClock).setOnClickListener {
            lastLocation?.let { fetchWeather(it, force = true) }
        }
        findViewById<View>(R.id.cardMusic).setOnClickListener {
            radioPanel.visibility = View.VISIBLE
        }
        findViewById<View>(R.id.cardSpeed).setOnClickListener { showMap() }
        findViewById<View>(R.id.cardFm).setOnClickListener {
            radioPanel.visibility = View.VISIBLE
        }
        cardPlayPause.setOnClickListener { if (isPlaying) pauseRadio() else playRadio() }
        findViewById<Button>(R.id.btnMap).setOnClickListener { showMap() }
        findViewById<Button>(R.id.btnMap).setOnLongClickListener {
            launchApp("com.google.android.apps.maps", "Google 地圖"); true
        }
        findViewById<Button>(R.id.btnYoutube).setOnClickListener { showYoutube() }
        findViewById<Button>(R.id.btnYoutube).setOnLongClickListener {
            radioPanel.visibility = View.GONE
            homeCards.visibility = View.GONE
            webView.visibility = View.VISIBLE
            webView.loadUrl("https://m.youtube.com/")
            toast("YouTube 網頁版")
            true
        }
        findViewById<Button>(R.id.btnRadio).setOnClickListener {
            radioPanel.visibility = View.VISIBLE
        }
        findViewById<Button>(R.id.btnVoice).setOnClickListener { startVoiceSearch() }
        weatherText.setOnClickListener {
            lastLocation?.let { fetchWeather(it, force = true) }
                ?: toast("還沒有 GPS 定位")
        }
        btnPlayPause.setOnClickListener { if (isPlaying) pauseRadio() else playRadio() }
        findViewById<Button>(R.id.btnNextStation).setOnClickListener {
            stationIndex = (stationIndex + 1) % stations.size; playRadio()
        }
        findViewById<Button>(R.id.btnPrevStation).setOnClickListener {
            stationIndex = (stationIndex - 1 + stations.size) % stations.size; playRadio()
        }
        findViewById<Button>(R.id.btnFm).setOnClickListener { openBuiltInFm() }
    }

    // ---------- 語音搜尋 ----------

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-TW")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "請說：導航到… / 播放… / 搜尋…")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_VOICE)
        } catch (e: Exception) {
            toast("這台車機沒有語音辨識服務")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_VOICE || resultCode != RESULT_OK) return
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty()
        if (text.isEmpty()) return
        toast("你說：$text")
        when {
            text.contains("導航") || text.contains("地圖") || text.contains("附近") -> {
                val q = text.replace("導航到", "").replace("導航", "")
                    .replace("地圖", "").trim().ifEmpty { text }
                showMap(q)
            }
            text.contains("播放") || text.contains("影片") ||
                text.lowercase().contains("youtube") -> {
                val q = text.replace("播放", "").replace("影片", "")
                    .replace("YouTube", "", ignoreCase = true).trim().ifEmpty { text }
                showYoutube(q)
            }
            else -> {
                radioPanel.visibility = View.GONE
                homeCards.visibility = View.GONE
                webView.visibility = View.VISIBLE
                webView.loadUrl("https://www.google.com/search?q=${encode(text)}")
            }
        }
    }

    // ---------- GPS 時速 + 天氣 ----------

    private fun requestLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) startLocation()
        else requestPermissions(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQ_LOCATION
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) startLocation() else gpsText.text = "未授權定位，時速與天氣無法使用"
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lastLocation = location
            val kmh = if (location.hasSpeed()) (location.speed * 3.6f).roundToInt() else 0
            speedText.text = kmh.toString()
            gpsText.text = "GPS %.5f, %.5f".format(location.latitude, location.longitude)
            statusGps = "GPS $kmh km/h"
            updateStatusBar()
            fetchWeather(location, force = false)
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {
            gpsText.text = "GPS 已關閉，請到設定開啟定位"
        }
    }

    private fun startLocation() {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        try {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener
            )
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?.let { locationListener.onLocationChanged(it) }
        } catch (e: SecurityException) {
            gpsText.text = "定位權限不足"
        }
    }

    /** Open-Meteo：免費、免 API Key */
    private fun fetchWeather(location: Location, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWeatherAt < 10 * 60 * 1000) return
        lastWeatherAt = now
        Thread {
            try {
                val url = "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=${location.latitude}&longitude=${location.longitude}" +
                    "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m" +
                    "&timezone=auto"
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().readText()
                val cur = JSONObject(body).getJSONObject("current")
                val temp = cur.getDouble("temperature_2m")
                val hum = cur.getInt("relative_humidity_2m")
                val wind = cur.getDouble("wind_speed_10m")
                val desc = weatherDesc(cur.getInt("weather_code"))
                runOnUiThread {
                    weatherText.text = "$desc  ${"%.1f".format(temp)}°C\n濕度 $hum%・風速 ${"%.0f".format(wind)} km/h"
                    statusWeather = "・$desc ${"%.0f".format(temp)}°C"
                    updateStatusBar()
                }
            } catch (e: Exception) {
                runOnUiThread { weatherText.text = "天氣載入失敗，點一下重試" }
            }
        }.start()
    }

    private fun weatherDesc(code: Int): String = when (code) {
        0 -> "☀️ 晴天"
        1, 2 -> "🌤 多雲時晴"
        3 -> "☁️ 陰天"
        45, 48 -> "🌫 有霧"
        51, 53, 55, 56, 57 -> "🌦 毛毛雨"
        61, 63, 65, 66, 67, 80, 81, 82 -> "🌧 下雨"
        71, 73, 75, 77, 85, 86 -> "❄️ 下雪"
        95, 96, 99 -> "⛈ 雷雨"
        else -> "🌡 天氣"
    }

    // ---------- 6 個自定義快捷鍵 ----------

    private fun setupShortcuts() {
        val container = findViewById<LinearLayout>(R.id.shortcuts)
        container.removeAllViews()
        val prefs = getSharedPreferences("shortcuts", MODE_PRIVATE)
        for (i in 0 until 6) {
            val label = prefs.getString("label_$i", defaultShortcuts[i].first)!!
            val pkg = prefs.getString("pkg_$i", defaultShortcuts[i].second)!!
            val btn = Button(this).apply {
                text = label
                textSize = 15f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.TRANSPARENT)
                // 圖案 + 名稱：上方放 App 圖示，下方顯示名稱
                try {
                    val icon = packageManager.getApplicationIcon(pkg)
                    val size = (52 * resources.displayMetrics.density).toInt()
                    icon.setBounds(0, 0, size, size)
                    setCompoundDrawables(null, icon, null, null)
                    compoundDrawablePadding = 6
                } catch (e: Exception) {
                    // 沒裝的 App 沒有圖示，只顯示名稱
                }
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
                ).apply { marginEnd = 8 }
                setOnClickListener { launchApp(pkg, label) }
                setOnLongClickListener { pickApp(i); true }
            }
            container.addView(btn)
        }
    }

    private fun launchApp(pkg: String, label: String) {
        if (pkg == "com.android.settings") {
            startActivity(Intent(Settings.ACTION_SETTINGS)); return
        }
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
        else toast("尚未安裝「$label」，長按可換成其他 App")
    }

    private fun pickApp(slot: Int) {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString() }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("選擇第 ${slot + 1} 個快捷鍵的 App")
            .setItems(labels) { _, which ->
                val chosen = apps[which]
                getSharedPreferences("shortcuts", MODE_PRIVATE).edit()
                    .putString("label_$slot", labels[which])
                    .putString("pkg_$slot", chosen.activityInfo.packageName)
                    .apply()
                setupShortcuts()
            }
            .show()
    }

    // ---------- 收音機 ----------

    private fun playRadio() {
        val (name, url) = stations[stationIndex]
        stationText.text = "載入中：$name"
        fmStationText.text = name
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(url)
            setOnPreparedListener {
                it.start(); this@MainActivity.isPlaying = true
                stationText.text = "♪ $name"
                btnPlayPause.text = "⏸ 暫停"
                cardPlayPause.text = "⏸ 暫停"
                updateStatusBar()
            }
            setOnErrorListener { _, _, _ ->
                stationText.text = "播放失敗：$name（檢查網路或串流網址）"
                this@MainActivity.isPlaying = false; btnPlayPause.text = "▶ 播放"; true
            }
            prepareAsync()
        }
    }

    private fun pauseRadio() {
        player?.pause(); isPlaying = false; btnPlayPause.text = "▶ 播放"
        cardPlayPause.text = "▶ 播放"
        updateStatusBar()
    }

    /** 嘗試開啟車機廠商內建 FM；各廠 package 不同，找不到就提示 */
    private fun openBuiltInFm() {
        val candidates = listOf(
            "com.android.fmradio", "com.mediatek.fmradio",
            "com.sprd.fmradio", "com.qti.fmradio"
        )
        for (pkg in candidates) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) { startActivity(intent); return }
        }
        toast("找不到內建 FM App，請長按快捷鍵把它加進來")
    }

    // ---------- 時鐘 / 其他 ----------

    private fun startClock() {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.TAIWAN)
        val dateFmt = SimpleDateFormat("yyyy/MM/dd EEEE", Locale.TAIWAN)
        val tick = object : Runnable {
            override fun run() {
                val now = Date()
                clockText.text = timeFmt.format(now)
                dateText.text = dateFmt.format(now)
                updateStatusBar()
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(tick)
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Launcher：WebView 可返回就返回，否則留在桌面
        if (radioPanel.visibility == View.VISIBLE) radioPanel.visibility = View.GONE
        else if (webView.visibility == View.VISIBLE && webView.canGoBack()) webView.goBack()
        else if (webView.visibility == View.VISIBLE) showHome()
    }

    override fun onDestroy() {
        player?.release()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val REQ_VOICE = 1001
        private const val REQ_LOCATION = 2001
    }
}
