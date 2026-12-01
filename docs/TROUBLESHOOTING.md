# PhoneBrowser 常见排障手册（Troubleshooting）

本文档汇总编译构建、跨进程运行、本地代理前置链路以及 GeckoView 防检测配置调试中的高频问题与标准排查方法。

---

## 1. 编译与安装问题

### Q1：安装 APK 到模拟器时报 `INSTALL_FAILED_NO_MATCHING_ABIS`
- **原因**：为缩短日常真机编译体积与耗时，`app/build.gradle.kts` 默认引入 `geckoview-omni-arm64-v8a` 并限制 `abiFilters += listOf("arm64-v8a")`，而电脑端 Android 模拟器多为 `x86_64`。
- **解决**：
  1. 在 `app/build.gradle.kts` 中将依赖临时改为 `org.mozilla.geckoview:geckoview-omni:<同版本号>`；
  2. 注释掉 `ndk { abiFilters += ... }` 后重新执行 `.\gradlew.bat assembleDebug`（提交代码前注意确认是否需恢复单架构配置）。

### Q2：Gradle 编译报 Java 版本不兼容或找不到 SDK
- **原因**：AGP 8.x 与 GeckoView 153 要求 **JDK 17**，`local.properties` 需指向本机 Android SDK。
- **解决**：检查 `java -version` 是否为 17，并确认项目根目录存在 `local.properties`（内容形如 `sdk.dir=C\:\\Users\\<用户名>\\AppData\\Local\\Android\\Sdk`，该文件已被 `.gitignore` 忽略，换新电脑需重新生成）。

---

## 2. 代理与网络连接问题

### Q3：填入海外住宅代理（如 BrightData / IPRoyal）后测试连接超时
- **原因**：国内移动/宽带网络通常无法直连海外住宅代理服务商网关，需先具备前置科学网络通道（系统 VPN TUN 或本机 Clash/v2rayNG 链式代理端口）。
- **排查步骤**：
  1. 查看 App 首页顶部的前置状态胶囊（`ProxyPrerequisiteMonitor`）：
     - 显示 **`未开代理 · 点击`**：开启手机 VPN 或链式代理软件；
     - 显示 **`VPN 已绕过`**（`FAILED_VPN_BYPASSED`）：检查 VPN 软件的“分应用代理 / 绕过局域网与中国大陆”设置，确保 `PhoneBrowser` 未被排除在代理名单之外；
     - 显示 **`待启链式 · 点击`**：App 已探测到本机开放了常见中转端口（如 `7890` / `10808`），点击胶囊一键启用链式转发即可；
     - 显示 **`链式异常 · 点击`**：曾开启链式代理但当前中转端口已关闭或与 VPN 冲突，点击抽屉切换回 VPN 模式或修正端口。

### Q4：保存包含中文或大量字段的 Cookie 时卡住 25 秒才返回或保存失败
- **原因**：HTTP `Content-Length` 定义的是 **UTF-8 字节数**而非字符数。多字节字符若用 `Reader` 按字符长度读取会导致阻塞等待后续字节直至 `soTimeout`。
- **规范检查**：检查 `ProxyControlServer.kt` 的请求体读取逻辑，确保始终基于 `BufferedInputStream` 按 `ByteArray(contentLength)` 精确读取字节后再用 `StandardCharsets.UTF_8` 解码。

---

## 3. 浏览器子进程与指纹生效问题

### Q5：打开浏览器环境瞬间闪退，日志报 `kotlin.UninitializedPropertyAccessException: lateinit property repository has not been initialized`
- **原因**：触犯了 **红线 1**——在 `:browser0` 独立进程运行的 `BrowserActivity`（或其引用的辅助类）中直接调用了 `PhoneBrowserApp.instance.repository / proxyManager`。
- **解决**：`PhoneBrowserApp` 的数据库与代理管理器仅存在于主进程。`:browser0` 所需初始数据一律通过 `BrowserSlotManager` 的启动 `Intent` Extras 传入；运行期状态回写一律走 `ProxyControlServer` HTTP 接口。

### Q6：修改了 `GeckoConfigBuilder` 中的某项 `prefs`，但重开已有环境发现未生效
- **排查三步曲**：
  1. **确认进程是否真正重拉**：如果目标环境当前已经在 `:browser0` 中存活，点击打开会命中 `FLAG_ACTIVITY_REORDER_TO_FRONT` 直接唤起已有窗口而不会重新读取启动 YAML。请先关闭该浏览器环境再重新打开。
  2. **检查反向分支是否显式重置**：Firefox 会把历史 `prefs` 缓存在环境目录的 `prefs.js` 中。如果你只在 `if (enabled)` 时写入了键值，而在 `else` 分支什么都没写，切回关闭态时旧 `prefs.js` 的值仍会残留生效——必须在 `collectPrefs()` 的所有分支显式赋重置值。
  3. **确认 `user.js` 写入正常**：检查 `GeckoConfigBuilder.writeConfigFile()` 是否正常覆写了 `filesDir/gecko_profiles/<profileId>/user.js`。

---

## 4. 真机调试常用 ADB 命令速查

```powershell
# 查看当前主进程与 :browser0 独立进程是否存活及对应 PID
adb shell ps -A | findstr phonebrowser

# 实时抓取应用关键运行与异常日志（含内置 WebExtension 输出）
adb logcat -v time | findstr /I "phonebrowser PB-EXT GeckoConsole AndroidRuntime"

# 清空日志缓冲区后重新复现问题
adb logcat -c
```
