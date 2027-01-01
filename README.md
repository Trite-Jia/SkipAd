# 轻跳 · SkipAd

Android 13+ 本地广告跳过工具。通过系统无障碍服务查找并点击广告控件，无需 Root。v1.1.0 要求 API 33 或更高，面向 API 37。

[下载签名 APK](https://raw.githubusercontent.com/Trite-Jia/SkipAd/main/downloads/SkipAd.apk) · [校验值与版本](downloads/latest.json) · [技术方案](DESIGN.md) · [规则文件](app/src/main/assets/rules.json)

<img src="docs/home.png" width="30%" alt="首页" /> <img src="docs/apps.png" width="30%" alt="应用名单" /> <img src="docs/rules.png" width="30%" alt="规则管理" />

## 首次使用

1. 安装 `downloads/SkipAd.apk`，按向导选择功能。只在确认安装来源和授权范围后，进入系统无障碍设置，手动开启“轻跳”。部分系统会限制侧载应用的无障碍权限。
2. 返回首页确认“无障碍服务已连接”。如只想试用哔哩哔哩和知乎，在“应用”中打开“仅处理黑名单”，将两款应用设为黑名单。默认模式处理未豁免的应用。白名单始终优先，另有内置豁免包名，详见 Engine.protectedApp。
3. 遇到误点可在首页暂停、关闭相应类型或添加白名单。完全撤销访问权限请到系统设置关闭服务。
4. 在“规则”中新建条目，按包名指定开屏或弹窗，输入按钮文字、描述或资源 ID 末段。例如 `com.zhihu.android:id/btn_skip` 填写包名 `com.zhihu.android` 和 ID `btn_skip`。点击已建规则可编辑、删除。不要为“同意”“确认”等通用按钮配置规则。

## 工作范围与隐私

- 默认在前台包名切换后的 6.5 秒内识别开屏，匹配倒计时、角落的跳过文字或目标应用 ID。弹窗需有明确的关闭广告标签、专用 ID 或自定义规则。全屏热区、普通关闭按钮、密码框和编辑框不作为通用目标。控件树不可见、仅图片绘制的广告可能漏跳。
- v1.1.0 增加贴吧的带秒数关闭广告文案识别，处理哔哩哔哩的分离式倒计时控件，优先检查两款应用的上层控件。此类识别需要更新 APK。规则 v2 同时更新哔哩哔哩的广告关闭 ID。资源名和界面结构随应用版本变化，识别效果需结合实际投放验证。
- 防跳转默认关闭。开屏时检测到“摇一摇查看详情”等提示后 1.8 秒内，若直接切换到已知购物应用，尝试一次系统返回。两个应用都需在处理范围内。不能屏蔽传感器、阻止所有 Intent 或保证不误退主动跳转。
- 无障碍服务拥有读取前台界面、执行操作的能力。事件限流，单次最多访问 160 个节点，限制深度和耗时。无定时联网、截图、埋点或屏幕内容日志。配置及操作计数仅存本地，计数代表系统接受的动作。手动检查更新通过 HTTPS 访问 GitHub，对方可见来源 IP。无需上传应用列表或识别内容。
- “规则”检查主分支的规则文件，限制 128 KiB 和 500 条。在线仅接受通过格式校验的 ID 规则，版本递增且用户确认后应用，可恢复内置版本。“设置”读取 `downloads/latest.json` 并比较 versionCode，由浏览器下载 APK、系统校验签名并确认安装。更新依赖公开可读的 GitHub Raw，无法访问时继续使用本地版本。更新信任此仓库的维护者，清单 SHA-256 供手动核对。

## 构建与发布

本机验证环境为 JDK 25、Android SDK Platform 37.0、Build Tools 36.0.0、Gradle Wrapper 9.6.0。配置 ANDROID_HOME 或用 Android Studio 生成 local.properties。在项目根目录运行以下 PowerShell 命令。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat -PwithFixture :fixture:assembleDebug
```

调试版位于 `app/build/outputs/apk/debug/app-debug.apk`，包名带 .debug。可选 fixture 是独立测试应用，不打入正式 APK。

同一包名覆盖升级必须保留原签名。发布者应离线安全备份本地 `.signing/skipad.jks` 和 `.signing/password`，两者均不进 Git。独立构建者可以用自己的 PKCS12 密钥，别名 skipad，密钥与存储使用相同密码，密码文件仅含一行密码。缺少本地签名配置时 release 产物未签名。

更新应用时先递增 app/build.gradle 中的版本，运行以下命令，核对签名证书并将源码、downloads 目录一起提交。仅更新规则时递增规则文件顶层 version 并提交到 main。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease
.\tools\package.ps1
```

初版签名证书 SHA-256 为 `cac516af06f30d50605785c442d57d14340ca4dbc148e6f0fb532d01e42ff25c`。

## 验收

在 Android 13 和 Android 17 模拟器验证 v1.1.0 启动、权限向导、弹窗及防跳转。JVM 测试覆盖规则文件、开关、名单、分离式倒计时、普通按钮和防跳转时限。模拟场景不代表真实广告出现率或拦截率。

使用单独的空白模拟器安装调试版和两份 fixture APK。给调试版开启无障碍并在向导里打开摇一摇防跳转。确保没有其他轻跳服务同时运行。以下命令中的 serial 需换成实际模拟器编号。

```powershell
$serial = 'emulator-5584'
adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r fixture/build/outputs/apk/sourceApp/debug/fixture-sourceApp-debug.apk
adb -s $serial install -r fixture/build/outputs/apk/destination/debug/fixture-destination-debug.apk
# 在模拟器完成向导和授权后运行
.\tools\check-emulator.ps1 -Serial $serial
```

脚本比较普通按钮和广告关闭按钮，并向模拟器传入加速度值，触发两个独立样例应用之间的跳转。带有广告提示时应自动返回，普通页面应留在目标应用。仅调试版会识别本地测试目标包，正式版只处理内置购物应用名单。样例没有网络权限。

真机连接后，先用 `adb devices -l` 确认可用设备。在用户指定手机安装正式包，由用户手动授权无障碍。记录手机型号、系统、哔哩哔哩和知乎版本。每款应用分别测试冷启动、热启动、普通弹窗、白名单、暂停和主动跳转。出现实际广告时记录是否找到按钮、是否误点、是否返回。再验证锁屏、待机和耗电。不要收集包含个人信息的界面日志。内置应用 ID 均需按实际版本验证。

### 批量启动检查

使用 PowerShell 7。将下面的设备序列号替换为 adb devices 显示的值。第一条命令只核对预选应用的版本及入口。第二条命令需要手机解锁、轻跳已连接且首页显示“自动跳过中”，会依次启动指定应用，测试期间请勿操作手机。省略 Packages 时，默认检查百度贴吧、百度网盘、百度地图、哔哩哔哩、知乎、小红书、美团、高德地图和抖音。请注意视频应用可能自动播放。

```powershell
.\tools\smoke.ps1 -Serial '设备序列号' -InventoryOnly
.\tools\smoke.ps1 -Serial '设备序列号' -Packages com.baidu.tieba,com.baidu.netdisk,com.baidu.BaiduMap
```

脚本不清空数据或强停应用。ProcessAbsentAtStart 仅表示启动前未发现主进程。Splash、Popup、Back 是测试窗口内的全局计数增量，需要人工核对界面变化。零次可能是未展示广告、没有匹配到按钮或应用被豁免。CandidateIds 只包含采样时可见的候选资源名，短时控件可能未被采到。Activities 列出采样时的前台页面及相对启动命令返回的毫秒数，可用于核对广告页与主页的切换，不能作为精确跳过耗时。
