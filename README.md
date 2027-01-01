# CapAsk4UI

看題目看不懂的時候, 按一下音量鍵, 答案從螢幕上方滑下來.

CapAsk4UI 是一個Android App: 用無障礙樹或截圖讀螢幕, 送給AI, 答案以抬頭通知顯示.
App 也內建更新機制: 啟動時向設定的 HTTPS 伺服器檢查新版本, 先顯示更新提示, 使用者選擇後才下載, 驗證 APK 再安裝.

原本舊版CapAsk 跑在Termux:
- Python 跑主要程式碼
- adb 抓畫面
- termux-notification 顯示答案  
光是裝環境以及每次啟動就很麻煩.

這個版本把同一套流程塞進一支APK:

```text
音量鍵手勢 => 無障礙服務 => 讀螢幕 => AI => 抬頭通知
```

不用電腦, 不用adb, 不用root.

`minSdk 26`, `target/compile 37`, Kotlin + Jetpack Compose.

## 如何安裝

1. 安裝APK.
2. 系統設定 => 無障礙 => 開啟CapAsk4UI 的服務.
3. 允許通知, 並確認 `橫幅` 有勾. 只進通知欄, 不彈出來的話, 不容易看見回覆訊息.
4. 可以在主頁按 `測試通知`, 確認橫幅正常.
5. 在設定填寫AI 設定.
6. 打開其他軟體.

關閉軟體後會解除無障礙綁定, 要重新開啟 (具體看手機系統決定).

## 它怎麼運作

![流程圖](docs/flowchart.svg)

- 一次問答結束會publish 到 `AskSessionStore` (記憶體), 再非同步寫進 `AskHistoryStore` (磁碟).
- 文字和圖片兩條路共用同一個 `AiClient.post()`, 差別只在request body.
- 文字模式走無障礙樹 (XML), 截圖模式走 `FLAG_SECURE` 以外的畫面擷取.

## 手勢

六個手勢各自可綁 `XML` / `截圖` / `空`:

| 手勢 | 預設 | 備註 |
|---|---|---|
| 短按 `+` | XML | 主要用法 |
| 短按 `−` | 截圖 | |
| 長按 `+` | 不攔截 | 啟用後可設定長按時長 |
| 長按 `−` | 不攔截 | |
| 雙擊 `+` | 不攔截 | 啟用後單擊要多等300 ms |
| 雙擊 `−` | 不攔截 | |

- 沒綁的鍵完全不攔截, 系統行為不變; 綁了 `空` 會吃掉按鍵但不做事, 等於停用.

## 設定

- AI 設定: 填寫AI 的API Key 以及相關資訊
- 按鍵綁定
- 震動: 可指定那些自動開啟, 哪些關閉, 默認全都開啟
- 縮放: 75% ~ 125%
- 語言: 繁體中文 / 简体中文 / English / Deutsch
- 主題色: 預設 / 藍色 (按鈕與開關 thumb 跟著變色, 深色模式維持現狀)
- 幀率
- 日誌
  - 用戶日誌: 可以查看你之前和AI 發送的各種訊息
  - 診斷日誌: 記錄軟件的運行狀況, 出現bug 可查看
  - 導出與刪除: 顧名思義

- 本機用戶日誌問答歷史: 1000 筆文字, 100 張截圖

## 更新

- App 啟動時會向建置時設定的 `UPDATE_MANIFEST_URL` 檢查新版本；沒有設定就不檢查。
- 只有伺服器版本比目前版本新才顯示提示，**不會自動下載**。`update.json` 的 `updateLevel` 決定等級：
  - `0` 普通更新：底部 80% Sheet，可點遮罩、返回鍵或下拉關閉。
  - `1` 重要更新：全屏頁，用左上返回圓鈕關閉。
  - `2` 強制更新：全屏阻斷，不可關閉；只能立即更新或退出程式。
- 按下「立即更新」才開始前景下載，可暫停／繼續（非強制更新可取消）；校驗大小、SHA-256、套件名稱、
  簽章與版本碼通過後顯示「立即安裝」，按下才進系統安裝器。
- 也可選「後臺更新」：關閉提示，由系統靜默下載（不顯示通知）；完成並驗證後於下次啟動提示安裝。
- 更新 APK 必須與目前版本同簽章且版本碼更高；release 更新網址只接受 HTTPS。
- 更新完成後可能需要重新啟用無障礙服務。

## 常見問題

**Q: XML 模式未取得螢幕文字**  
A:
  - 如果是剛進入到目標軟體: 請等一會加載無障礙樹.
  - 如果是AI 拿不到文字, 只拿到部分: 目標軟體把無障礙樹藏起來了, 使用截圖方式.

**Q: 截圖黑屏**  
A: 軟體設定了 `FLAG_SECURE` 不讓截圖, 使用XML 方式.

**Q: XML 和截圖方式都無法獲得內容**  
A: 提交反饋給我.

**Q: 截圖回覆400**  
A: 你使用的模型API 不支持圖片, 更換一個支持圖片的模型.

**Q: 失敗並回覆402**  
A: 你AI 沒錢了.

**Q: log 一直寫 `Skip: previous request is still running`**  
A: 上一次請求還在執行, 新的請求被丟棄. 正常行為.

## 出事了看哪裡

有兩份日誌  
  - **診斷日誌**: `filesDir/logs/capask.log`, logcat tag 是 `CapAskService`.
  - **使用者歷史**: `noBackupFilesDir/history/`, `records.jsonl` 加 `images/*.jpg`, 就是你在日誌面板看到的那些

設定 => 日誌 => 可以查看, 導出, 刪除; 診斷日誌能直接分享成檔案.

`LOGGING.md` 有完整的欄位表和常見錯誤對照.

## 隱私

- API Key 用Android Keystore 的AES-256-GCM 加密後才存SharedPreferences, 格式 `v1:<iv>:<ciphertext>`.
- 備份和換機轉移在manifest 全關.
- 診斷log 不寫任何螢幕資訊, AI 回覆內容, API Key 等隱私數據.
- 資料只送到你設定的那個AI 端點, 沒有其他連線.

## 給開發者

### 專案長相

```text
app/src/main/java/com/clydecole/capask4ui/
├─ MainActivity.kt        主要畫面繪畫
├─ service/               手勢狀態機, 動作分派
├─ capture/               TextExtractor, ScreenshotCapturer
├─ ai/                    AiClient, HttpErrors, ModelCatalog
├─ notify/                通知
├─ config/                SettingsStore, KeyBindings, UiLanguage, AppResources, Key加密, prompt
├─ history/               AskRecord / SessionStore / HistoryStore
├─ logging/
├─ feedback/              震動
├─ display/               螢幕更新率
├─ update/                更新檢查、前景／背景下載、APK 驗證與安裝
└─ ui/                    Compose: 主頁, 設定, 日誌, 引導
```

文件:
- `docs/ARCHITECTURE.md`: 流程與檔案
- `docs/DEVELOPMENT.md`: 建置與排查
- `docs/UI.md`: 設計與動畫
- `docs/UPDATE_UI_REDESIGN.md`: 更新介面改版規格與完成記錄
- `LOGGING.md`: log 格式

`AGENTS.md` 是給AI 助手看的規則. 要改東西之前先看那幾份, 比直接讀程式快.

### 編譯

需求: JDK 17, Android SDK `android-37.1`.

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # 沒有 keystore 就輸出 unsigned
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

版本: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.5.0, Compose BOM 2026.11.01.