# AutoLedger（轻松记）

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%2015%2B-3DDC84.svg)](#环境要求)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF.svg)](#技术栈)
[![Offline](https://img.shields.io/badge/Network-0%20Permissions%20%7C%20100%25%20Offline-success.svg)](#隐私与安全设计)

**轻松记（AutoLedger）** 是一款 **100% 离线、零网络权限** 的 Android 自动记账应用。通过无障碍服务与动账通知双通道监听，自动识别微信、支付宝、云闪付的支付与账单结果，并内置端侧规则引擎与可选本地小语言模型（LiteRT-LM），在完全离线的前提下提供收支统计、消费洞察与自然语言查账能力。

---

## 核心特性

### 1. 隐私优先与完全离线
- **零网络权限**：在 `AndroidManifest.xml` 中显式移除 `INTERNET` 与 `ACCESS_NETWORK_STATE` 权限（`tools:node="remove"`），从系统层面杜绝数据上传。
- **本地存储**：所有账单、分类、账户与商户规则均存储于本地 Room（SQLite）数据库。
- **受限监听范围**：无障碍服务仅监听微信（`com.tencent.mm`）、支付宝（`com.eg.android.AlipayGphone`）、云闪付（`com.unionpay`）的支付完成与账单结果页，不读取密码页与聊天隐私。

### 2. 多平台双通道自动采集
- **支持平台**：微信支付、支付宝、云闪付。
- **双通道协同与增量合并**：同时支持无障碍页面解析（`AutoBookkeepingAccessibilityService`）与系统通知监听（`PaymentNotificationListenerService`）；在去重窗口内自动去重，并优先合并更完整的商户名与支付方式（如银行卡尾号）。
- **离线中文 OCR 兜底**：内置 ML Kit 中文离线 OCR（`OfflineOcrEngine`），用于辅助识别 XWeb 或受 `accessibilityDataSensitive` 保护的账单页面。
- **全类型账单支持**：支持支出、收入、退款（统计净支出时自动冲销）及内部转账（不重复计入收支）。

### 3. 智能分类与账户管理
- **自动分类与学习**：内置多维度商户/关键词分类规则，支持自定义分类与商户映射规则，命中自动累计统计。
- **多账户与卡号匹配**：自动识别支付渠道与银行卡尾号，支持自定义账户、别名与按账户筛选账单。

### 4. 离线 AI 财务分析与自然语言查账
- **实时规则洞察（无需模型即可用）**：
  - 月度/年度净支出、退款冲销、环比变化与笔均统计
  - Top 分类/商户排行、餐饮/周末/深夜消费习惯分析
  - 基于统计分布的异常大额消费检测
  - 周期性固定扣款与订阅识别
- **自然语言查账**：支持用中文直接提问（如时间范围、平台、分类、银行卡尾号、商户、最大支出、异常消费、固定扣款等），基于本地数据库精确计算结果。
- **可选端侧小语言模型（SLM）**：
  - 集成 Google AI Edge **LiteRT-LM**，支持导入本地 `.litertlm` / `.task` 模型文件（如 Qwen3 系列量化模型）。
  - 优先尝试 GPU 推理并自动回退 CPU，空闲 45 秒后自动卸载释放内存。
  - 支持流式生成中文财务复盘报告、自然语言查账润色以及未分类商户的智能归类。

### 5. 数据导出与备份恢复
- **CSV 导出**：带 UTF-8 BOM 编码，可直接用 Excel 正常打开中文账单。
- **JSON 全量备份与恢复**：完整导出/还原分类、账户、商户规则与全部账单记录。

---

## 技术栈

| 模块 | 选型 |
| :--- | :--- |
| 语言与构建 | Kotlin `2.3.20` · Android Gradle Plugin `9.2.0` · Java 17 · KSP |
| UI 框架 | Jetpack Compose · Material 3（支持大屏自适应 `NavigationRail`） |
| 本地数据库 | Room `2.8.5`（含 Schema 导出） |
| 序列化 | Kotlinx Serialization JSON |
| 离线 OCR | Google ML Kit Text Recognition Chinese（端侧打包） |
| 端侧大模型 | Google AI Edge LiteRT-LM (`litertlm-android`) |
| 测试 | JUnit 4 · Kotlinx Coroutines Test · Compose UI Test |

---

## 项目结构

```text
app/src/main/kotlin/com/autoledger/app/
├── ai/          # 财务洞察引擎、自然语言查账、LiteRT-LM 本地小模型运行时
├── data/
│   ├── backup/  # JSON 全量备份与恢复、CSV 导出
│   ├── db/      # Room Database、Entities、DAOs 与初始种子数据
│   ├── model/   # 枚举与金额格式化工具
│   └── prefs/   # 应用偏好设置
├── engine/      # 微信/支付宝/云闪付解析器、去重合并管道、分类器与离线 OCR
├── service/     # 无障碍自动记账服务、动账通知监听服务与入账提醒
├── ui/          # 账单、统计、AI分析、账户、设置五大模块及 Compose 组件
└── util/        # 权限状态检查与引导工具
```

---

## 快速开始

### 环境要求
- Android Studio（支持 AGP `9.2.0` 与 Kotlin `2.3.20`）
- JDK 17
- Android SDK `37`（最低运行版本 `minSdk = 35`，即 Android 15+）

### 克隆与构建

```bash
git clone https://github.com/ccxina/AutoLedger.git
cd AutoLedger
```

在项目根目录执行构建与单元测试：

```bash
# Windows (PowerShell / CMD)
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest

# macOS / Linux
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

### 首次使用配置
1. 安装并打开 **轻松记**，前往 **「设置」** 页面。
2. 按需开启 **无障碍服务**（用于自动识别支付/账单页面）与 **通知使用权**（用于监听动账通知）。
3. 建议开启 **通知提醒权限** 与 **忽略电池优化**，以保证后台记账稳定触发。
4. （可选）在 **「AI分析」** 页面右上角点击模型状态入口，导入本地 `.litertlm` / `.task` 端侧模型文件以启用本地大模型增强分析。

---

## 隐私与安全设计

- 本应用不接入任何云端接口、统计 SDK 或广告 SDK，**完全无网络权限**。
- 可在「设置」中开启调试抓取日志或手动抓包快照，仅用于本地排查解析规则，支持随时一键清空。

---

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
