# GPS Drifter 專案規則

Android（Kotlin + Compose + Gradle KTS）。模組：
- `app/`：App 本體（`service/` 前景服務、`data/` 地圖與設定、`ui/` 畫面）
- `core/simulation/`：純 Kotlin 漂移與移動引擎，不依賴 Android；新邏輯優先放這裡以便單元測試

## 開發流程（Issue → Branch → PR）
1. 從 Issue 開始：`gh issue view <N> --json title,body,labels`（只用 `--json`，不讀留言串；除錯或查舊問題時例外，除錯備忘寫在留言裡，用 `gh issue view <N> --comments` 讀）
   - 使用者口頭交代的功能或 bug 若還沒有 Issue，AI 先用 `gh issue create` 建立再開工
   - 每個 Issue 只處理一件事，做完由 PR 的 `Closes #N` 關閉
2. 開分支：`git switch main && git pull --rebase && git switch -c <type>/<N>-<kebab-slug>`
   - type 小寫對應 commit type，例如 `feat/12-route-loop`、`fix/15-tile-cache-crash`
3. 非小改動先寫 Plan 到 `.claude/plans/<N>.md`（已 gitignore，不進 repo），經使用者確認再動手
4. 在 feature branch 上依 commit 規範提交（見 `.gitmessage`）
5. 發 PR：`git push -u origin HEAD` → `gh pr create`，再加 `gh pr merge --squash --auto`（CI 綠燈後自動 Squash merge）
   - 標題 `Type: 主旨 (#N)`，body 第一行 `Closes #N`
6. 看 CI：`gh pr checks --watch`；失敗只看 `gh run view --log-failed | tail -50`
7. 合併由 auto-merge 處理，AI 不手動合併、不繞過 CI；需要擋下時 `gh pr merge <N> --disable-auto`
   - CI 已全綠時 `--auto` 會回報 `clean status` 而不合併：先徵求使用者同意，再用 `gh pr merge <N> --squash`。多個 PR 要分開下指令，並逐一用 `gh pr view <N> --json autoMergeRequest,state` 確認
8. AI 自行收尾，不等使用者通知：`gh pr checks <N> --watch` → `gh pr view <N> --json state` 確認 `MERGED` → `git switch main && git pull --rebase && git branch -D <branch> && git fetch -p`，接著直接進行下一步
   - CI 失敗或 PR 未合併時停下回報，不硬往下做
   - PR 合併後不得再 push 到同一分支（不會進 main）；追加修改一律從最新 main 另開新分支、新 PR
- `chore/`、`build/`、`ci/` 類變更可不綁 Issue

## 可直推 main 的變更（不開分支、不發 PR）
僅限 CI 本來就不會建置的檔案：`*.md`（含本檔）、`.gitmessage`、`docs/**`、`.github/pull_request_template.md`
- commit type 用 `Docs:` 或 `Chore:`；push 前照樣 `git pull --rebase`
- 只要動到程式碼、資源、Gradle 或 workflow，一律走 PR
- `secrets.yml` 的 gitleaks 會在直推後掃描，失敗時立即修正

## Issue 當除錯備忘錄
解決非顯而易見的錯誤（建置失敗、相容性、執行期 crash 等）後，AI 在對應 Issue 留言：
`gh issue comment <N> --body "..."`，內容包含：
- 錯誤摘要（關鍵訊息幾行，不貼完整 log）
- 根本原因與最終解法（含相關 commit 或檔案）
- 不得含真實座標、裝置序號、帳號、金鑰或內網位址
查舊問題時先用 `gh issue list --state all --search "<關鍵字>"`

## 權限例外（覆蓋全域「不 push」）
- 允許 push feature branch（`git push -u origin HEAD`）
- 只可直推上方「可直推 main」範圍的檔案；其他禁止 push `main`。一律禁止 force push、禁止在 CI 未通過時合併 PR（除第 7 步的 `clean status` 例外，只可用 `--auto`）

## 驗證（精簡輸出，省 token）
依改動範圍只跑必要任務，加 `-q --console=plain`：
| 改動路徑 | 指令 |
|---|---|
| `core/simulation/**` | `./gradlew :core:simulation:test -q` |
| `app/**` 邏輯 | `./gradlew :app:testDebugUnitTest -q` |
| `app/**` 資源、UI | 再加 `:app:lintDebug -q` |
| `gradle/**`、`*.gradle.kts` | `./gradlew check assembleDebug -q` |
| 任何 `.kt` / `.kts` | 再加 `ktlintCheck detekt -q`（CI 會跑，本機先擋） |
- 不要對整個專案跑 `ktlintFormat`：會改到二十多個無關檔案；格式問題只修自己動過的檔案
- 失敗時只讀輸出 `tail -50` 或 `build/reports` 摘要，不貼完整 log
- 本機需先 `. .\scripts\env.ps1` 設定 JAVA_HOME / ANDROID_HOME

## 地端 CI 與日誌（省 Token）
- `pwsh -File scripts/local-ci.ps1 [--clean]`：跑完整 CI 任務組（靜態檢查 → 單元測試 → 打包），`pre-push` hook 會自動執行；失敗時完整日誌寫入 `.ci-error.log`，用 `/fix-ci` 修復
- 讀 `.ci-error.log` 或任何建置日誌時，禁止一次讀取整份大型檔案：先擷取錯誤段落（Grep `FAILED` / `Exception` / `What went wrong`）或最後 50 行（`Get-Content -Tail 50`）

## 其他
- Public repo：Issue / PR / commit 不得放真實座標、裝置序號、帳號或金鑰
- 不更動 `libs.versions.toml` 的版本，除非 Issue 明確要求（獨立 `Build:` PR）
- 不得為了讓 CI 變綠而重新產生或擴充 baseline（`lint-baseline.xml`、`ktlint-baseline.xml`、`detekt-baseline.xml`）；新問題要修掉，真的要例外須經使用者同意
- 推 `v*` tag 會觸發 release workflow 並公開建立 GitHub Release：須經使用者同意並由使用者指定版本號
