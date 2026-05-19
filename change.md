# 变更日志

## 2026-05-10

### 去重逻辑重构
- **去重键**：从单一的 `canonicalKey`（URL 路径模式）改为复合 key：`{scheme}|{domain}|{method}|{canonicalKey}`
- 不再区分手动/自动标记，统一进行去重
- `MarkManager.extractDomain()` 提升为 `public static`，新增 `extractScheme()` 和 `generateDedupKey()` 方法
- 新增 `getMarkByKey(url, method, canonicalKey)` 替换原 `getMarkByCanonicalKey()`
- `MarkProxyHandler` 适配新去重查询方法
- 预留参数去重扩展：`generateDedupKey()` 后续追加 `|{paramsKey}` 即可支持

### 隐藏/忽略的字段
- `DedupeRule.compiledPattern` 添加 `@JsonIgnore`，类添加 `@JsonIgnoreProperties(ignoreUnknown = true)` 兼容旧数据

### UI 主题适配
- 使用 `api.userInterface().currentDisplayFont()` 设置表格字体，行高根据字体自动计算
- 使用 `api.userInterface().currentTheme()` 自动适配深色/浅色主题
- 使用 `api.userInterface().applyThemeToComponent()` 对面板和滚动区应用 Burp 主题
- 硬编码颜色（`Color.WHITE`、`Color(#F5F5F5)` 等）替换为根据主题动态计算
- `BurpUITheme` 集中管理表格样式、表头加粗、背景色

### 标记模板
- 模板新增 `sortOrder` 字段，默认 0
- 右键菜单按 `sortOrder` 升序排列
- `getTemplates()` 返回排序后的列表
- 默认模板排序：已测试(1)、未测试(2)、存在漏洞(3)、需复查(4)
- 模板持久化存储到 `~/.burpmark/templates.json.gz`

### 右键菜单重构
- 菜单项遍历所有标记模板动态生成（"标记为{模板名}"）
- 快捷键标记直接从模板读取颜色和 Note，不硬编码
- 支持 Repeater 等编辑器上下文（`messageEditorRequestResponse()`）
- 移除旧的子菜单和硬编码快捷项
- 标记后自动刷新 Manager 表格

### 标记对话框（MarkDialog）
- 打开时根据初始选中的标记类型自动填入颜色和 Note
- 切换类型时联动更新颜色和 Note
- 颜色下拉增加空值选项（"无"）
- 接受可选 `MarkTemplate` 参数预填
- 支持添加为路径参数API规则（checkbox）
- 支持选择存储模式（Full/Light）

### 表格列调整
- 列顺序：`# | Method | 域名 | 模式URL | URL | 标记类型 | 颜色 | 存储模式 | Note | 时间`
- `#` 列为序号，按添加顺序递增
- 域名列自动从 URL 提取
- 时间格式改为 `yyyy-MM-dd HH:mm:ss`
- 表头支持点击排序（`setAutoCreateRowSorter(true)`）
- 表头支持拖拽移动列顺序（`setReorderingAllowed(true)`）
- 行交替颜色

### 筛选栏（FilterBar）
- 两行布局（BoxLayout Y_AXIS），Logger 风格
- 新增字段：域名筛选、URL 路径筛选、排除扩展名筛选
- 类型和颜色筛选改为可编辑下拉框（`JComboBox` + `setEditable(true)`）
- 类型下拉列举所有模板名称，可手动输入自定义值
- 颜色下拉包含空值 + 所有颜色选项
- 构造方法增加 `MarkManager` 参数
- 清除筛选按钮，实时触发筛选刷新
- 排除扩展字段预先填充 Manager 中的配置值

### 存储管理（MarkStorageManager）
- 所有配置文件存储于 `~/.burpmark/` 目录
- 使用 GZIP 压缩 JSON 格式存储
- 自动创建 `sessions/` 子目录
- 支持方法：saveSession/loadSession、saveRules/loadRules、saveTemplates/loadTemplates、saveDomainFilter/loadDomainFilter、saveExcludeExtensions/loadExcludeExtensions
- 导入方法 `importJson()` 自动检测 `.gz` 后缀解压
- 导出方法：exportJson、exportCsv、exportMarkdown

### 全局 vs 会话配置分离
- **全局配置**（永久保存）：标记模板、排除扩展
- **会话配置**（随会话保存/重置）：标记列表、路径参数API规则、域名过滤

