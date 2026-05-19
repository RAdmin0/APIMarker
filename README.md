# API Mark Manager

API Mark Manager 是一款 Burp Suite 插件，用于对 API 请求进行标记、管理、去重和批量标注。帮助渗透测试人员在大量代理历史中快速识别已测试、未测试、存在漏洞的接口。

## 功能特性

### 标记管理
- 在 **Proxy History**、**Repeater** 中右键标记请求（支持单选/多选，批量标记）
- 标记属性：标记类型、高亮颜色、Note 备注
- 预置模板：已测试、未测试、存在漏洞、需复查
- 自定义标记模板（名称 + 颜色 + 默认 Note），持久化保存
- 标记对话框支持添加路径参数规则、选择存储模式

### 扩展标记配置（精细去重）
- 支持为标记添加 **请求头**、**URL 参数**、**请求体参数** 规则，实现精细去重
- 扩展配置存储为去重键后缀：`|h:key=value|uq:key=value|b[type]:key=value`
- 双击标记行可查看/编辑扩展配置
- 扩展配置列在 Manager 表格中直接展示

#### 请求体参数类型

| 类型 | 说明 | Key 语法 | Value 匹配 |
|------|------|---------|-----------|
| `auto` | 自动检测（JSON → JSON Path，否则尝试 form） | JSON Path 或表单字段名 | 提取值相等 |
| `urlencode` | URL 编码表单 | 字段名 | 解码后值相等 |
| `json` | JSON 格式 | JSON Path：`user.name`、`items[0].id`、`items[*].id` | 解析后值相等 |
| `xml` | XML 格式 | XPath：`/root/element`（返回 XML 片段）、`//text()`（返回纯文本） | 序列化后字符串相等 |
| `from-data` | Multipart/form-data | 字段名 | 字段内容相等 |
| `generic` | 通用文本匹配（兜底，适合原生 GraphQL 等） | 任意搜索文本 | 可选额外关键字，Body 包含所有关键字即匹配 |

##### generic 类型详解
- Key 和 Value 均为子串搜索，**不区分大小写**
- Key 必须存在；Value 为可选约束（非空时同时包含才匹配）
- 适用场景：原生 GraphQL 请求、纯文本 body、非结构化内容

#### 预填与更新逻辑
- 重新标记已有请求时，对话框自动预填已有配置（标记类型、颜色、Note、扩展参数）
- 保存时按以下规则处理：

| 场景 | 行为 |
|------|------|
| **无已有标记** | 直接创建新标记 |
| **已有标记 + 仅改类型/颜色/Note/存储** | **直接更新**已有标记，不新增 |
| **已有标记 + 改了扩展参数** | 弹窗询问：**更新已有** / **新增独立** / **取消** |

- 更新已有标记：移除旧标记，用新配置创建，dedupKey 索引同步清理
- 新增独立标记：保留旧标记，添加新标记，两条规则共存

### 去重与路径参数化
- 复合去重键：`{scheme}|{domain}|{method}|{canonicalKey}`
- 路径参数规则支持通配符：`{id}`、`{uuid}`、`{int}`、自定义 `{param}`、`*`
- 右击标记弹窗中可直接编辑 URL 路径并保存为规则
- 规则变更后自动重新应用到已有标记

### 标记列表（主界面）
- 独立 Suite Tab，Burp Logger 风格
- 列：`# | Method | 域名 | 模式URL | URL | 标记类型 | 颜色 | 存储模式 | Note | 时间`
- 表头点击排序，拖拽移动列
- 下方显示 Request/Response（Burp 原生消息编辑器）
- 右键菜单：发送到 Repeater、删除标记、升级 Full 模式
- 支持多选操作

### 筛选栏
- 两行布局，实时筛选
- **域名筛选**：按域名过滤
- **URL 筛选**：按路径关键字过滤
- **排除扩展**：排除静态资源（.jpg、.png、.js、.css 等）
- **类型/颜色/存储模式筛选**

