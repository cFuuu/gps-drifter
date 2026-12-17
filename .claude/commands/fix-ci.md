---
description: 讀取 .ci-error.log 定位地端 CI 失敗根因、修正並重跑驗證
allowed-tools: Bash, PowerShell, Read, Edit, Write, Grep, Glob
---

地端 CI（`scripts/local-ci.ps1`）失敗了，請修復：

1. **讀錯誤日誌（省 Token）**：不要一次讀整份 `.ci-error.log`。
   - 先看第 1 行（失敗步驟與 Gradle 任務）與最後 50 行：`Get-Content .ci-error.log -TotalCount 1`、`Get-Content .ci-error.log -Tail 50`
   - 不夠再用 Grep 搜 `FAILED|Exception|error:|e: |What went wrong`（加 `-C 5`），只讀命中段落
   - lint / detekt / 測試細節優先看 `build/reports` 或 `app/build/reports` 下對應報告的相關片段
   - 若 `.ci-error.log` 不存在，先執行 `pwsh -File scripts/local-ci.ps1` 重現
2. **定位根因**：找出真正原因再改，不疊 workaround；不得擴充任何 baseline 檔來讓檢查通過。
3. **修改程式碼**：只動與錯誤相關的程式碼（surgical edit）。
4. **重跑驗證**：先跑失敗的那個 Gradle 任務確認修好，最後執行 `pwsh -File scripts/local-ci.ps1` 完整跑一次，必須全部 `[PASS]`；仍失敗就回到步驟 1。
5. **回報**：簡述根因與修改的檔案；若屬非顯而易見的錯誤，依 CLAUDE.md 在對應 Issue 留除錯備忘。最後提醒使用者可執行 `/clear` 釋放上下文。

$ARGUMENTS
