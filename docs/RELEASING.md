# 发版与版本号规则

**这条规则只有一个目的：让版本号永远单调递增，不出现回退、跳号。**

## 一、版本号只在这里改

`app/build.gradle.kts`：

```kotlin
val VERSION_CODE_BASE = 1      // 大版本基线 code
val VERSION_NAME_BASE = "1.0"  // 大版本基线名
val versionCodeValue  = 1      // 实际 code；patch = code - BASE
```

`versionName` 由 `patch` 自动拼成三段式（`1.0.0` → `1.0.1` → `1.0.2`…）。

- 修 bug / 补文案：只加 code（`1.0.1`、`1.0.2`…）
- 有新功能或不兼容变更：改 `VERSION_CODE_BASE` 与 `VERSION_NAME_BASE`（如 `100` / `1.1`，code 100 = 1.1.0）
- `versionCode` 对同一 `applicationId` 必须严格大于上一个已发布版本

## 二、发版流程

1. 修改 `app/build.gradle.kts` 里的 `versionCodeValue`（只改这一个数字）；
2. 跑门禁：`./gradlew test`、`./gradlew :app:lintModuDebug`、`./gradlew :app:assembleModuDebug`；
3. 提交并打 tag：`git tag -a v1.0.1 -m "1.0.1：…"`；
4. 推送：`git push origin main` 与 `git push origin v1.0.1`；
5. 在 GitHub Releases 发布新版本（见下）。

## 三、发布到 GitHub

1. **本地打签名包**：配置好 `keystore.properties`（格式见 `keystore.properties.example`），执行
   `./gradlew :app:assembleModuRelease`，得到 `app/build/outputs/apk/modu/release/app-modu-release.apk`；
   确认是已签名包（`apksigner verify`），并用 `aapt2 dump permissions` 核对没有 `INTERNET`。
2. **推送**：`git push origin main` 和 `git push origin vX.Y.Z`。
3. **建 Release**：GitHub 仓库页面 → Releases → Draft a new release → 选择 tag `vX.Y.Z`，
   标题「墨读 X.Y.Z」，正文写更新内容与安装说明，**拖入已签名 APK**（不要传 unsigned 或 debug），
   附上 SHA-256，勾选 Set as the latest release → Publish release。
4. **发后验证**：用无痕窗口（不登录）下载 APK，确认包名 `com.modu`、版本号正确、无网络权限；
   在 Android 8.0+ 真机安装后打开一本 TXT / EPUB 确认可读。

## 四、检查清单（发版前逐条勾）

- [ ] `versionCodeValue` 比上一个已发布版本大
- [ ] `versionName` 符合语义化版本，没有跳号
- [ ] `test` 全绿、`lint` 0 error、`assembleModuDebug` 能过
- [ ] 没有把签名密钥、APK、本地路径或崩溃日志带进仓库
- [ ] `git tag -a vX.Y.Z` 已打