### 域名过滤
- Burp Scope 模式：仅显示/导入 Scope 内的请求
- 自定义域名列表：支持 `*` 和 `*.example.com` 通配符
- 可同时配置多个域名

### History 导入
- `从History导入API`：将 History 中所有 API 去重后导入
- 自动应用域名过滤和排除扩展配置
- 默认标记为"未测试"
- 异步执行，状态栏显示进度

### History 批量同步标记
- 基于 Manager 列表中已有的标记，对 History 的所有请求进行匹配标注
- 分为手动触发（工具栏按钮）和自动触发（右键标记后立即执行）
- 使用 dedupKey 精确匹配，O(1) 查找
- 异步执行，每批 500 条 yield 一次，大于 2000 条时弹出确认

### Proxy 自动标记
- 经过 Proxy 的新请求自动匹配 Manager 中的标记
- 自动设置高亮颜色和 Note（与其他插件 Note 兼容）

### 会话管理
- **新建会话**：清空当前标记，输入会话名称开始新会话（旧会话自动快照）
- **加载上次会话**：恢复上次的标记 + 规则 + 域名过滤
- **导入文件**：从 `.json` 或 `.json.gz` 文件加载
- **另存为**：将当前会话保存到指定文件路径
- **导出 CSV**：根据当前搜索条件导出为 CSV（含 BOM，Excel 兼容）

### 配置管理
- 标记模板管理（名称、颜色、Note、排序）
- 路径参数规则管理（Pattern、启用/禁用、编辑）
- 域名过滤配置（Burp Scope / 自定义域名）
- 排除扩展名配置（每行一个，支持批量，恢复默认）

### 存储模式
- **Full 模式**：保存完整请求/响应数据包
- **Light 模式**：请求体参数值清空（保留 key 和结构），响应截断至 2000 字节
- 支持 FORM/JSON/Multipart 三种格式的清洗

### 存储
- 所有数据存储在 `~/.burpmark/` 目录
- GZIP 压缩 JSON 格式
- **全局配置**（永久保存）：标记模板、排除扩展
- **会话数据**（随会话保存/加载）：标记列表、路径参数规则、域名过滤

## 安装

### 前置要求
- JDK 21
- Burp Suite（2023.1+，需 Montoya API）

### 构建 JAR

```bash
./gradlew jar
```

如果 JDK 21 不在默认 PATH：
```bash
JAVA_HOME="/path/to/jdk-21" ./gradlew jar
```

构建产物：`build/libs/api-mark-manager.jar`

### 加载到 Burp Suite
1. 打开 Burp Suite
2. **Extensions > Installed > Add**
3. 选择 `api-mark-manager.jar`
4. 点击 **Next** 完成加载

## 使用指南

### 启动
插件加载后弹出启动对话框：
- **新建空白会话**：输入会话名称，开始全新会话
- **加载上次会话**：恢复上次关闭时的标记数据
- **导入文件**：从已有的 `.json` / `.json.gz` 文件导入
- **取消**：使用默认设置启动

界面顶部信息栏显示当前会话名称和存储目录。

### 标记请求
在 **Proxy History** 或 **Repeater** 中右键请求：
- **标记为{模板名}**：快速应用模板的颜色和 Note
- **自定义标记…**：打开标记对话框，选择类型、颜色、填写 Note

标记对话框中可选：
- **添加为路径参数API**：将当前 URL 路径保存为规则，后续相同路径结构自动标记
- **保存请求/响应数据**：取消则仅记录元数据（Light 模式）

标记后自动扫描 History 中匹配的请求并标注。

### 从 History 导入
点击工具栏 **从History导入API**，自动：
1. 遍历 Burp Proxy History
2. 按域名过滤配置筛选
3. 按排除扩展名过滤
4. 按去重键去重（已存在则跳过）
5. 标记类型默认为"未测试"

### 管理标记
在 Manager 列表中：
- 单击查看 Request/Response
- 右键 **发送到 Repeater**
- 右键 **删除标记**
- 右键 **升级为 Full 模式**（从 Light 升级为完整数据包）
- 使用筛选栏过滤（域名、URL、类型、颜色、排除扩展）

