# Android-Radio
fork了Mineradio的仓库捣鼓出来的移动端播放器残血版，源项目链接：https://github.com/XxHuberrr/Mineradio-paused

## AndroidRadio（Mineradio Mobile Android 原生版）

启动器显示名称为 **AndroidRadio**，桌面图标由项目根目录的 `icon.ico` 生成；`applicationId` 保持 `com.mineradio.mobile`，可直接覆盖升级。

## 目录结构

```
Android-Radio/
├── android/       # Android 原生 Kotlin + Jetpack Compose + OpenGL ES 3.0 + Media3 ExoPlayer
├── backend/       # 可选的参考服务（Android 客户端不依赖它启动）
├── icon.ico       # 应用图标的原始素材
└── README.md
```

## 已实现功能

- **可视化引擎（OpenGL ES 3.00）**：
  - 封面粒子 + 辉光叠加双 Pass（支持 `封面粒子`、`滚筒隧道`、`星球`、`唱片`、`星河`、`月蚀圣环`、`雨幕霓虹`、`折光蝶群`、`深海绽放` 9 个原生预设）
  - `音域回响` 预设通过本地 WebView 离线加载 Three.js 音域可视化，并随系统音频频谱与播放状态变化
  - 涟漪波纹（改为 `uniform vec4 uRipples[12]`，避免移动端 `FloatType` 纹理兼容问题）
  - 1,400 点背景星河层
  - 3D 歌词舞台（Canvas 动态文字/译文纹理 + 逐行扫光填充 + 420 点歌词星河）
  - 触控交互：单指拖动旋转镜头、轻触产生涟漪、双指捏合缩放、双击回正视角
- **音频驱动**：Media3 ExoPlayer 播放 + Android `Visualizer` FFT 实时提取 `bass / mid / treble / beat / energy`
- **网易云音乐对接**：二维码扫码登录、账号密码登录、应用内官方网页登录与安全验证、Cookie 持久化恢复、我的歌单、每日推荐、关键词搜索、双语歌词同步
- **播放与调试**：自动连播（默认开启，可在设置中关闭）、后台返回后恢复封面与歌词纹理

## 应用内官方网页登录与安全验证（0.1.7+）

登录页的 **网页** 标签会在应用内打开网易云官方登录页（`https://music.163.com/#/login`）。账号输入、登录以及服务端要求的滑块等安全验证都在同一个官方页面及其真实 WebView 会话中完成，不再把旧客户端生成的验证地址交给另一个应用。

1. 在登录页选择 **网页**，点击 **打开官方网页登录**。
2. 在官方页面内登录并完成验证；遇到风险校验时可使用页内刷新按钮重新出题。页面由官方提供，AndroidRadio 不计算、不重放滑块答案，也不伪造设备标识。
3. 页面成功登录并产生 `MUSIC_U` 后，客户端通过系统 `CookieManager` 读取该 WebView 的 HttpOnly 登录 Cookie（不通过页面 JavaScript 读取密码或令牌），调用账号资料接口核验，再持久化到原生会话并进入播放器。
4. 若已出现登录凭证但同步暂时失败，页面会保留并提供 **重试同步**；登录页加载失败可 **重新加载官方登录页**。关闭登录页或退出账号会清理此浏览器会话。

直接 **扫码** 或 **密码** 登录仍保留。若这些旧接口收到 `-462`（安全验证），AndroidRadio 会放弃这次旧请求并自动切到官方网页登录，由官方网页重新建立并验证自己的会话。此前“跳官方 App 验证”的相册登录码与深链交接已移除；应用不再申请相册写入权限，也不需要安装官方客户端。

官方网页由网易云控制，其登录可用性、页面改版和验证要求以服务端为准；本流程不保证跳过验证，需用户在官方页面内完成交互。

## 音域回响渲染兼容（0.1.8+）
`音域回响` 的打包样式使用 Tailwind CSS v4。部分旧版 Android System WebView 尚不支持 CSS 级联层 `@layer`，会连同场景容器的宽高、定位等工具类一起丢弃，导致 Three.js 画布尺寸异常、舞台只剩纯黑背景。

WebView 桥接页现在额外加载 `assets/mineradio-mobile-compat.css`：将场景根节点固定到 WebView 实际视口，并为旧引擎提供等价的原生 CSS 布局规则；支持新语法的 WebView 继续使用原始样式。此修复仅增加本地样式表，不新增定时器、轮询、后台任务或唤醒锁。

## 1. 可选的参考后端

需要 Node.js 18+（本机已安装 Node v24）：

```powershell
cd mineradio-mobile\backend
npm.cmd install
node server.js
```

启动后默认监听 `http://0.0.0.0:3000`。Android 0.1.7 的登录、音乐库和播放直接访问网易云服务，无需启动或配置此服务。

## 2. 编译与运行 Android 工程

> 注意：当前开发环境未安装 JDK / Android SDK，请使用 **Android Studio**（Ladybug / 2024.2+）打开 `mineradio-mobile/android` 目录。

1. 打开 `mineradio-mobile/android`，等待 Gradle 同步依赖（Kotlin 2.0.21 / AGP 8.7.2 / Compile SDK 35）。
2. 连接 Android 8.0+（API 26+）真机或开启了 OpenGL ES 3.0 的模拟器，点击 **Run**。
3. 首次启动请允许**麦克风/录音权限**（仅用于绑定 ExoPlayer `audioSessionId` 的 `Visualizer` FFT 频谱采集，不会录制声音）。

## 许可说明

原项目 Mineradio 采用 **GPL-3.0-only** 授权，本移植工程的着色器数学模型与设计借鉴自 Mineradio，请遵循原仓库许可证与网易云音乐服务条款，仅用于个人学习交流。
