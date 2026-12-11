# GPS Drifter

Android 模擬定位 App：以自然的漂移與移動軌跡推送模擬位置，不需要 Root。

> 開發中。

## 功能（規劃）

- 原地微漂移：模擬靜止時 GPS 訊號的自然晃動
- 範圍內隨機走動：在指定半徑內以設定速度移動
- 多點路線循環或來回
- 地圖圖層：Google（預設）/ OpenStreetMap

## 需求

- Android 8.0（API 26）以上
- 手機需開啟開發人員選項，並在「選取模擬位置應用程式」中選擇 GPS Drifter

## 開發環境

需要 JDK 17 與 Android SDK（platform 37.2、build-tools 37.0.0）。兩種方式擇一：

**A. 使用專案內的工具鏈（Windows，不動系統設定）**

```powershell
.\scripts\setup-toolchain.ps1   # 下載 JDK 17 + Android SDK 到 .toolchain/（約 1 GB，只需一次）
. .\scripts\env.ps1             # 在目前終端暫時設定 JAVA_HOME / ANDROID_HOME
.\gradlew :core:simulation:test :app:assembleDebug
```

**B. Android Studio**：直接開啟專案資料夾即可。

APK 輸出在 `app/build/outputs/apk/debug/app-debug.apk`。

## 專案結構

| 模組 | 說明 |
|---|---|
| `app/` | Android App（Kotlin、Jetpack Compose） |
| `core/simulation/` | 純 Kotlin 的漂移與移動引擎，不依賴 Android，可直接在電腦上跑單元測試 |

## 注意事項

透過 Android 模擬位置機制送出的位置會被系統標記為模擬位置。請只在合法、且不違反其他服務條款的情境下使用。