### 启动管理器（StartupManager）
- 启动对话框：`新建空白会话`、`加载上次会话`、`导入文件`、`取消`
- `loadGlobalConfigs()`：加载标记模板 + 排除扩展全局配置
- `startNewSession()`：重置规则 + 域名过滤，新建会话
- `loadLastSession()`：加载标记 + 规则 + 域名过滤
- `importSession()`：从文件导入标记
- `saveSessionSnapshot()`：保存所有配置 + 命名会话快照到 `sessions/` 目录

### 会话管理（Manager 页面）
- 工具栏按钮：`新建会话`、`加载上次会话`、`导入文件`、`导出CSV`、`另存为`
- 信息栏显示当前会话名称、存储目录、上次会话文件状态
- 新建会话时自动保存当前会话快照
- 加载上次会话确认对话框
- 导入文件替换当前所有标记 + 设置会话名称
- 另存为：通过文件选择器保存到任意路径（支持 .json / .json.gz）

### 域名过滤
- 支持 Burp Scope 模式（`api.scope().isInScope()`）
- 支持自定义域名列表（支持 `*` 和 `*.example.com` 通配符）
- 域名列表支持添加、编辑、删除、双击编辑
- Manager 列表中自动应用域名过滤（当筛选栏域名为空时）

### 排除扩展配置
- 用户可配置排除的扩展名列表，每行一个
- 自动规范化输入（`jpg` → `.jpg`）
- 默认排除：`.jpg`, `.png`, `.js`, `.css`, `.gif`, `.ico`, `.svg`, `.woff`, `.woff2`, `.ttf`, `.eot`
- 支持批量添加（行分隔）
- 应用于 Manager 搜索和 History 导入

### History 导入
- `从History导入API` 按钮，异步 SwingWorker 执行
- 应用域名过滤（Scope/自定义列表）
- 应用排除扩展名过滤
- 按 dedup key 去重（已存在则跳过）
- 新标记默认标记类型为"未测试"
- 支持 Full/Light 存储模式
- 状态栏实时显示导入进度

### Note 合并
- `MarkManager.mergeAnnotationNote()`：将 API Mark 的 Note 放在第一行
- 其他插件的 Note 内容保留在第一行之后（`\n` 之后的部分）
- 应用于右键标记、标记对话框、ProxyHandler 自动标记

### 存储模式
- Full 模式：保存完整请求/响应数据包
- Light 模式：请求体参数值清空（保留 key 和结构），响应截断至 2000 字节
- 动态切换，模式说明栏随选择变更
- `MarkManager.sanitizeRequestBody()` 支持 FORM/JSON/Multipart 三种格式的清洗

### 路径参数API规则
- 完整的 CRUD：添加、编辑（Pattern + 启用/禁用）、删除
- 支持通配符：`{id}`、`{uuid}`、`{int}`、自定义 `{param}`、`*`
- 配置改变后自动重新应用到所有已有标记（`reapplyRules()`）
- 规则启用/禁用开关
- `CanonicalKeyGenerator` 根据规则将 URL 路径参数化

### 路径结构匹配（Structural Key）
- `MarkManager.generateStructuralKey()`：自动识别路径中的数字、UUID、hex token
- 用于标记后自动同步 History 时的路径匹配
- `/api/user/123` 和 `/api/user/456` 结构相同 -> 匹配

### History 批量同步标记
- **手动触发**：工具栏"同步标记到History"按钮
- **自动触发**：在 History/Repeater 中右键标记后立即执行
- 预建 dedupKey 索引，O(1) 匹配
- SwingWorker 后台执行，每 500 条 yield 一次
- 状态栏实时显示进度
- 大于 2000 条时弹出确认对话框
- 幂等操作，已标注的请求可重复执行但不影响结果

### 配置对话框（ConfigDialog / ConfigPanel）
- 标签页：标记模板、路径参数API、域名过滤、排除扩展
- 标记模板：列表显示名称+颜色+排序，支持添加/删除
- 路径参数API：列表显示 Pattern + 启用状态，支持添加/编辑/删除
- 域名过滤：Scope 模式切换，自定义域名列表管理
- 排除扩展：文本区域，每行一个，恢复默认按钮

### 配置页面
- Burp Suite Settings 面板入口
- 显示存储目录信息

### 扩展卸载
- 保存当前会话快照
- 注销所有注册的 handler
- 关闭线程池
