# 智慧提醒 SmartReminder

Android App：把提醒**常駐在通知列**，可隨時編輯內容、依彈性排程**重新響鈴／震動**（同步通知的手錶也會跟著震），按「完成」就清除。

## 下載

最新版 APK（v1.0.0，已簽章）：<https://github.com/toober77/SmartReminder/releases/download/v1.0.0/SmartReminder-v1.0.0.apk>

下載後在手機上開啟安裝（需允許「安裝不明來源的應用程式」）。

## 功能

- **多則提醒**：每則提醒都是一個獨立的常駐通知（ongoing，左滑不會誤刪）。App 內有列表管理，右下角「＋ 新增提醒」。
- **點通知本體** → 開啟編輯畫面修改標題／內容，通知原地更新（不會再響一次）。
- **通知上的「設定」** → 開啟這則提醒的重新提醒排程：
  - 單次：指定日期時間
  - 每隔 N 分鐘／小時（最短 1 分鐘）
  - 每天固定多個時間點（例如 09:00、13:00、20:00）
  - 指定星期幾（一～日，可一鍵選每天／平日／週末）
  - 生效時段（例如只在 09:00–18:00；可跨午夜如 22:00–06:00），進入時段時先提醒一次
  - 結束日期（含當天）
  - 設定畫面會即時預覽「接下來 5 次提醒時間」
- **每次重新提醒**：重新發出高重要性的通知（響鈴＋震動，不使用 `setOnlyAlertOnce`），讓手機和配對手錶都會震。內容不變。
- **通知上的「完成」** → 移除通知、取消排程，提醒移到列表的「已完成」（可重新啟用或刪除）。
- **開機／App 更新後自動恢復**通知與排程；改時間或時區也會重新計算。關機期間錯過的提醒，開機後會立刻補提醒一次。
- **快速設定磚「智慧提醒」**：點一下打開提醒列表並收起通知欄，磚上顯示進行中的提醒數量。

## 加入快速設定磚

1. 從螢幕頂端下拉兩次，展開快速設定面板。
2. 點「編輯」（鉛筆圖示）。
3. 找到「智慧提醒」，拖進上方的面板。

Android 13 以上也可以在 App 的「設定與權限」頁按「一鍵加入快速設定」。

## 權限說明

| 權限 | 用途 |
| --- | --- |
| 通知（`POST_NOTIFICATIONS`，Android 13+ 首次開啟會詢問） | 顯示常駐提醒通知 |
| 精準鬧鐘（`SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`） | 讓重新提醒準時觸發；若系統未授權，App 內「設定與權限」可直接跳到系統設定開啟 |
| 開機完成（`RECEIVE_BOOT_COMPLETED`） | 開機後恢復通知與排程 |
| 震動（`VIBRATE`） | 提醒時震動 |
| 忽略電池最佳化（`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`） | 引導你把本 App 設為「不受限制」，避免省電時延遲或略過提醒 |

App 主畫面若有權限沒開，頂端會出現紅色提示，點「前往設定」即可逐項處理。

## 使用上要知道的事

- **短間隔與休眠**：預設用 `setExactAndAllowWhileIdle`，手機深度休眠（Doze）時系統可能把同一 App 的鬧鐘限制成約 9 分鐘一次。需要 1～5 分鐘這種短間隔又要準時，請在「設定與權限」開啟「**鬧鐘模式**」（改用 `setAlarmClock`，不受休眠節流，但狀態列會顯示鬧鐘圖示）。
- **手錶震動**取決於手錶配套 App（Galaxy Wearable、Wear OS、小米運動健康等）是否允許轉發「智慧提醒」的通知，以及手錶本身的勿擾設定。
- **Android 14 以上**系統允許使用者滑掉常駐通知；本 App 偵測到被滑掉時，若提醒尚未完成，會安靜地把通知補回去。
- 響鈴與震動方式可在系統的「提醒通知」通知類別中調整（App 內有捷徑）。
- 部分品牌（小米、OPPO、vivo、華為等）另有「自動啟動／背景執行」限制，需要在系統設定手動允許。
- 星期與時段以手機本地時區的日曆日判斷；跨午夜的時段，午夜後那段算在新的一天。

## 建置

需求：JDK 17、Android SDK（compileSdk / targetSdk 35），minSdk 26（Android 8.0）。

```bash
./gradlew test               # 單元測試（排程計算）
./gradlew assembleDebug      # 除錯版 APK
./gradlew assembleRelease    # 發行版 APK（有簽章設定時才會簽章）
```

技術：Kotlin、Jetpack Compose + Material 3、Room、AlarmManager、TileService。

### 發行版簽章

簽章用的 keystore 與密碼**不在 repo 裡，也絕不 commit**。`app/build.gradle.kts` 會讀取 repo 以外的一個 properties 檔（路徑可用環境變數 `SMARTREMINDER_SIGNING_PROPS` 指定），內容欄位為：

```properties
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

找不到這個檔案時，`assembleRelease` 仍會產生未簽章的 APK。`.gitignore` 已排除 `*.jks`、`*.keystore`、簽章 properties 等檔案。

## 授權

MIT License，見 [LICENSE](LICENSE)。