### 配置
点击 **管理配置** 打开配置对话框：

| 标签页 | 功能 |
|--------|------|
| 标记模板 | 管理标记类型名称、颜色、默认 Note、排序 |
| 路径参数API | 管理 URL 路径参数规则，支持编辑和启用/禁用 |
| 域名过滤 | 选择 Burp Scope 或自定义域名列表 |
| 排除扩展 | 配置排除的扩展名（每行一个），如 `.jpg`、`.png` |

### 会话
- **新建会话**：输入名称自动保存当前会话快照
- **加载上次会话**：恢复上次标记数据
- **导入文件**：从文件加载替换当前标记
- **导出 CSV**：导出当前筛选结果
- **另存为**：保存到任意文件路径

### 同步标记到 History
工具栏 **同步标记到History**：基于 Manager 中的所有标记，对 History 中已有请求进行匹配标注（着色 + Note）。

标记后自动执行（无需手动点按钮）。

## 数据文件

存储目录 `~/.burpmark/`：

| 文件 | 说明 |
|------|------|
| `last-session.json.gz` | 上次会话的标记数据 |
| `rules.json.gz` | 路径参数规则 |
| `templates.json.gz` | 标记模板 |
| `domain-filter.json.gz` | 域名过滤配置 |
| `exclude-extensions.json.gz` | 排除扩展名配置 |
| `sessions/{name}_yyyy-MM-dd_HHmmss.json.gz` | 历史命名快照 |

## 项目结构

```
src/main/java/com/burpmark/
├── BurpMarkExtension.java          # 插件入口
├── model/
│   ├── Mark.java                   # 标记数据模型（含扩展配置）
│   ├── MarkKeyValue.java           # 扩展配置键值对（K/V/Alias）
│   ├── MarkStorageType.java        # LIGHT / FULL 枚举
│   ├── MarkTemplate.java           # 标记模板
│   └── PathParamRule.java          # 路径参数规则
├── core/
│   ├── CanonicalKeyGenerator.java  # URL 规范化引擎
│   └── MarkManager.java            # 核心业务逻辑（含去重匹配）
├── handler/
│   ├── ContextMenuProvider.java    # 右键菜单提供者
│   └── MarkProxyHandler.java       # Proxy 自动标记
├── storage/
│   ├── MarkStorageManager.java     # JSON GZIP 持久化
│   └── StartupManager.java         # 启动对话框
└── ui/
    ├── MarkSuiteTab.java           # 主界面 Tab
    ├── MarkTableModel.java         # 表格数据模型
    ├── FilterBar.java              # 筛选栏
    ├── MarkDialog.java             # 标记对话框（含预填与更新逻辑）
    ├── ExtendedConfigDialog.java   # 扩展配置编辑对话框
    ├── KeyValueTablePanel.java     # 可复用 K/V 表格组件
    ├── ConfigDialog.java           # 配置对话框
    ├── ConfigPanel.java            # 配置各标签页
    └── BurpUITheme.java            # UI 主题工具
```

## 编写环境

- **操作系统**: Windows 11
- **IDE**: VS Code / IntelliJ IDEA
- **JDK**: Zulu 21.0.11 (OpenJDK 21 LTS)
- **构建工具**: Gradle 9.3.1 (Gradle Wrapper)
- **编译SDK**: Java 21
- **API**: Montoya API 2025.10 (compileOnly 依赖)
- **JSON 处理**: FasterXML Jackson 2.17.x

## 兼容性

- **Burp Suite**: 2023.1+（需支持 Montoya API）
- **推荐的 Burp 版本**: 2024.x 及以上
- **JDK 最低要求**: 17（Gradle 要求），推荐 21
- **JAR 加载方式**: Extensions > Installed > Add

## 技术栈

- **JDK**: 21
- **API**: Montoya API 2025.10
- **构建**: Gradle + Kotlin DSL
- **JSON**: Jackson 2.17.x
- **UI**: Swing
