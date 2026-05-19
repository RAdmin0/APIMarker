# Changelog

## [1.3.0] - 2026-05-16

### Added
- **通用文本匹配类型 (generic)**：新增 `generic` body 参数类型，用于原生 GraphQL、纯文本等非结构化内容的子串匹配。Key 和 Value（可选）均作为子串检测，不区分大小写。
- **预填后保存弹窗**：当对已有标记的请求重新编辑，且扩展配置（Header/URL 参数/Body 参数）被修改时，弹窗询问用户：
  - **更新已有标记**：移除旧标记，用新配置创建
  - **新增独立标记**：保留旧标记，创建新标记，两条规则共存
  - **取消**：不保存

### Changed
- **预填行为**：自定义标记对话框打开时，若当前请求已有标记，自动预填全部已有配置（标记类型、颜色、Note、存储模式、Header 规则、URL 参数规则、Body 参数规则、Body 类型）
- **保存逻辑**：
  - 仅修改类型/颜色/Note/存储（扩展配置不变）→ 直接更新已有标记，不新增
  - 修改了扩展配置 → 弹窗让用户选择更新或新增
  - 无预填 → 正常创建新标记
- **深拷贝修复**：`KeyValueTablePanel.setItems()` 改为深拷贝，避免表格编辑时意外修改原始 Mark 数据

### Fixed
- **共享引用 BUG**：修复了表格编辑 MarkKeyValue 时通过共享引用连带修改旧标记数据的问题
- **预填查找 BUG**：修复了 `prefillFromExistingMark()` 因 dedupKey 索引差异和值校验失败而无法找到已有标记的问题
- **去重索引残留**：修复了更新标记时旧 dedupKey 残留在索引中的问题

## [1.2.0] - 2026-05-15

### Added
- **扩展配置列**：Manager 表格新增"Header标记"、"URL参数标记"、"Body参数标记"、"扩展"四列
- **Alias 别名列**：Body 参数支持别名显示，表达式模式下显示别名而非表达式原文
- **列选择器**：Manager 表格右上角"列"按钮，可切换列显隐
- **双击编辑扩展配置**：双击标记行打开 ExtendedConfigDialog，支持编辑 Header/URL 参数/Body 参数
- **自动预填**：自定义标记对话框自动带入已有标记的信息
- **Body 参数类型重新设计**：`auto`/`urlencode`/`json`/`xml`/`from-data` 五种类型
- **Content-Type 自动检测**：根据请求 Content-Type 自动选择 body 类型
- **语法帮助**：JSON Path / XPath 语法帮助弹窗
- **空行过滤**：扩展配置表格自动过滤空白 Key 行

### Changed
- 去重键格式扩展为 `|h:key=value|uq:key=value|b[type]:key=value`
- JSON Path 支持根数组语法 `$[0].events[0].event`
- XPath 元素节点序列化为 XML 片段（匹配在线 XPath 测试器行为）
- `Mark.setBodyParamType()` 兼容旧值 `form`→`urlencode`、`multipart`→`from-data`

### Fixed
- XPath 元素节点返回连接的文本值问题
- ExtendedConfigDialog 布局重叠问题
- 列按钮不可见问题

## [1.1.0] - 2026-05-10

### Added
- 路径参数规则管理（添加、编辑、启用/禁用）
- 路径参数 `*` 通配符支持
- History 批量同步标记功能
- Proxy 自动标记
- 域名过滤配置（Burp Scope / 自定义域名）
- 排除扩展名配置
- 会话管理（新建/加载/保存/导入/导出 CSV）
- 导出 CSV 含 BOM（Excel 兼容）

### Changed
- 去重键从 `method|canonicalKey` 扩展为 `scheme|domain|method|canonicalKey`
- 标记列表改为 Logger 风格筛选栏（域名/URL/排除扩展/类型/颜色）

### Fixed
- 多选标记时注解冲突问题
- Light 模式下请求体清洗边界情况

## [1.0.0] - 2026-05-01

### Added
- 初始版本
- 右键标记请求（Proxy History、Repeater）
- 标记模板（已测试/未测试/存在漏洞/需复查）
- 复合去重键去重
- 标记列表主界面（Suite Tab）
- Full/Light 存储模式
- 从 History 导入 API
- 路径参数化（数字/UUID 自动识别）
- GZIP JSON 持久化
