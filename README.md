# 智慧提醒 SmartReminder

Android App：把提醒**常駐在通知列**，可隨時編輯內容、依彈性排程**重新響鈴／震動**（同步通知的手錶也會跟著震），按「完成」就清除。

## 下載

最新版 APK（v1.0.10，已簽章）：<https://github.com/toober77/SmartReminder/releases/download/v1.0.10/SmartReminder-v1.0.10.apk>

下載後在手機上開啟安裝（需允許「安裝不明來源的應用程式」）。

## 功能

- **多則提醒**：每則提醒都是一個獨立的常駐通知（ongoing，左滑不會誤刪）。App 內有列表管理，右下角「＋ 新增提醒」。
- **點通知本體** → 開啟編輯畫面修改標題／內容，通知原地更新（不會再響一次）。沒有填內容時，通知只顯示標題。
- **點通知本體**進入的編輯畫面，按「儲存」或返回會**直接離開 App**，不會回到提醒列表；從 App 列表進入的則照常回到列表。
- **編輯畫面的「重新提醒排程」區塊** → 「設定重新提醒排程」開啟排程設定（通知上不再有「設定」按鈕）。一則提醒可以有**多條排程規則**，混合使用：
  - 固定時間：一個或多個時間點（例如 09:00、22:00）
  - 每隔一段時間：每 N 分鐘／小時，可限定生效時段（例如 09:00–18:00；可跨午夜如 22:00–06:00）
  - 指定日期時間：在某個日期時間提醒一次
  - 固定時間與間隔規則可選「**單次**」或「**重複**」：單次＝每個時間點只在下一次出現時提醒一次，全部提醒完就停止（通知仍常駐，直到按「完成」）；重複＝每天或指定星期持續提醒。例如單次、22:00 與 09:00，18:30 設定 → 今晚 22:00、明天 09:00 各提醒一次，之後不再重新提醒。
  - 可指定星期幾（按鈕由星期日開始：日、一、二、三、四、五、六，排成同一排；可一鍵選每天／平日／週末）與結束日期（含當天）
  - 下次提醒＝所有規則中最早的一次；預覽會合併列出接下來 5 次提醒
  - 新建的提醒預設**沒有排程**：通知照常常駐，但不會定時重新提醒；編輯頁與排程畫面會顯示「無重新提醒排程」
  - 單次規則的時間點響過後，會直接從規則卡片移除；一張單次卡片的時間全部響完，整張卡片會被移除。「指定日期時間」響過後也會移除。卡片上只會看到還沒響的時間
  - 所有規則都移除後，排程區顯示「無重新提醒排程」，通知仍會常駐，直到按「完成」
  - 若排程畫面開著時剛好有單次時間響掉，畫面會同步更新；儲存時不會把已響掉的時間存回去（除非你有改過那條規則）
- **每次重新提醒**：重新發出高重要性的通知（響鈴＋震動，不使用 `setOnlyAlertOnce`），讓手機和配對手錶都會震。內容不變。
- **刪除提醒**：進行中的提醒在列表卡片上有「刪除」按鈕；編輯既有提醒的編輯頁底部也有「刪除提醒」。刪除前會跳出確認，確定後會清除通知、取消排程並從資料庫刪除。從通知開啟的編輯頁刪除後會直接離開 App，從列表進來則回到列表。
- **「完成」**（通知上的按鈕或 App 列表的「完成」）→ 清除通知、取消排程，提醒移到列表的「已完成」區並記錄完成時間。已完成的項目可以「重新啟用」或手動刪除；**完成滿 24 小時會自動刪除**（App 開啟時、開機後，以及背景排定的清除時間都會檢查），已完成區會顯示大約幾小時後自動刪除。重新啟用會清掉完成時間，不再自動刪除。
- **開機／App 更新後自動恢復**通知與排程；改時間或時區也會重新計算。關機期間錯過的提醒，開機後會立刻補提醒一次。
- **快速設定磚「智慧提醒」**：點一下打開提醒列表並收起通知欄，磚上顯示進行中的提醒數量。
- **系統捷徑「新增提醒」（v1.0.7）**：提供傳統捷徑（`ACTION_CREATE_SHORTCUT`），QuickMenu 的「傳統捷徑」清單裡會出現「新增提醒（智慧提醒）」。點捷徑會直接開啟空白的「新增提醒」編輯頁（不帶預設排程）；儲存或按返回會直接離開 App，回到原本正在做的事，不會停在提醒列表。
- **檢查更新（不打擾）**：使用共用元件 AppUpdater。開啟主畫面或「設定與權限」頁時，會安靜地查詢是否有新版本，每天最多一次；失敗或沒網路時安靜略過。不會自動跳出更新視窗，也不會在從通知、捷徑開啟或背景排程時檢查。主畫面標題列右上角有更新圖示，有新版本時圖示右上角顯示小紅點；「設定與權限」頁最下方有「關於與更新」區塊，顯示目前版本，有新版時也顯示新版號（GitHub 版另有「GitHub 頁面」）。點更新圖示或「檢查更新」會開啟同一個更新視窗，視窗內會顯示本版更新內容；GitHub 版可在視窗中下載並安裝新版 APK（顯示進度，必要時引導允許安裝未知應用程式），Play 版則使用 Google Play 的應用程式內更新。
- **更新說明**：更新後第一次從桌面圖示開啟 App 時，會顯示一次這一版的更新說明；從通知或捷徑開啟時不會顯示。之後也可以在更新視窗中看到本版更新內容。

