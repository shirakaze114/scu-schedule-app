# SCU Schedule Parser

声明：这是一个 99.99% 由大模型生成的项目。

📱 一款 Android 课程表解析工具，可将教务系统课程表导入到系统日历。

![Android](https://img.shields.io/badge/Android-7.0+-green.svg)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-purple.svg)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-latest-blue.svg)

---

## ✨ 功能特点

- 🔐 **一键登录** - 内嵌 WebView 登录教务系统（有 BUG 不能用同意身份验证）
- 📅 **自动解析** - 自动获取并解析课程表数据
- 📆 **日历导出** - 将课程导入系统日历
- 🎯 **学期选择** - 满足特殊需要


<!--
---
## 📸 界面预览

| 登录页 | 设置页 | 确认页 | 课程列表 |
|:------:|:------:|:------:|:--------:|
| ![Login](docs/login.png) | ![Settings](docs/settings.png) | ![Confirm](docs/confirm.png) | ![Courses](docs/courses.png) | -->

---

## 📖 使用说明

### 第一步：登录

1. 打开应用，点击上方「登录」标签
2. 在 WebView 中完成教务系统登录
3. 登录成功后自动跳转到设置页

### 第二步：设置

1. **获取学期列表** - 点击「获取学期列表」按钮
2. **选择学期** - 从下拉框中选择当前学期（默认选中最新学期）
3. **设置第一周日期** - 点击日期卡片选择开学第一周的周一日期

### 第三步：解析课程

1. 点击「开始解析课程表」按钮
2. 解析成功后会显示 Toast 提示
3. 点击「已解析 xx 门课程」卡片查看课程详情

### 第四步：导出日历

1. 确保已设置「第一周周一的日期」
2. 点击「导出到系统日历」按钮
3. 授予日历权限后完成导出

---
## 🚀 快速开始

（AI生成 仅供参考）

### 环境要求

- Android Studio Hedgehog (2023.1.1) 或更高版本
- JDK 11+
- Android SDK 24+ (Android 7.0)
- 编译 SDK: Android 36


### 构建步骤

1. **克隆项目**
   ```bash
   git clone https://github.com/your-username/SCU_schedule_android.git
   cd SCU_schedule_android
   ```

2. **使用 Gradle 构建**
   ```bash
   # Windows
   gradlew.bat assembleDebug
   
   # macOS / Linux
   ./gradlew assembleDebug
   ```

3. **安装 APK**
   - 生成的 APK 位于：`app/build/outputs/apk/debug/app-debug.apk`
   - 通过 ADB 安装：`adb install app/build/outputs/apk/debug/app-debug.apk`

---

## 🔐 权限说明

```xml
<!-- 网络权限 -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

<!-- 日历权限 -->
<uses-permission android:name="android.permission.READ_CALENDAR" />
<uses-permission android:name="android.permission.WRITE_CALENDAR" />
```

| 权限 | 用途 |
|------|------|
| `INTERNET` | 访问教务系统 API |
| `ACCESS_NETWORK_STATE` | 检查网络状态 |
| `READ_CALENDAR` | 读取系统日历 |
| `WRITE_CALENDAR` | 写入课程事件到日历 |

---

## ⚠️ 免责声明

- 本项目仅供学习交流使用
- 请勿用于任何商业用途
- 使用本项目造成的任何后果由用户自行承担
- 如涉及版权问题，请联系删除

---
