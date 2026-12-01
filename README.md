<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="80" height="80" alt="HostShift 图标">

# HostShift

HostShift 是 Android 上的 Hosts 分组切换工具。把开发、测试环境的域名映射分别存成分组，就能在手机上切换同一个域名指向的服务器。它通过 Android 本地 VPN 处理 DNS，无需 Root。

## 运行截图

| 分组首页 | 合并规则 |
| --- | --- |
| <img src="docs/screenshots/home.png" width="264" alt="HostShift 首页，VPN 运行中，开发和静态资源分组已启用"> | <img src="docs/screenshots/merged-rules.png" width="264" alt="合并规则页显示域名、目标 IP 和来源分组"> |

## 第一次切换环境

1. 在首页点 **＋ 添加 → 新建分组**，输入名称和 Hosts 内容，点 **保存分组**。已有 Hosts 文件时，也可以选 **导入文件（可多选）**，每个 UTF-8 文本文件会成为一个分组。
2. 打开分组右侧的开关。新建和导入的分组默认停用，点分组名称可以查看或编辑内容。
3. 点底部的 **查看合并规则**，核对域名、目标 IP 和来源分组。可同时启用多个分组。
4. 回到首页点 **启动 VPN**，首次启动时允许 Android 的 VPN 连接请求。之后切换分组，只有生效的映射发生变化时才会自动重连。

例如，「开发」把 `api.example.test` 指向 `192.0.2.10`，「测试」把它指向 `192.0.2.20`。从开发切到测试时，先关闭「开发」，再开启「测试」。如果同时开启，同一域名的两条 IPv4 规则会冲突，HostShift 会指出冲突的分组和地址，并保留原配置。

## Hosts 写法

以下地址用于演示，使用时换成手机可访问的服务器地址。

```text
# 同一 IP 可以对应多个域名
192.0.2.10  api.example.test  web.example.test

# 前导点匹配子域名，例如 img.assets.example.test
192.0.2.12  .assets.example.test

# 同一域名可以同时配置 IPv4 和 IPv6
2001:db8::10  api.example.test
```

首页支持按分组名、域名或 IP 搜索，也可以只看已启用的分组。导入的内容保存在应用内，移动或删除原文件不影响已保存的规则。源文件有更新时，可以编辑分组或重新导入。

## 切换后仍连到旧环境？

先用 **查看合并规则** 确认映射，再确认首页显示 VPN **运行中**。业务 App 可能仍在使用已缓存的 DNS 结果或已有连接，可以重开业务 App 后再试。通过 HTTPDNS、DoH 或直连 IP 发出的请求可能绕过本地 DNS 映射。

## 构建与安装

使用 JDK 17、Android SDK Platform 36 和仓库自带的 Gradle Wrapper。应用最低支持 Android 4.4（API 19）。在仓库根目录运行：

```sh
bash gradlew :app:assembleGithubDebug
```

APK 位于 `app/build/outputs/apk/github/debug/app-github-debug.apk`。手机开启 USB 调试并连接电脑后，可以运行：

```sh
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

HostShift 沿用 Virtual Hosts 的包名 `com.github.xfalcon.vhosts`。覆盖安装并保留已有分组需要新旧 APK 的签名一致。

运行单元测试和 Android Lint：

```sh
bash gradlew :app:testGithubDebugUnitTest :app:lintGithubDebug
```

## 来源与许可

HostShift 基于 xfalcon 的 Virtual Hosts 开发，沿用 GPL-3.0-or-later 许可。原项目的 VPN 实现使用了采用 Apache License 2.0 的 LocalVPN。[上游项目](https://github.com/x-falcon/Virtual-Hosts) · [LocalVPN](https://github.com/hexene/LocalVPN) · [许可证](LICENSE) · [隐私政策](privacy.md)
