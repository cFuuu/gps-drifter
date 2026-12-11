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

- JDK 17、Android SDK（可用 `scripts/setup-toolchain.ps1` 安裝到專案內的 `.toolchain/`）
- 編譯：`./gradlew assembleDebug`

## 注意事項

透過 Android 模擬位置機制送出的位置會被系統標記為模擬位置。請只在合法、且不違反其他服務條款的情境下使用。
