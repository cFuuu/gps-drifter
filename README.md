# GPS Drifter

Android 模擬定位 App：以自然的漂移與移動軌跡推送模擬位置，不需要 Root。

## 功能

- **固定周邊**：半徑 0 為原地微漂移（模擬靜止時 GPS 的自然晃動）；半徑大於 0 則以設定速度在圓內隨機走動
- **多點循環／多點來回**：在地圖上點出路徑點，可沿道路規劃（步行、單車、汽車，使用 OSRM）或直線穿越
- 精度、方位、速度會自然變化；漂移強度可調（關閉／低／中／高）
- 地圖圖層：Google 街道／混合衛星／衛星，或 OpenStreetMap；地點搜尋（Nominatim）
- 開始、暫停、繼續、停止，並有常駐通知可控制
- 喜好地點與已存路線
- 可選：將模擬行走的步數與距離寫入 Health Connect（預設關閉，記錄標記為手動輸入）
- 淺色與深色主題，預設跟隨系統

## 需求

- Android 8.0（API 26）以上
- 手機需開啟開發人員選項，並在「選取模擬位置應用程式」中選擇 GPS Drifter

## 開發環境

需要 JDK 17 與 Android SDK（platform 37.2、build-tools 37.0.0）。兩種方式擇一：

**A. 使用專案內的工具鏈（Windows，不動系統設定）**

```powershell
.\scripts\setup-toolchain.ps1   # 下載 JDK 17 + Android SDK 到 .toolchain/（約 1 GB，只需一次）
. .\scripts\env.ps1             # 在目前終端暫時設定 JAVA_HOME / ANDROID_HOME
.\scripts\install.ps1           # 建置、安裝到已連線的手機並啟動
```

**B. Android Studio**：直接開啟專案資料夾即可。

只跑測試與檢查：

```powershell
.\gradlew :core:simulation:test :app:testDebugUnitTest :app:lintDebug
```

APK 輸出在 `app/build/outputs/apk/debug/app-debug.apk`。

## 專案結構

| 模組 | 說明 |
|---|---|
| `app/` | Android App（Kotlin、Jetpack Compose、osmdroid） |
| `core/simulation/` | 純 Kotlin 的漂移與移動引擎，不依賴 Android，可直接在電腦上跑單元測試 |

`app/` 內：`service/` 前景服務與模擬位置推送、`data/` 地圖圖層與網路、收藏、設定、Health Connect、`ui/` 畫面與主題。

## 注意事項

- 透過 Android 模擬位置機制送出的位置會被系統標記為模擬位置，其他 App 仍可偵測到，本專案不提供繞過方式。請只在合法、且不違反其他服務條款的情境下使用。
- Google 圖層直接讀取 Google 地圖圖磚網址，並非官方 API，可能隨時失效，也不符合 Google 的服務條款。想避免這個問題，請在設定中改用 OpenStreetMap。
- 寫入 Health Connect 的步數是模擬資料。請勿用於保險、公司健康方案或其他會依步數給予利益的情境。

## 開發流程

Issue → feature branch（`<type>/<N>-<slug>`）→ PR（`Closes #N`）→ CI 通過 → Squash merge。細節見 [CLAUDE.md](CLAUDE.md)。首次 clone 後執行 `git config commit.template .gitmessage`。

## 發佈

推送 `v*` tag（例如 `git tag v0.1.0 && git push origin v0.1.0`）會觸發 [release.yml](.github/workflows/release.yml)，建置**未簽章**的 release APK 並附到 GitHub Release。未簽章 APK 無法直接安裝，需自行簽章後再使用。
