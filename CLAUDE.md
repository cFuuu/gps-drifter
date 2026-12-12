# GPS Drifter 專案規則

Android（Kotlin + Compose + Gradle KTS）。模組：
- `app/`：App 本體（`service/` 前景服務、`data/` 地圖與設定、`ui/` 畫面）
- `core/simulation/`：純 Kotlin 漂移與移動引擎，不依賴 Android；新邏輯優先放這裡以便單元測試

## 開發流程（Issue → Branch → PR）
1. 從 Issue 開始：`gh issue view <N> --json title,body,labels`（只用 `--json`，不讀留言串）
2. 開分支：`git switch main && git pull --rebase && git switch -c <type>/<N>-<kebab-slug>`
   - type 小寫對應 commit type，例如 `feat/12-route-loop`、`fix/15-tile-cache-crash`
3. 非小改動先寫 Plan 到 `.claude/plans/<N>.md`（已 gitignore，不進 repo），經使用者確認再動手
4. 在 feature branch 上依 commit 規範提交（見 `.gitmessage`）
5. 發 PR：`git push -u origin HEAD` → `gh pr create`，再加 `gh pr merge --squash --auto`（CI 綠燈後自動 Squash merge）
   - 標題 `Type: 主旨 (#N)`，body 第一行 `Closes #N`
6. 看 CI：`gh pr checks --watch`；失敗只看 `gh run view --log-failed | tail -50`
7. 合併由 auto-merge 處理，AI 不手動合併、不繞過 CI；需要擋下時 `gh pr merge <N> --disable-auto`。合併後 `git switch main && git pull --rebase && git branch -d <branch>`
- `docs/`、`chore/` 類小變更可不綁 Issue

## 權限例外（覆蓋全域「不 push」）
- 允許 push feature branch（`git push -u origin HEAD`）
- 禁止 push `main`、禁止 force push、禁止在 CI 未通過時合併 PR（只可用 `--auto`）

## 驗證（精簡輸出，省 token）
依改動範圍只跑必要任務，加 `-q --console=plain`：
| 改動路徑 | 指令 |
|---|---|
| `core/simulation/**` | `./gradlew :core:simulation:test -q` |
| `app/**` 邏輯 | `./gradlew :app:testDebugUnitTest -q` |
| `app/**` 資源、UI | 再加 `:app:lintDebug -q` |
| `gradle/**`、`*.gradle.kts` | `./gradlew check assembleDebug -q` |
- 失敗時只讀輸出 `tail -50` 或 `build/reports` 摘要，不貼完整 log
- 本機需先 `. .\scripts\env.ps1` 設定 JAVA_HOME / ANDROID_HOME

## 其他
- Public repo：Issue / PR / commit 不得放真實座標、裝置序號、帳號或金鑰
- 不更動 `libs.versions.toml` 的版本，除非 Issue 明確要求（獨立 `Build:` PR）
