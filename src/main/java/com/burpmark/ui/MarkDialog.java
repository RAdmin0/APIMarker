package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.HttpRequestResponse;
import com.burpmark.core.MarkManager;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkKeyValue;
import com.burpmark.model.MarkStorageType;
import com.burpmark.model.MarkTemplate;

import javax.swing.*;
import java.awt.*;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MarkDialog extends JDialog {
    private final MontoyaApi api;
    private final MarkManager markManager;
    private final List<HttpRequestResponse> selectedItems;
    private final Runnable onCloseCallback;

    private static MarkDialog currentInstance;

    /**
     * Shows the mark dialog, or brings the existing one to front if already open.
     */
    public static void showOrCreate(Window parent, MontoyaApi api, MarkManager markManager,
                                     List<HttpRequestResponse> selectedItems, Runnable onCloseCallback) {
        showOrCreate(parent, api, markManager, selectedItems, onCloseCallback, null);
    }

    /**
     * Shows the mark dialog, or brings the existing one to front if already open.
     */
    public static void showOrCreate(Window parent, MontoyaApi api, MarkManager markManager,
                                     List<HttpRequestResponse> selectedItems, Runnable onCloseCallback,
                                     MarkTemplate template) {
        if (currentInstance != null && currentInstance.isVisible()) {
            currentInstance.toFront();
            currentInstance.requestFocus();
            return;
        }
        MarkDialog dialog = new MarkDialog(parent, api, markManager, selectedItems, onCloseCallback, template);
        currentInstance = dialog;
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (currentInstance == dialog) {
                    currentInstance = null;
                }
            }
        });
        dialog.setVisible(true);
    }

    private JTextField urlField;
    private JComboBox<String> typeCombo;
    private JComboBox<String> colorCombo;
    private JTextArea noteArea;
    private JCheckBox addRuleCheckbox;
    private JCheckBox saveDataCheckbox;
    private KeyValueTablePanel headerPanel;
    private KeyValueTablePanel urlParamPanel;
    private KeyValueTablePanel bodyParamPanel;
    private JComboBox<String> bodyParamTypeCombo;
    private boolean confirmed = false;

    // Group entry: unique combination of header/param values from selected requests
    private static class GroupEntry {
        Map<String, String> headerValues = new java.util.LinkedHashMap<>();
        Map<String, String> urlParamValues = new java.util.LinkedHashMap<>();
        Map<String, String> bodyParamValues = new java.util.LinkedHashMap<>();
        int matchCount;
    }

    // Prefill tracking: referenced when deciding to update vs create new
    private Mark existingMark;
    private final List<MarkKeyValue> originalHeaders = new ArrayList<>();
    private final List<MarkKeyValue> originalUrlParams = new ArrayList<>();
    private final List<MarkKeyValue> originalBodyParams = new ArrayList<>();
    private String originalBodyType;

    private static final String[] COLORS = {"", "red", "blue", "green", "orange", "yellow", "gray", "pink", "cyan"};

    public MarkDialog(Window parent, MontoyaApi api, MarkManager markManager,
                      List<HttpRequestResponse> selectedItems, Runnable onCloseCallback) {
        this(parent, api, markManager, selectedItems, onCloseCallback, null);
    }

    public MarkDialog(Window parent, MontoyaApi api, MarkManager markManager,
                      List<HttpRequestResponse> selectedItems, Runnable onCloseCallback,
                      MarkTemplate template) {
        super(parent, "标记请求", ModalityType.MODELESS);
        this.api = api;
        this.markManager = markManager;
        this.selectedItems = selectedItems;
        this.onCloseCallback = onCloseCallback;
        initComponents();
        if (template != null) {
            prefillFromTemplate(template);
        }
        // If request already has a mark, pre-fill dialog with existing data
        prefillFromExistingMark();
        pack();
        setLocationRelativeTo(parent);
        setMinimumSize(new Dimension(550, 560));
    }

    private void initComponents() {
        setLayout(new BorderLayout(8, 8));

        // === Basic info panel ===
        JPanel basicPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 8, 4, 8);
        gbc.weightx = 1;

        HttpRequestResponse first = selectedItems.get(0);
        String url = first.request().url();
        String method = first.request().method();

        // URL
        gbc.gridy = 0; gbc.gridx = 0; gbc.weightx = 0;
        basicPanel.add(new JLabel("URL:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        urlField = new JTextField(extractPath(url));
        urlField.setToolTipText("编辑路径以配置路径参数API规则，例如将 /api/user/123 改为 /api/user/{id}");
        basicPanel.add(urlField, gbc);

        // Method
        gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0;
        basicPanel.add(new JLabel("Method:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        JTextField methodField = new JTextField(method);
        methodField.setEditable(false);
        basicPanel.add(methodField, gbc);

        // Mark Type
        gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0;
        basicPanel.add(new JLabel("标记类型:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        typeCombo = new JComboBox<>();
        for (MarkTemplate t : markManager.getTemplates()) {
            typeCombo.addItem(t.getName());
        }
        typeCombo.setEditable(true);
        typeCombo.addActionListener(e -> {
            String selected = (String) typeCombo.getSelectedItem();
            if (selected != null) {
                for (MarkTemplate t : markManager.getTemplates()) {
                    if (t.getName().equals(selected)) {
                        colorCombo.setSelectedItem(t.getHighlightColor());
                        noteArea.setText(t.getDefaultNote());
                        break;
                    }
                }
            }
        });
        basicPanel.add(typeCombo, gbc);

        // Highlight Color
        gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0;
        basicPanel.add(new JLabel("高亮颜色:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        colorCombo = new JComboBox<>(COLORS);
        colorCombo.setRenderer(new ColorListRenderer());
        basicPanel.add(colorCombo, gbc);

        // Note
        gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0;
        gbc.anchor = GridBagConstraints.NORTH;
        basicPanel.add(new JLabel("Note:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.weighty = 0.3;
        noteArea = new JTextArea(3, 40);
        noteArea.setLineWrap(true);
        noteArea.setWrapStyleWord(true);
        JScrollPane noteScroll = new JScrollPane(noteArea);
        basicPanel.add(noteScroll, gbc);

        // Add as path param rule checkbox
        gbc.gridy++; gbc.gridx = 0; gbc.weightx = 0;
        gbc.weighty = 0; gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridwidth = 2;
        addRuleCheckbox = new JCheckBox("添加为路径参数API");
        addRuleCheckbox.setSelected(true);
        addRuleCheckbox.setToolTipText("将当前路径模式添加到路径参数API规则列表，后续类似请求自动标记");
        basicPanel.add(addRuleCheckbox, gbc);

        // Save data checkbox
        gbc.gridy++; gbc.gridwidth = 2;
        saveDataCheckbox = new JCheckBox("保存请求/响应数据");
        saveDataCheckbox.setSelected(markManager.getDefaultStorageType() == com.burpmark.model.MarkStorageType.FULL);
        saveDataCheckbox.setToolTipText("取消勾选则仅记录 URL 和方法，不保存数据包内容");
        basicPanel.add(saveDataCheckbox, gbc);

        // Multi-select info
        if (selectedItems.size() > 1) {
            gbc.gridy++;
            JLabel multiLabel = new JLabel("已选中 " + selectedItems.size() + " 个请求，将应用相同标记");
            multiLabel.setForeground(Color.DARK_GRAY);
            basicPanel.add(multiLabel, gbc);
        }

        // === Check if all selected requests share the same API path ===
        boolean sameApiPath = selectedItems.size() <= 1;
        if (!sameApiPath) {
            String firstPath = extractPath(selectedItems.get(0).request().url());
            sameApiPath = true;
            for (int i = 1; i < selectedItems.size(); i++) {
                if (!firstPath.equals(extractPath(selectedItems.get(i).request().url()))) {
                    sameApiPath = false;
                    break;
                }
            }
        }

        // === Dedup Configuration Tabbed Pane ===
        JTabbedPane dedupTabs = new JTabbedPane();
        headerPanel = new KeyValueTablePanel("请求头", "header", selectedItems);
        urlParamPanel = new KeyValueTablePanel("URL参数", "urlParam", selectedItems);
        bodyParamPanel = new KeyValueTablePanel("请求体参数", "bodyParam", selectedItems);

        if (!sameApiPath && selectedItems.size() > 1) {
            // Different APIs — disable parameter marking and show warning
            headerPanel.setMarkingEnabled(false);
            urlParamPanel.setMarkingEnabled(false);
            bodyParamPanel.setMarkingEnabled(false);
        } else {
            // Single API — hook up multi-request auto-fill
            headerPanel.setCustomAutoFillAction(() -> {
                if (selectedItems.size() <= 1) headerPanel.autoFillFromRequests();
                else handleMultiAutoFill();
            });
            urlParamPanel.setCustomAutoFillAction(() -> {
                if (selectedItems.size() <= 1) urlParamPanel.autoFillFromRequests();
                else handleMultiAutoFill();
            });
            bodyParamPanel.setCustomAutoFillAction(() -> {
                if (selectedItems.size() <= 1) bodyParamPanel.autoFillFromRequests();
                else handleMultiAutoFill();
            });
        }

        // Body param type selector
        JPanel bodyParamContainer = new JPanel(new BorderLayout(4, 2));
        JPanel bodyParamTypePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        bodyParamTypePanel.add(new JLabel("解析类型:"));
        bodyParamTypeCombo = new JComboBox<>(new String[]{"auto", "urlencode", "json", "xml", "from-data", "generic"});
        bodyParamTypeCombo.setToolTipText("auto 表示根据 Content-Type 自动识别");
        bodyParamTypeCombo.addActionListener(e -> {
            String type = (String) bodyParamTypeCombo.getSelectedItem();
            bodyParamPanel.setBodyParamType(type != null ? type : "auto");
        });
        bodyParamTypePanel.add(bodyParamTypeCombo);
        if (!sameApiPath && selectedItems.size() > 1) {
            bodyParamTypeCombo.setEnabled(false);
        }

        // Help button showing syntax guidance for json/xml
        JButton bodyHelpBtn = new JButton("?");
        bodyHelpBtn.setMargin(new Insets(0, 5, 0, 5));
        bodyHelpBtn.setToolTipText("查看语法帮助");
        bodyHelpBtn.addActionListener(e -> showBodyParamHelp());
        bodyParamTypePanel.add(bodyHelpBtn);

        JLabel ctLabel = new JLabel();
        ctLabel.setForeground(Color.GRAY);
        ctLabel.setFont(ctLabel.getFont().deriveFont(ctLabel.getFont().getSize() - 1f));
        try {
            byte[] rawBytes = selectedItems.get(0).request().toByteArray().getBytes();
            String raw = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
            int hEnd = raw.indexOf("\r\n\r\n");
            if (hEnd > 0) {
                String detectedContentType = null;
                for (String line : raw.substring(0, hEnd).split("\r\n")) {
                    if (line.toLowerCase().startsWith("content-type:")) {
                        String ct = line.substring("content-type:".length()).trim();
                        ctLabel.setText("检测: " + ct);
                        detectedContentType = ct;
                        break;
                    }
                }
                // Auto-select type based on Content-Type
                if (detectedContentType != null) {
                    String suggested = suggestBodyType(detectedContentType);
                    if (suggested != null) {
                        bodyParamTypeCombo.setSelectedItem(suggested);
                    }
                }
            }
        } catch (Exception ignored) {}
        bodyParamTypePanel.add(ctLabel);
        bodyParamContainer.add(bodyParamTypePanel, BorderLayout.NORTH);
        bodyParamContainer.add(bodyParamPanel, BorderLayout.CENTER);

        dedupTabs.addTab("请求头", headerPanel);
        dedupTabs.addTab("URL参数", urlParamPanel);
        dedupTabs.addTab("请求体参数", bodyParamContainer);
        dedupTabs.setPreferredSize(new Dimension(450, 260));

        // === Center panel ===
        JPanel centerPanel = new JPanel(new BorderLayout(4, 4));
        centerPanel.add(basicPanel, BorderLayout.NORTH);

        // If different APIs, wrap tabs with a warning banner
        if (!sameApiPath && selectedItems.size() > 1) {
            JPanel warnPanel = new JPanel(new BorderLayout());
            JLabel warnLabel = new JLabel("选中的请求路径不同，已禁用参数标记功能");
            warnLabel.setForeground(Color.RED.darker());
            warnLabel.setFont(warnLabel.getFont().deriveFont(Font.BOLD));
            warnLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 2, 8));
            warnPanel.add(warnLabel, BorderLayout.NORTH);
            warnPanel.add(dedupTabs, BorderLayout.CENTER);
            centerPanel.add(warnPanel, BorderLayout.CENTER);
        } else {
            centerPanel.add(dedupTabs, BorderLayout.CENTER);
        }

        add(centerPanel, BorderLayout.CENTER);

        // === Button panel ===
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 2));
        JButton okButton = new JButton("确定");
        JButton cancelButton = new JButton("取消");
        okButton.addActionListener(e -> onConfirm());
        cancelButton.addActionListener(e -> dispose());
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        add(buttonPanel, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(okButton);

        // Pre-fill from the initially selected type
        SwingUtilities.invokeLater(() -> {
            String selected = (String) typeCombo.getSelectedItem();
            if (selected != null) {
                for (MarkTemplate t : markManager.getTemplates()) {
                    if (t.getName().equals(selected)) {
                        colorCombo.setSelectedItem(t.getHighlightColor());
                        noteArea.setText(t.getDefaultNote());
                        break;
                    }
                }
            }
        });
    }

    private String extractPath(String url) {
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            return (path != null && !path.isEmpty()) ? path : "/";
        } catch (Exception e) {
            return url;
        }
    }

    private void prefillFromTemplate(MarkTemplate template) {
        typeCombo.setSelectedItem(template.getName());
        colorCombo.setSelectedItem(template.getHighlightColor());
        noteArea.setText(template.getDefaultNote());
    }

    /**
     * If the first selected request already has an existing mark, pre-fill the dialog
     * with its saved configuration (type, color, note, dedup config, body type).
     */
    private void prefillFromExistingMark() {
        HttpRequestResponse first = selectedItems.get(0);
        if (first == null || first.request() == null) return;

        String url = first.request().url();
        String method = first.request().method();
        String canonicalKey = markManager.getKeyGenerator().generate(url);

        // Find existing mark by base key only (ignoring extra dedup suffix and value matching).
        // getMarkByKey() fails for marks with extra config (stored under full key in index),
        // and findMatchingMark() validates values which won't match during re-edit.
        Mark existing = markManager.findMarkByBaseKey(url, method, canonicalKey);
        if (existing == null) return;

        // Pre-fill basic fields
        typeCombo.setSelectedItem(existing.getMarkType());
        colorCombo.setSelectedItem(existing.getHighlightColor());
        noteArea.setText(existing.getNote() != null ? existing.getNote() : "");
        saveDataCheckbox.setSelected(existing.getStorageType() == MarkStorageType.FULL);

        // Pre-fill dedup configuration if present
        List<MarkKeyValue> headers = existing.getDedupHeaders();
        if (!headers.isEmpty()) {
            headerPanel.setItems(headers);
        }
        List<MarkKeyValue> urlParams = existing.getDedupUrlParams();
        if (!urlParams.isEmpty()) {
            urlParamPanel.setItems(urlParams);
        }
        List<MarkKeyValue> bodyParams = existing.getDedupBodyParams();
        if (!bodyParams.isEmpty()) {
            bodyParamPanel.setItems(bodyParams);
        }

        // Pre-fill body param type
        bodyParamTypeCombo.setSelectedItem(existing.getBodyParamType());

        // Snapshot original config for change detection in onConfirm()
        // Must copy() each MarkKeyValue since the table model mutates the same objects in-place.
        existingMark = existing;
        originalHeaders.clear();
        for (MarkKeyValue kv : headerPanel.getItems()) originalHeaders.add(kv.copy());
        originalUrlParams.clear();
        for (MarkKeyValue kv : urlParamPanel.getItems()) originalUrlParams.add(kv.copy());
        originalBodyParams.clear();
        for (MarkKeyValue kv : bodyParamPanel.getItems()) originalBodyParams.add(kv.copy());
        originalBodyType = existing.getBodyParamType();
    }

    /**
     * Returns true if the user has modified any extended config (headers, URL params,
     * body params, or body type) compared to the original pre-filled values.
     */
    private boolean isExtendedConfigChanged() {
        if (!originalBodyType.equals(bodyParamTypeCombo.getSelectedItem())) return true;
        if (!originalHeaders.equals(headerPanel.getItems())) return true;
        if (!originalUrlParams.equals(urlParamPanel.getItems())) return true;
        return !originalBodyParams.equals(bodyParamPanel.getItems());
    }

    /**
     * Updates the existing mark's meta fields (type/color/note/storage) in-place,
     * without touching extended config. Also updates Burp annotations.
     */
    private void updateExistingMark(String markType, String color, String note, boolean saveData) {
        HttpRequestResponse reqResp = selectedItems.get(0);
        markManager.updateMark(existingMark.getId(), markType, color, note);

        // Handle storage type change (upgrade full ↔ downgrade light)
        MarkStorageType newStorage = saveData ? MarkStorageType.FULL : MarkStorageType.LIGHT;
        if (existingMark.getStorageType() != newStorage) {
            if (saveData) {
                byte[] rawBytes = reqResp.request().toByteArray().getBytes();
                byte[] respBytes = reqResp.response() != null ? reqResp.response().toByteArray().getBytes() : null;
                existingMark.upgradeToFull(rawBytes, respBytes);
            } else {
                existingMark.downgradeToLight();
            }
        }

        // Update Burp annotations
        try {
            if (color != null && !color.isEmpty()) {
                reqResp.annotations().setHighlightColor(
                        burp.api.montoya.core.HighlightColor.highlightColor(color));
            }
            if (note != null && !note.isEmpty()) {
                String merged = MarkManager.mergeAnnotationNote(note, reqResp.annotations().notes());
                reqResp.annotations().setNotes(merged);
            }
        } catch (Exception ignored) {}

        api.logging().logToOutput("[MarkDialog] Updated existing mark: " + existingMark.getUrl() + " -> " + markType);
    }

    /**
     * Maps Content-Type to the suggested body parameter type.
     */
    private static String suggestBodyType(String contentType) {
        if (contentType == null) return null;
        String ct = contentType.toLowerCase();
        if (ct.contains("application/x-www-form-urlencoded")) return "urlencode";
        if (ct.contains("application/json")) return "json";
        if (ct.contains("application/xml") || ct.contains("text/xml")) return "xml";
        if (ct.contains("multipart/form-data")) return "from-data";
        return null; // stay at auto
    }

    /**
     * Shows a help dialog with syntax examples for the current body param type.
     */
    private void showBodyParamHelp() {
        String type = (String) bodyParamTypeCombo.getSelectedItem();
        if (type == null) type = "auto";

        String title;
        String message;

        switch (type) {
            case "json":
                title = "JSON Path 语法帮助";
                message = "常见 JSON Path 语法：\n\n"
                    + "$.field                → 获取 field 字段\n"
                    + "$.user.name            → 获取嵌套字段\n"
                    + "$[0]                   → 根节点是数组时，取第一个元素\n"
                    + "$[0].events[0].event   → 根数组中的嵌套数组取值\n"
                    + "$.items[0].id          → 数组索引访问\n"
                    + "$.items[*].id          → 通配符，所有元素的 id\n"
                    + "$.items.*.id           → 同上（点号通配符）\n"
                    + "$.data.events[*].event → 嵌套数组通配\n\n"
                    + "提示：$ 前缀可省略，如 user.name 即可";
                break;
            case "xml":
                title = "XPath 语法帮助";
                message = "常见 XPath 语法：\n\n"
                    + "/root/element            → 绝对路径\n"
                    + "//element                → 任意位置查找\n"
                    + "/root/element/@attr      → 获取属性值\n"
                    + "/root/element[1]         → 按索引（从1开始）\n"
                    + "/root/element[@id='x']   → 按条件筛选\n"
                    + "//item[price>10]         → 条件比较\n"
                    + "//T/text()               → 获取文本值（不返回XML标签）\n\n"
                    + "说明：选中元素返回 XML 片段，加 /text() 只获取文本值。";
                break;
            case "generic":
                title = "通用文本匹配";
                message = "Body 包含 Key 即匹配，适合原生 GraphQL、纯文本等非结构化内容。\n\n"
                    + "Key   = \"query getUser\" → 请求体包含 query getUser 即匹配\n"
                    + "Value = \"admin\"         → 可选额外关键字，同时包含才匹配\n\n"
                    + "注意：所有关键字都作为子串检测，不区分大小写。";
                break;
            default:
                title = "提示";
                message = "当前模式为 " + type + "，系统可自动提取参数，无需手动编写表达式。";
        }

        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Multi-request auto-fill: groups requests by unique key=value combinations,
     * shows a preview dialog, then fills panel values comma-separated from selected groups.
     */
    private void handleMultiAutoFill() {
        if (selectedItems.size() <= 1) return; // single request handled by panel's default

        List<MarkKeyValue> headers = headerPanel.getItems();
        List<MarkKeyValue> urlParams = urlParamPanel.getItems();
        List<MarkKeyValue> bodyParams = bodyParamPanel.getItems();

        boolean hasAnyKey = headers.stream().anyMatch(kv -> !kv.getKey().isEmpty())
                || urlParams.stream().anyMatch(kv -> !kv.getKey().isEmpty())
                || bodyParams.stream().anyMatch(kv -> !kv.getKey().isEmpty());
        if (!hasAnyKey) {
            JOptionPane.showMessageDialog(this,
                    "请先在请求头/URL参数/请求体参数标签页中添加参数 Key。",
                    "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        // Extract values and group by unique combinations
        Map<String, GroupEntry> groupMap = new java.util.LinkedHashMap<>();
        for (HttpRequestResponse item : selectedItems) {
            if (item.request() == null) continue;

            StringBuilder sb = new StringBuilder();
            GroupEntry ge = new GroupEntry();

            for (MarkKeyValue kv : headers) {
                if (kv.getKey().isEmpty()) continue;
                String v = extractParamValue(item, "header", kv.getKey());
                ge.headerValues.put(kv.getKey(), v != null ? v : "");
                sb.append("|h:").append(kv.getKey()).append('=').append(v);
            }
            for (MarkKeyValue kv : urlParams) {
                if (kv.getKey().isEmpty()) continue;
                String v = extractParamValue(item, "urlParam", kv.getKey());
                ge.urlParamValues.put(kv.getKey(), v != null ? v : "");
                sb.append("|u:").append(kv.getKey()).append('=').append(v);
            }
            for (MarkKeyValue kv : bodyParams) {
                if (kv.getKey().isEmpty()) continue;
                String v = extractParamValue(item, "bodyParam", kv.getKey());
                ge.bodyParamValues.put(kv.getKey(), v != null ? v : "");
                sb.append("|b:").append(kv.getKey()).append('=').append(v);
            }

            String groupKey = sb.toString();
            GroupEntry existing = groupMap.get(groupKey);
            if (existing == null) {
                ge.matchCount = 1;
                groupMap.put(groupKey, ge);
            } else {
                existing.matchCount++;
            }
        }

        if (groupMap.isEmpty()) {
            JOptionPane.showMessageDialog(this, "未提取到任何分组。",
                    "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        List<GroupEntry> groups = new ArrayList<>(groupMap.values());

        // Build preview table: [分组号, 参数摘要, 匹配数, 选择]
        String[] colNames = {"分组", "参数", "匹配请求数", "选择"};
        Object[][] data = new Object[groups.size()][4];
        for (int i = 0; i < groups.size(); i++) {
            GroupEntry g = groups.get(i);
            data[i][0] = i + 1;
            data[i][1] = formatGroupParams(g);
            data[i][2] = g.matchCount;
            data[i][3] = true; // default selected
        }

        JTable previewTable = new JTable(data, colNames) {
            @Override
            public Class<?> getColumnClass(int col) {
                return col == 3 ? Boolean.class : (col == 0 ? Integer.class : String.class);
            }
        };
        previewTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        previewTable.getColumnModel().getColumn(1).setPreferredWidth(350);
        previewTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        previewTable.getColumnModel().getColumn(3).setPreferredWidth(50);
        previewTable.setRowHeight(Math.max(previewTable.getRowHeight(), 22));
        JScrollPane tableScroll = new JScrollPane(previewTable);
        tableScroll.setPreferredSize(new Dimension(550, Math.min(groups.size() * 24 + 30, 300)));

        JPanel previewPanel = new JPanel(new BorderLayout(4, 8));
        previewPanel.add(new JLabel("选择需要提取的分组（将填充逗号分隔的值到列表中）："), BorderLayout.NORTH);
        previewPanel.add(tableScroll, BorderLayout.CENTER);

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        JButton allBtn = new JButton("全选");
        JButton noneBtn = new JButton("全不选");
        allBtn.addActionListener(e -> {
            for (int r = 0; r < previewTable.getRowCount(); r++)
                previewTable.setValueAt(true, r, 3);
        });
        noneBtn.addActionListener(e -> {
            for (int r = 0; r < previewTable.getRowCount(); r++)
                previewTable.setValueAt(false, r, 3);
        });
        btnRow.add(allBtn);
        btnRow.add(noneBtn);
        previewPanel.add(btnRow, BorderLayout.SOUTH);

        int choice = JOptionPane.showConfirmDialog(this, previewPanel,
                "自动填充分组 - " + groups.size() + " 个分组",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        // Collect values from selected groups per key
        java.util.Map<String, java.util.Set<String>> headerVals = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.Set<String>> urlParamVals = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.Set<String>> bodyParamVals = new java.util.LinkedHashMap<>();

        for (int i = 0; i < groups.size(); i++) {
            if (!Boolean.TRUE.equals(previewTable.getValueAt(i, 3))) continue;
            GroupEntry g = groups.get(i);
            for (Map.Entry<String, String> e : g.headerValues.entrySet())
                headerVals.computeIfAbsent(e.getKey(), k -> new java.util.LinkedHashSet<>()).add(e.getValue());
            for (Map.Entry<String, String> e : g.urlParamValues.entrySet())
                urlParamVals.computeIfAbsent(e.getKey(), k -> new java.util.LinkedHashSet<>()).add(e.getValue());
            for (Map.Entry<String, String> e : g.bodyParamValues.entrySet())
                bodyParamVals.computeIfAbsent(e.getKey(), k -> new java.util.LinkedHashSet<>()).add(e.getValue());
        }

        // Fill comma-separated values into panels
        for (MarkKeyValue kv : headers) {
            java.util.Set<String> vals = headerVals.get(kv.getKey());
            if (vals != null) kv.setValue(String.join(", ", vals));
        }
        for (MarkKeyValue kv : urlParams) {
            java.util.Set<String> vals = urlParamVals.get(kv.getKey());
            if (vals != null) kv.setValue(String.join(", ", vals));
        }
        for (MarkKeyValue kv : bodyParams) {
            java.util.Set<String> vals = bodyParamVals.get(kv.getKey());
            if (vals != null) kv.setValue(String.join(", ", vals));
        }
        headerPanel.setItems(headers);
        urlParamPanel.setItems(urlParams);
        bodyParamPanel.setItems(bodyParams);
    }

    private String extractParamValue(HttpRequestResponse item, String configType, String key) {
        try {
            byte[] rawBytes = item.request().toByteArray().getBytes();
            String url = item.request().url();
            switch (configType) {
                case "header":   return com.burpmark.core.MarkManager.parseRequestHeaders(rawBytes).get(key);
                case "urlParam": return com.burpmark.core.MarkManager.parseUrlParams(url).get(key);
                case "bodyParam": return com.burpmark.core.MarkManager.resolveBodyParam(rawBytes, key, "auto");
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String formatGroupParams(GroupEntry g) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> e : g.headerValues.entrySet())
            parts.add(e.getKey() + "=" + e.getValue());
        for (Map.Entry<String, String> e : g.urlParamValues.entrySet())
            parts.add(e.getKey() + "=" + e.getValue());
        for (Map.Entry<String, String> e : g.bodyParamValues.entrySet())
            parts.add(e.getKey() + "=" + e.getValue());
        return String.join(", ", parts);
    }

    private static MarkKeyValue findKv(List<MarkKeyValue> list, String key) {
        for (MarkKeyValue kv : list) {
            if (kv.getKey().equals(key)) return kv;
        }
        return null;
    }

    private void onConfirm() {
        try {
            String pathPattern = urlField.getText().trim();

            // Add path param rule if checkbox is checked
            if (addRuleCheckbox.isSelected()) {
                String actualPath = extractPath(selectedItems.get(0).request().url());
                if (!pathPattern.equals(actualPath)) {
                    markManager.addPathParamRule(pathPattern);
                    api.logging().logToOutput("Added path param rule: " + pathPattern);
                }
            }

            // Apply mark to all selected items
            String markType = (String) typeCombo.getSelectedItem();
            String color = (String) colorCombo.getSelectedItem();
            String note = noteArea.getText().trim();
            boolean saveData = saveDataCheckbox.isSelected();

            // Collect dedup config
            List<MarkKeyValue> dedupHeaders = headerPanel.getItems();
            List<MarkKeyValue> dedupUrlParams = urlParamPanel.getItems();
            List<MarkKeyValue> dedupBodyParams = bodyParamPanel.getItems();

            // === Decision: update existing mark or create new ===
            if (existingMark != null && selectedItems.size() == 1) {
                boolean configChanged = isExtendedConfigChanged();
                if (!configChanged) {
                    // Only meta fields changed (type/color/note/storage), update in place
                    updateExistingMark(markType, color, note, saveData);
                    confirmed = true;
                    return;
                }

                // Extended config changed — ask user
                Object[] opts = {"更新已有标记", "新增独立标记", "取消"};
                int choice = JOptionPane.showOptionDialog(this,
                    "扩展配置已修改，要如何处理？\n\n更新：修改当前标记的规则，覆盖原有配置\n新增：保留原有标记，创建新的独立标记",
                    "标记配置变更",
                    JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE,
                    null, opts, opts[0]);

                if (choice == 0) {
                    // Update: remove old mark, recreate below with new config
                    markManager.removeMark(existingMark.getId());
                } else if (choice != 1) {
                    // Cancel or closed: abort save
                    return;
                }
                // choice == 1 (New): keep old mark, create new alongside
            }

            // === Group-split mode (multi-request + dedup keys): auto-split by actual values ===
            boolean hasDedupKeys = dedupHeaders.stream().anyMatch(kv -> !kv.getKey().isEmpty())
                    || dedupUrlParams.stream().anyMatch(kv -> !kv.getKey().isEmpty())
                    || dedupBodyParams.stream().anyMatch(kv -> !kv.getKey().isEmpty());

            if (selectedItems.size() > 1 && hasDedupKeys) {
                Map<String, GroupEntry> groupMap = new java.util.LinkedHashMap<>();
                for (HttpRequestResponse item : selectedItems) {
                    if (item.request() == null) continue;
                    StringBuilder sb = new StringBuilder();
                    GroupEntry ge = new GroupEntry();
                    for (MarkKeyValue kv : dedupHeaders) {
                        if (kv.getKey().isEmpty()) continue;
                        String v = extractParamValue(item, "header", kv.getKey());
                        ge.headerValues.put(kv.getKey(), v != null ? v : "");
                        sb.append("|h:").append(kv.getKey()).append('=').append(v);
                    }
                    for (MarkKeyValue kv : dedupUrlParams) {
                        if (kv.getKey().isEmpty()) continue;
                        String v = extractParamValue(item, "urlParam", kv.getKey());
                        ge.urlParamValues.put(kv.getKey(), v != null ? v : "");
                        sb.append("|u:").append(kv.getKey()).append('=').append(v);
                    }
                    for (MarkKeyValue kv : dedupBodyParams) {
                        if (kv.getKey().isEmpty()) continue;
                        String v = extractParamValue(item, "bodyParam", kv.getKey());
                        ge.bodyParamValues.put(kv.getKey(), v != null ? v : "");
                        sb.append("|b:").append(kv.getKey()).append('=').append(v);
                    }
                    String groupKey = sb.toString();
                    GroupEntry existing = groupMap.get(groupKey);
                    if (existing == null) {
                        ge.matchCount = 1;
                        groupMap.put(groupKey, ge);
                    } else {
                        existing.matchCount++;
                    }
                }

                HttpRequestResponse firstReq = selectedItems.get(0);
                String baseUrl = firstReq.request().url();
                String baseMethod = firstReq.request().method();
                String baseCanonicalKey = markManager.getKeyGenerator().generate(baseUrl);

                for (GroupEntry group : groupMap.values()) {
                    byte[] rawBytes = firstReq.request().toByteArray().getBytes();
                    int originalHash = java.util.Arrays.hashCode(rawBytes);
                    byte[] reqBytes = saveData ? rawBytes : MarkManager.sanitizeRequestBody(rawBytes);

                    Mark mark = new Mark(markType, color, note, baseMethod, baseUrl,
                            baseCanonicalKey, reqBytes, null, true);
                    mark.setRequestHash(originalHash);
                    mark.setStorageType(saveData ? MarkStorageType.FULL : MarkStorageType.LIGHT);

                    List<MarkKeyValue> hdrs = new ArrayList<>();
                    for (Map.Entry<String, String> e : group.headerValues.entrySet())
                        hdrs.add(new MarkKeyValue(e.getKey(), e.getValue()));
                    if (!hdrs.isEmpty()) mark.setDedupHeaders(hdrs);

                    List<MarkKeyValue> up = new ArrayList<>();
                    for (Map.Entry<String, String> e : group.urlParamValues.entrySet())
                        up.add(new MarkKeyValue(e.getKey(), e.getValue()));
                    if (!up.isEmpty()) mark.setDedupUrlParams(up);

                    List<MarkKeyValue> bp = new ArrayList<>();
                    for (Map.Entry<String, String> e : group.bodyParamValues.entrySet())
                        bp.add(new MarkKeyValue(e.getKey(), e.getValue()));
                    if (!bp.isEmpty()) mark.setDedupBodyParams(bp);

                    String bt = (String) bodyParamTypeCombo.getSelectedItem();
                    mark.setBodyParamType(bt != null ? bt : "auto");

                    markManager.addMark(mark, true);
                    api.logging().logToOutput("[MarkDialog] Group mark: " + baseUrl
                            + " [" + formatGroupParams(group) + "] -> " + markType);
                }
            } else {
                // === Normal mode: one mark per selected item ===
                for (HttpRequestResponse reqResp : selectedItems) {
                if (reqResp.request() == null) continue;

                String url = reqResp.request().url();
                String method = reqResp.request().method();
                byte[] rawBytes = reqResp.request().toByteArray().getBytes();
                int originalHash = java.util.Arrays.hashCode(rawBytes);
                byte[] reqBytes = saveData ? rawBytes : MarkManager.sanitizeRequestBody(rawBytes);
                byte[] respBytes;
                if (reqResp.response() != null) {
                    byte[] rawResp = reqResp.response().toByteArray().getBytes();
                    respBytes = saveData ? rawResp : MarkManager.truncateResponseBody(rawResp, 2000);
                } else {
                    respBytes = null;
                }

                String canonicalKey = markManager.getKeyGenerator().generate(url);
                Mark mark = new Mark(markType, color, note, method, url,
                        canonicalKey, reqBytes, respBytes, true);
                mark.setRequestHash(originalHash);
                mark.setStorageType(saveData ? MarkStorageType.FULL : MarkStorageType.LIGHT);

                // Apply dedup configuration
                if (!dedupHeaders.isEmpty()) {
                    mark.setDedupHeaders(new ArrayList<>(dedupHeaders));
                }
                if (!dedupUrlParams.isEmpty()) {
                    mark.setDedupUrlParams(new ArrayList<>(dedupUrlParams));
                }
                if (!dedupBodyParams.isEmpty()) {
                    mark.setDedupBodyParams(new ArrayList<>(dedupBodyParams));
                }
                String bodyType = (String) bodyParamTypeCombo.getSelectedItem();
                mark.setBodyParamType(bodyType != null ? bodyType : "auto");

                // Add with full dedup key (includes extra suffix from header/param config)
                markManager.addMark(mark, true);

                // Try to set annotation on the original request for visual feedback
                try {
                    if (color != null && !color.isEmpty()) {
                        reqResp.annotations().setHighlightColor(
                                burp.api.montoya.core.HighlightColor.highlightColor(color));
                    }
                    if (note != null && !note.isEmpty()) {
                        String merged = MarkManager.mergeAnnotationNote(note, reqResp.annotations().notes());
                        reqResp.annotations().setNotes(merged);
                    }
                } catch (Exception ignored) {
                }

                api.logging().logToOutput("[MarkDialog] Marked: " + url + " -> " + markType);
            }
            }

            confirmed = true;
        } catch (Exception e) {
            api.logging().logToError("[MarkDialog] Error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (onCloseCallback != null) {
                onCloseCallback.run();
            }
            dispose();
        }
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    /**
     * Renders color names with a colored icon in the combo box.
     */
    private static class ColorListRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);
            if (value instanceof String) {
                String colorName = (String) value;
                if (colorName.isEmpty()) {
                    label.setText("(无)");
                    label.setIcon(null);
                } else {
                    Color color = parseColor(colorName);
                    if (color != null) {
                        label.setIcon(new ColorIcon(color));
                    }
                }
            }
            return label;
        }
    }

    private static Color parseColor(String name) {
        return switch (name.toLowerCase()) {
            case "red" -> Color.RED;
            case "blue" -> Color.BLUE;
            case "green" -> Color.GREEN;
            case "orange" -> Color.ORANGE;
            case "yellow" -> Color.YELLOW;
            case "gray" -> Color.GRAY;
            case "pink" -> Color.PINK;
            case "cyan" -> Color.CYAN;
            default -> null;
        };
    }

    private static class ColorIcon implements Icon {
        private final Color color;
        private static final int SIZE = 12;

        ColorIcon(Color color) {
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(color);
            g.fillRect(x, y, SIZE, SIZE);
            g.setColor(Color.BLACK);
            g.drawRect(x, y, SIZE, SIZE);
        }

        @Override
        public int getIconWidth() { return SIZE; }

        @Override
        public int getIconHeight() { return SIZE; }
    }
}
