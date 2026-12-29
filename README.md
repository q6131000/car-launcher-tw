# 毛毛車機 Launcher（Kotlin / WebView）

一個橫向全螢幕的 Android 車機桌面，單一 `MainActivity`、無第三方函式庫。

## 功能
- **地圖**：WebView 嵌入 Google Maps，自動帶入 GPS 位置
- **YouTube**：WebView 開啟 m.youtube.com，可搜尋播放
- **語音搜尋**：按「🎤 語音搜尋」，說「導航到台北101」開地圖、「播放周杰倫」開 YouTube、其他句子走 Google 搜尋
- **天氣小工具**：依 GPS 座標向 Open-Meteo（免費、免 API Key）抓溫度／濕度／風速，點一下重新整理
- **GPS 時速表**：左側大字顯示 km/h 與座標
- **6 個自定義快捷鍵**：底部六格，**長按任一格**從已安裝 App 清單挑選，設定會保存
- **收音機**：台灣電台 8 台（警廣全國治安交通網、中廣流行網 i like radio、中廣音樂網 i radio、飛碟電台、ICRT、News98、中廣新聞網、亞洲電台；MediaPlayer 上一台／下一台／播放暫停），另有按鈕嘗試開啟車機內建 FM。串流網址於 2026-12-29 逐一驗證可連線，警廣為預設第一台

## 如何安裝
1. 用 Android Studio 開啟此資料夾（Open → 選 `car-launcher`）
2. 等 Gradle 同步完成，接上車機或手機（開啟 USB 偵錯）按 ▶ Run
3. 第一次開啟會要求定位權限（時速＋天氣需要）
4. 設為預設桌面：設定 → 應用程式 → 預設應用程式 → 主畫面應用程式 → 選「毛毛車機」；或按 Home 鍵時選它並勾「一律使用」

## 自行修改
- 電台清單：`MainActivity.kt` 裡的 `stations`，換成你喜歡的串流網址
- 快捷鍵預設：`defaultShortcuts`（安裝後長按即可改，不必改程式）
- 內建 FM 的 package 名稱各廠不同，在 `openBuiltInFm()` 補上你車機的即可
- 版面顏色／字體大小：`res/layout/activity_main.xml`

## 注意
- `QUERY_ALL_PACKAGES` 是為了列出可選 App，自用沒問題；若要上架 Google Play 需改用 `<queries>` 宣告
- 行車中請以語音操作為主，影音畫面建議停車時再看
- 部分車機 WebView 版本太舊時 YouTube 可能無法播放，可更新 Android System WebView，或把 YouTube 快捷鍵設成官方 App