## 加入快速設定磚

1. 從螢幕頂端下拉兩次，展開快速設定面板。
2. 點「編輯」（鉛筆圖示）。
3. 找到「智慧提醒」，拖進上方的面板。

Android 13 以上也可以在 App 的「設定與權限」頁按「一鍵加入快速設定」。

## 權限說明

| 權限 | 用途 |
| --- | --- |
| 通知（`POST_NOTIFICATIONS`，Android 13+ 首次開啟會詢問） | 顯示常駐提醒通知 |
| 網路（`INTERNET`，只有 GitHub 版） | 由共用更新元件 AppUpdater 帶入，向 GitHub 查詢最新版本並下載更新 APK |
| 安裝未知應用程式（`REQUEST_INSTALL_PACKAGES`） | 只有 GitHub 版有，由共用更新元件 AppUpdater 帶入；在 App 內下載新版 APK 後喚起系統安裝畫面，只有使用者主動按下載並安裝時才會用到。Play 版沒有這個權限 |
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

本專案以 git submodule 引用共用更新元件 AppUpdater，下載時請加上 `--recursive`：`git clone --recursive https://github.com/toober77/SmartReminder.git`；已經下載好的 repo 請執行 `git submodule update --init`。

```bash
./gradlew test                                          # 所有變體的單元測試
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest  # 分別跑 github / play 的單元測試
./gradlew assembleGithubDebug assemblePlayDebug         # 除錯版 APK
./gradlew releaseGithub                                 # GitHub Release 用的發行版 APK（等同 assembleGithubRelease；有簽章設定時才會簽章）
./gradlew releasePlay                                   # Google Play 用的發行版 AAB（等同 bundlePlayRelease；有簽章設定時才會簽章）
```

### 兩個發行變體（productFlavors）

| 變體 | 用途 | 差異 |
| --- | --- | --- |
| `github` | GitHub Releases 側載 | 使用 AppUpdater 的 GitHub 實作：檢查 GitHub Releases、下載並安裝 APK；`INTERNET`、`REQUEST_INSTALL_PACKAGES` 權限與更新用 `FileProvider` 由 lib 帶入 |
| `play` | Google Play | 使用 AppUpdater 的 Play 實作：Google Play 應用程式內更新，無法使用時改開 Play 商店頁；不含 APK 下載與 `REQUEST_INSTALL_PACKAGES` |

兩個變體的套件名相同，都是 `com.github.toober77.smartreminder`。

技術：Kotlin、Jetpack Compose + Material 3、Room、AlarmManager、TileService。

### 發行版簽章

簽章用的 keystore 與密碼**不在 repo 裡，也絕不 commit**。flavor、簽章與 `releaseGithub`／`releasePlay` 由 AppUpdater 的 build-logic 外掛提供，簽章使用逐欄環境變數 `SMARTREMINDER_STORE_FILE`、`SMARTREMINDER_STORE_PASSWORD`、`SMARTREMINDER_KEY_ALIAS`、`SMARTREMINDER_KEY_PASSWORD`（`signingEnvPrefix` = `SMARTREMINDER`）。這些值可從 repo 以外的 properties 檔匯出，內容欄位為：

```properties
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

找不到這個檔案時，`assembleRelease` 仍會產生未簽章的 APK。`.gitignore` 已排除 `*.jks`、`*.keystore`、簽章 properties 等檔案。

## 授權

MIT License，見 [LICENSE](LICENSE)。
