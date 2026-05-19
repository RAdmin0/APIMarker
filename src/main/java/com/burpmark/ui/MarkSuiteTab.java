package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.http.HttpService;
import burp.api.montoya.http.message.requests.HttpRequest;
import burp.api.montoya.http.message.responses.HttpResponse;
import burp.api.montoya.proxy.ProxyHttpRequestResponse;
import burp.api.montoya.ui.Theme;
import burp.api.montoya.ui.editor.HttpRequestEditor;
import burp.api.montoya.ui.editor.HttpResponseEditor;
import com.burpmark.core.MarkManager;
import com.burpmark.model.DomainFilter;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkStorageType;
import com.burpmark.storage.MarkStorageManager;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MarkSuiteTab extends JPanel {
    private final MontoyaApi api;
    private final MarkManager markManager;
    private final MarkStorageManager storageManager;
    private final MarkTableModel tableModel;
    private final JTable table;
    private final FilterBar filterBar;
    private final HttpRequestEditor requestEditor;
    private final HttpResponseEditor responseEditor;
    private final JLabel statusLabel;
    private final java.util.Set<Integer> hiddenColumns = new java.util.HashSet<>();
    private final JLabel sessionInfoLabel;
    private final JScrollPane tableScroll;
    private Map<Integer, HttpRequest> historyCache;
    private Map<Integer, HttpResponse> responseCache;

    public MarkSuiteTab(MontoyaApi api, MarkManager markManager, MarkStorageManager storageManager) {
        this.api = api;
        this.markManager = markManager;
        this.storageManager = storageManager;

        setLayout(new BorderLayout());
        api.userInterface().applyThemeToComponent(this);

        // Unified Burp theme
        BurpUITheme theme = new BurpUITheme(api);
        boolean isDark = api.userInterface().currentTheme() == Theme.DARK;
        Font displayFont = theme.displayFont();

        // Top panel: toolbar (buttons + config) on top, filter bar below
        JPanel topPanel = new JPanel(new BorderLayout());
        api.userInterface().applyThemeToComponent(topPanel);

        // Button toolbar — overrides preferredSize so parent allocates enough
        // height when FlowLayout wraps to multiple rows
        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2)) {
            @Override
            public Dimension getPreferredSize() {
                Dimension pref = super.getPreferredSize();
                Container parent = getParent();
                int availWidth = (parent != null) ? parent.getWidth() : pref.width;
                if (availWidth <= 0 || availWidth >= pref.width) return pref;

                int hgap = 4, vgap = 2;
                int inset = getInsets().left + getInsets().right;
                int maxWidth = availWidth - inset;
                int rowW = 0, rowH = 0, totalH = 0;
                for (int i = 0; i < getComponentCount(); i++) {
                    Component c = getComponent(i);
                    if (!c.isVisible()) continue;
                    Dimension ps = c.getPreferredSize();
                    if (i > 0 && rowW + ps.width + hgap > maxWidth) {
                        totalH += rowH + vgap;
                        rowW = 0; rowH = 0;
                    }
                    rowW += (i == 0 ? ps.width : ps.width + hgap);
                    rowH = Math.max(rowH, ps.height);
                }
                totalH += rowH;
                return new Dimension(availWidth, totalH + getInsets().top + getInsets().bottom);
            }
        };
        api.userInterface().applyThemeToComponent(buttonBar);

        JButton configBtn = new JButton("管理配置");
        configBtn.addActionListener(e -> showConfigDialog());
        buttonBar.add(configBtn);

        JButton importHistBtn = new JButton("从History导入API");
        importHistBtn.addActionListener(e -> importFromHistory());
        buttonBar.add(importHistBtn);

        // Session management buttons
        JButton newSessionBtn = new JButton("新建会话");
        newSessionBtn.setToolTipText("清空当前所有标记，开始新会话（如有数据会先询问是否保存）");
        newSessionBtn.addActionListener(e -> newSession());
        buttonBar.add(newSessionBtn);

        JButton saveSessionBtn = new JButton("保存会话");
        saveSessionBtn.setToolTipText("将当前会话命名保存到存储目录");
        saveSessionBtn.addActionListener(e -> saveSession());
        buttonBar.add(saveSessionBtn);

        JButton loadSessionBtn = new JButton("加载会话");
        loadSessionBtn.setToolTipText("从存储目录选择已保存的会话加载");
        loadSessionBtn.addActionListener(e -> showLoadSessionDialog());
        buttonBar.add(loadSessionBtn);

        JButton importFileBtn = new JButton("导入文件");
        importFileBtn.setToolTipText("从 JSON 或 JSON.GZ 文件导入标记");
        importFileBtn.addActionListener(e -> importSessionFile());
        buttonBar.add(importFileBtn);

        JButton exportBtn = new JButton("导出CSV");
        exportBtn.setToolTipText("根据当前搜索条件和排除扩展配置导出为 CSV");
        exportBtn.addActionListener(e -> exportCsv());
        buttonBar.add(exportBtn);

        JButton saveAsBtn = new JButton("另存为");
        saveAsBtn.setToolTipText("将当前会话另存为指定名称");
        saveAsBtn.addActionListener(e -> saveAsSession());
        buttonBar.add(saveAsBtn);

        JButton syncHistBtn = new JButton("同步标记到History");
        syncHistBtn.setToolTipText("基于 Manager 列表中的所有标记，对 History 中所有已有请求进行匹配标记");
        syncHistBtn.addActionListener(e -> applyMarksToHistory());
        buttonBar.add(syncHistBtn);

        // Storage mode selector
        buttonBar.add(new JLabel("  存储模式:"));

        JComboBox<String> storageModeCombo = new JComboBox<>(new String[]{"Full", "Light"});
        storageModeCombo.setSelectedIndex(markManager.getDefaultStorageType() == MarkStorageType.FULL ? 0 : 1);
        buttonBar.add(storageModeCombo);

        JLabel modeExplanation = new JLabel(getModeExplanation(markManager.getDefaultStorageType()));
        modeExplanation.setForeground(isDark ? new Color(0x888888) : Color.DARK_GRAY);
        modeExplanation.setFont(displayFont.deriveFont(Font.PLAIN, Math.max(displayFont.getSize() - 1, 10)));
        buttonBar.add(modeExplanation);

        // Info bar: session info + mode detail on left, status on right
        JPanel infoBar = new JPanel(new BorderLayout(4, 0));
        api.userInterface().applyThemeToComponent(infoBar);
        infoBar.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));

        sessionInfoLabel = new JLabel(getSessionInfoText());
        sessionInfoLabel.setForeground(isDark ? new Color(0x666666) : Color.GRAY);
        sessionInfoLabel.setFont(displayFont.deriveFont(Font.PLAIN, Math.max(displayFont.getSize() - 2, 10)));
        infoBar.add(sessionInfoLabel, BorderLayout.WEST);

        JLabel modeDetail = new JLabel(getModeDetail(markManager.getDefaultStorageType()));
        modeDetail.setForeground(isDark ? new Color(0x666666) : Color.GRAY);
        modeDetail.setFont(displayFont.deriveFont(Font.PLAIN, Math.max(displayFont.getSize() - 2, 10)));
        infoBar.add(modeDetail, BorderLayout.CENTER);

        statusLabel = new JLabel(" ");
        statusLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        statusLabel.setForeground(isDark ? new Color(0x888888) : Color.DARK_GRAY);
        infoBar.add(statusLabel, BorderLayout.EAST);

        storageModeCombo.addActionListener(e -> {
            boolean isFull = storageModeCombo.getSelectedIndex() == 0;
            MarkStorageType type = isFull ? MarkStorageType.FULL : MarkStorageType.LIGHT;
            markManager.setDefaultStorageType(type);
            modeExplanation.setText(getModeExplanation(type));
            modeDetail.setText(getModeDetail(type));
        });

        // Stack button bar + info bar vertically
        JPanel toolbarPanel = new JPanel();
        toolbarPanel.setLayout(new BoxLayout(toolbarPanel, BoxLayout.Y_AXIS));
        api.userInterface().applyThemeToComponent(toolbarPanel);
        toolbarPanel.add(buttonBar);
        toolbarPanel.add(infoBar);

        topPanel.add(toolbarPanel, BorderLayout.NORTH);

        // Initialize tableModel before filterBar
        tableModel = new MarkTableModel();

        filterBar = new FilterBar(markManager, v -> refreshTable());
        topPanel.add(filterBar, BorderLayout.SOUTH);

        add(topPanel, BorderLayout.NORTH);

        // Table
        table = new JTable(tableModel) {
            @Override
            public JTableHeader createDefaultTableHeader() {
                JTableHeader header = new JTableHeader(columnModel) {
                    @Override
                    public boolean getReorderingAllowed() {
                        return true;
                    }
                };
                header.setReorderingAllowed(true);
                return header;
            }
        };

        // Apply unified Burp theme styling
        theme.styleTable(table);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        // Column widths: #, Method, 域名, 模式URL, URL, 标记类型, 颜色, 存储模式, Note, 时间
        table.getColumnModel().getColumn(0).setPreferredWidth(40);   // #
        table.getColumnModel().getColumn(1).setPreferredWidth(60);   // Method
        table.getColumnModel().getColumn(2).setPreferredWidth(150);  // 域名
        table.getColumnModel().getColumn(3).setPreferredWidth(200);  // 模式URL
        table.getColumnModel().getColumn(4).setPreferredWidth(250);  // URL
        table.getColumnModel().getColumn(5).setPreferredWidth(80);   // 标记类型
        table.getColumnModel().getColumn(6).setPreferredWidth(50);   // 颜色
        table.getColumnModel().getColumn(7).setPreferredWidth(70);   // 存储模式
        table.getColumnModel().getColumn(8).setPreferredWidth(30);   // 扩展
        table.getColumnModel().getColumn(9).setPreferredWidth(250);  // Header标记
        table.getColumnModel().getColumn(10).setPreferredWidth(250); // URL参数标记
        table.getColumnModel().getColumn(11).setPreferredWidth(250); // Body参数标记
        table.getColumnModel().getColumn(12).setPreferredWidth(100); // Note
        table.getColumnModel().getColumn(13).setPreferredWidth(120); // 时间

        // Auto-fit column widths to header text
        java.awt.FontMetrics fm = table.getTableHeader().getFontMetrics(table.getTableHeader().getFont());
        for (int i = 0; i < table.getColumnCount(); i++) {
            String headerText = tableModel.getColumnName(i);
            int headerWidth = fm.stringWidth(headerText) + 16; // text + padding + sort arrow
            int currentPreferred = table.getColumnModel().getColumn(i).getPreferredWidth();
            if (headerWidth > currentPreferred) {
                table.getColumnModel().getColumn(i).setPreferredWidth(headerWidth);
            }
        }

        // Tooltip renderer for param and note columns showing full cell content on hover
        DefaultTableCellRenderer tooltipRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val,
                    boolean sel, boolean hasFocus, int row, int col) {
                super.getTableCellRendererComponent(t, val, sel, hasFocus, row, col);
                String text = (val != null) ? val.toString() : "";
                setToolTipText(text.isEmpty() ? null : text);
                return this;
            }
        };
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(tooltipRenderer);
        }

        // Enable column drag-to-reorder
        table.getTableHeader().setReorderingAllowed(true);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onRowSelected();
            }
        });

        // Double-click to edit extended config
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int viewRow = table.rowAtPoint(e.getPoint());
                    if (viewRow < 0) return;
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    Mark mark = tableModel.getMarkAt(modelRow);
                    if (mark != null && mark.isExtended()) {
                        showExtendedConfigDialog(mark);
                    }
                }
            }
        });

        // Right-click menu on table
        JPopupMenu tablePopup = new JPopupMenu();
        JMenuItem sendToRepeater = new JMenuItem("发送到 Repeater");
        sendToRepeater.addActionListener(e -> sendSelectedToRepeater());
        tablePopup.add(sendToRepeater);

        JMenuItem deleteItem = new JMenuItem("删除标记");
        deleteItem.addActionListener(e -> deleteSelectedMark());
        tablePopup.add(deleteItem);

        JMenuItem upgradeItem = new JMenuItem("升级为 Full 模式");
        upgradeItem.addActionListener(e -> upgradeSelectedMark());
        tablePopup.add(upgradeItem);

        tablePopup.addSeparator();
        JMenuItem templateMgrItem = new JMenuItem("管理标记模板");
        templateMgrItem.addActionListener(e -> showConfigDialog());
        tablePopup.add(templateMgrItem);
        JMenuItem rulesItem = new JMenuItem("管理路径参数API");
        rulesItem.addActionListener(e -> showConfigDialog());
        tablePopup.add(rulesItem);

        table.setComponentPopupMenu(tablePopup);

        tableScroll = new JScrollPane(table);
        tableScroll.setPreferredSize(new Dimension(800, 250));
        tableScroll.getViewport().setBackground(theme.tableBg());

        // Apply Burp theme to the table scroll pane
        api.userInterface().applyThemeToComponent(tableScroll);

        // Wrap table in a panel with column chooser bar on top
        JPanel tablePanel = new JPanel(new BorderLayout(0, 0));
        JPanel tableTopBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 1));
        JButton columnBtn = new JButton("列");
        columnBtn.setToolTipText("选择表格中显示的列");
        columnBtn.setFont(columnBtn.getFont().deriveFont(Font.PLAIN, Math.max(columnBtn.getFont().getSize() - 1, 10)));
        columnBtn.setMargin(new Insets(0, 4, 0, 4));
        columnBtn.addActionListener(e -> showColumnChooser(columnBtn));
        tableTopBar.add(columnBtn);
        tablePanel.add(tableTopBar, BorderLayout.NORTH);
        tablePanel.add(tableScroll, BorderLayout.CENTER);

        // Request/Response editors
        requestEditor = api.userInterface().createHttpRequestEditor();
        responseEditor = api.userInterface().createHttpResponseEditor();

        JSplitPane editorSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                requestEditor.uiComponent(), responseEditor.uiComponent());
        editorSplit.setResizeWeight(0.5);

        // Main split: table on top, editor on bottom
        JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tablePanel, editorSplit);
        mainSplit.setResizeWeight(0.4);
        add(mainSplit, BorderLayout.CENTER);

        // Initial fill-to-viewport after layout
        SwingUtilities.invokeLater(() -> {
            int totalW = 0;
            int vCount = 0;
            for (int i = 0; i < table.getColumnCount(); i++) {
                totalW += table.getColumnModel().getColumn(i).getPreferredWidth();
                vCount++;
            }
            if (vCount > 0) {
                int viewW = tableScroll.getViewport().getWidth();
                if (viewW > totalW) {
                    int each = (viewW - totalW) / vCount;
                    for (int i = 0; i < table.getColumnCount(); i++) {
                        var col = table.getColumnModel().getColumn(i);
                        col.setPreferredWidth(col.getPreferredWidth() + each);
                    }
                }
            }
        });
    }

    private void onRowSelected() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return;

        int modelRow = table.convertRowIndexToModel(viewRow);
        Mark mark = tableModel.getMarkAt(modelRow);
        if (mark == null) return;

        // === Request ===
        HttpRequest requestForEditor = null;
        if (mark.getStorageType() == MarkStorageType.FULL && mark.getRequestBytes() != null) {
            // Full mode: show stored full bytes directly
            requestForEditor = buildRequestWithUrl(mark.getUrl(), mark.getRequestBytes());
        } else if (mark.getRequestHash() != 0) {
            // Light mode: try proxy history first for original request
            requestForEditor = findRequestInProxyHistory(mark.getRequestHash());
            if (requestForEditor == null && mark.getRequestBytes() != null) {
                // Fall back to stored sanitized bytes
                requestForEditor = buildRequestWithUrl(mark.getUrl(), mark.getRequestBytes());
            }
        }
        if (requestForEditor != null) {
            requestEditor.setRequest(requestForEditor);
        } else {
            showRequestPlaceholder();
        }

        // === Response ===
        HttpResponse responseForEditor = null;
        if (mark.getResponseBytes() != null) {
            try {
                responseForEditor = HttpResponse.httpResponse(ByteArray.byteArray(mark.getResponseBytes()));
            } catch (Exception e) {
                // Fall through to proxy history lookup
            }
        }

        // If stored response is unavailable, try proxy history (like requests do)
        if (responseForEditor == null && mark.getRequestHash() != 0) {
            responseForEditor = findResponseInProxyHistory(mark.getRequestHash());
        }

        if (responseForEditor != null) {
            responseEditor.setResponse(responseForEditor);
        } else {
            showResponsePlaceholder();
        }
    }

    /**
     * Builds an HttpRequest with full URL context so that Burp's editor
     * right-click features (copy URL, copy as curl, etc.) have the
     * complete scheme/host/port information.
     */
    private static HttpRequest buildRequestWithUrl(String url, byte[] requestBytes) {
        try {
            return HttpRequest.httpRequest(
                    HttpService.httpService(url),
                    ByteArray.byteArray(requestBytes));
        } catch (Exception e) {
            return HttpRequest.httpRequest(ByteArray.byteArray(requestBytes));
        }
    }

    private void showRequestPlaceholder() {
        requestEditor.setRequest(HttpRequest.httpRequest(
                ByteArray.byteArray("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n")));
    }

    private void showResponsePlaceholder() {
        responseEditor.setResponse(
                HttpResponse.httpResponse(ByteArray.byteArray("HTTP/1.1 200 OK\r\n\r\n")));
    }

    private HttpRequest findRequestInProxyHistory(int requestHash) {
        ensureHistoryCache();
        HttpRequest found = historyCache.get(requestHash);
        if (found == null) {
            // Cache miss: rebuild (new requests may have arrived since cache was built)
            rebuildHistoryCache();
            found = historyCache.get(requestHash);
        }
        return found;
    }

    private HttpResponse findResponseInProxyHistory(int requestHash) {
        ensureHistoryCache();
        HttpResponse found = responseCache != null ? responseCache.get(requestHash) : null;
        if (found == null) {
            rebuildHistoryCache();
            found = responseCache != null ? responseCache.get(requestHash) : null;
        }
        return found;
    }

    private void ensureHistoryCache() {
        if (historyCache == null) {
            rebuildHistoryCache();
        }
    }

    private void rebuildHistoryCache() {
        Map<Integer, HttpRequest> reqCache = new HashMap<>();
        Map<Integer, HttpResponse> respCache = new HashMap<>();
        try {
            for (ProxyHttpRequestResponse item : api.proxy().history()) {
                byte[] bytes = item.request().toByteArray().getBytes();
                int hash = java.util.Arrays.hashCode(bytes);
                reqCache.put(hash, item.request());
                if (item.response() != null) {
                    respCache.put(hash, item.response());
                }
            }
        } catch (Exception e) {
            api.logging().logToError("Error building proxy history cache: " + e.getMessage());
        }
        this.historyCache = reqCache;
        this.responseCache = respCache;
    }

    private void sendSelectedToRepeater() {
        int[] viewRows = table.getSelectedRows();
        if (viewRows.length == 0) return;

        for (int viewRow : viewRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            Mark mark = tableModel.getMarkAt(modelRow);
            if (mark == null || mark.getRequestBytes() == null) continue;

            HttpRequest request = HttpRequest.httpRequest(
                    HttpService.httpService(mark.getUrl()),
                    ByteArray.byteArray(mark.getRequestBytes()));
            api.repeater().sendToRepeater(request, "API Mark Manager");
            api.logging().logToOutput("Sent to Repeater: " + mark.getUrl());
        }
    }

    private void deleteSelectedMark() {
        int[] viewRows = table.getSelectedRows();
        if (viewRows.length == 0) return;

        int result = JOptionPane.showConfirmDialog(this,
                "确定删除选中的 " + viewRows.length + " 条标记？\n同时将清除 History 中对应请求的标记状态。",
                "删除标记", JOptionPane.YES_NO_OPTION);
        if (result != JOptionPane.YES_OPTION) return;

        // Collect marks to delete before modifying the table
        java.util.List<Mark> toDelete = new java.util.ArrayList<>();
        for (int viewRow : viewRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            Mark mark = tableModel.getMarkAt(modelRow);
            if (mark != null) {
                toDelete.add(mark);
            }
        }

        // Remove from manager first
        for (Mark mark : toDelete) {
            markManager.removeMark(mark.getId());
        }
        refreshTable();
        statusLabel.setText("已删除 " + toDelete.size() + " 条标记，正在清理 History 标记状态…");

        // Clear history annotations in background
        new SwingWorker<Void, String>() {
            @Override
            protected Void doInBackground() throws Exception {
                java.util.List<burp.api.montoya.proxy.ProxyHttpRequestResponse> history =
                        api.proxy().history();
                int cleared = 0;
                for (burp.api.montoya.proxy.ProxyHttpRequestResponse item : history) {
                    if (item.request() == null) continue;
                    String url = item.request().url();
                    String method = item.request().method();
                    String canonicalKey = markManager.getKeyGenerator().generate(url);

                    for (Mark deleted : toDelete) {
                        if (!deleted.getMethod().equalsIgnoreCase(method)) continue;
                        String dk = MarkManager.generateDedupKey(deleted.getUrl(),
                                deleted.getMethod(), deleted.getCanonicalKey());
                        String ik = MarkManager.generateDedupKey(url, method, canonicalKey);
                        if (!dk.equals(ik)) continue;

                        // Check if any remaining mark also matches this request
                        Mark remaining = markManager.findMarkByBaseKey(url, method, canonicalKey);
                        if (remaining != null) break; // a live mark still covers this request

                        try {
                            item.annotations().setHighlightColor(
                                    burp.api.montoya.core.HighlightColor.NONE);
                            item.annotations().setNotes("");
                            cleared++;
                        } catch (Exception ignored) {}
                        break;
                    }
                }
                publish("已清理 " + cleared + " 条 History 标记状态");
                return null;
            }

            @Override
            protected void process(java.util.List<String> chunks) {
                statusLabel.setText(chunks.get(chunks.size() - 1));
            }

            @Override
            protected void done() {
                statusLabel.setText("标记删除完成");
            }
        }.execute();
    }

    private void upgradeSelectedMark() {
        int[] viewRows = table.getSelectedRows();
        if (viewRows.length == 0) return;

        int upgraded = 0;
        for (int viewRow : viewRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            Mark mark = tableModel.getMarkAt(modelRow);
            if (mark == null || mark.getStorageType() == MarkStorageType.FULL) continue;

            HttpRequest found = findRequestInProxyHistory(mark.getRequestHash());
            if (found != null) {
                byte[] reqBytes = found.toByteArray().getBytes();
                mark.upgradeToFull(reqBytes, null);
                markManager.updateMark(mark.getId(), mark.getMarkType(),
                        mark.getHighlightColor(), mark.getNote());
                upgraded++;
                api.logging().logToOutput("Upgraded to FULL: " + mark.getUrl());
            }
        }
        if (upgraded > 0) refreshTable();
    }

    private void importFromHistory() {
        SwingWorker<Void, String> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                DomainFilter filter = markManager.getDomainFilter();
                boolean saveData = markManager.getDefaultStorageType() == MarkStorageType.FULL;

                publish("正在从 History 导入 API…");

                List<ProxyHttpRequestResponse> history = api.proxy().history();
                int total = history.size();
                int imported = 0;
                int skipped = 0;

                for (int i = 0; i < total; i++) {
                    ProxyHttpRequestResponse item = history.get(i);
                    String url = item.request().url();
                    String method = item.request().method();

                    // Domain filter
                    if (!matchDomainFilter(url, filter, api)) continue;

                    // Exclude extensions filter
                    String urlLower = url.toLowerCase();
                    boolean excluded = markManager.getExcludeExtensions().stream()
                            .anyMatch(urlLower::endsWith);
                    if (excluded) continue;

                    // Exclude methods filter
                    boolean methodExcluded = markManager.getExcludeMethods().stream()
                            .anyMatch(m -> m.equalsIgnoreCase(method));
                    if (methodExcluded) continue;

                    // Generate canonical key using existing rules
                    String canonicalKey = markManager.getKeyGenerator().generate(url);
                    String dedupKey = MarkManager.generateDedupKey(url, method, canonicalKey);

                    // Check if already in manager
                    Mark existing = markManager.getMarkByKey(url, method, canonicalKey);
                    if (existing != null) {
                        skipped++;
                        continue;
                    }

                    // Build request bytes with proper storage mode
                    byte[] rawBytes = item.request().toByteArray().getBytes();
                    int originalHash = java.util.Arrays.hashCode(rawBytes);
                    byte[] reqBytes = saveData ? rawBytes : MarkManager.sanitizeRequestBody(rawBytes);
                    byte[] respBytes = null;
                    if (item.response() != null) {
                        byte[] rawResp = item.response().toByteArray().getBytes();
                        respBytes = saveData ? rawResp : MarkManager.truncateResponseBody(rawResp, 2000);
                    }

                    // Create mark with default "未测试" type
                    String markType = "未测试";
                    String color = "";
                    String note = "";

                    Mark mark = markManager.addMark(url, markType, color, note,
                            method, reqBytes, respBytes, false);
                    mark.setRequestHash(originalHash);
                    mark.setStorageType(saveData ? MarkStorageType.FULL : MarkStorageType.LIGHT);
                    imported++;

                    if (i % 50 == 0) {
                        publish(String.format("已处理 %d/%d…", i, total));
                    }
                }

                publish(String.format("导入完成：新增 %d 条，跳过 %d 条（已存在）", imported, skipped));
                return null;
            }

            @Override
            protected void process(java.util.List<String> chunks) {
                statusLabel.setText(chunks.get(chunks.size() - 1));
            }

            @Override
            protected void done() {
                refreshTable();
                api.logging().logToOutput("History import completed. Table refreshed.");
            }
        };
        worker.execute();
    }

    /**
     * Checks whether a URL matches the domain filter configuration.
     */
    private static boolean matchDomainFilter(String url, DomainFilter filter, MontoyaApi api) {
        if (filter.isUseBurpScope()) {
            return api.scope().isInScope(url);
        }

        java.util.List<String> domains = filter.getDomains();
        if (domains.isEmpty()) return true; // empty = all

        String host = MarkManager.extractDomain(url).toLowerCase();
        for (String pattern : domains) {
            String p = pattern.toLowerCase();
            if (p.equals("*")) return true;
            if (p.startsWith("*.")) {
                // *.example.com matches api.example.com, sub.api.example.com
                String suffix = p.substring(1); // ".example.com"
                if (host.equals(suffix.substring(1)) || host.endsWith(suffix)) return true;
            } else {
                if (host.equals(p)) return true;
            }
        }
        return false;
    }

    public void refreshTable() {
        String typeFilter = filterBar.getTypeFilter();
        String colorFilter = filterBar.getColorFilter();
        String domainFilter = filterBar.getDomainFilter();
        String urlFilter = filterBar.getUrlFilter();

        // Merge global config exclude extensions with FilterBar input
        java.util.Set<String> combinedExcludeExts = new java.util.HashSet<>(markManager.getExcludeExtensions());
        combinedExcludeExts.addAll(filterBar.getExcludeExtensions());

        List<Mark> filtered;
        if (typeFilter.isEmpty() && colorFilter.isEmpty()
                && domainFilter.isEmpty() && urlFilter.isEmpty()
                && combinedExcludeExts.isEmpty()) {
            filtered = markManager.getMarks();
        } else {
            filtered = markManager.searchMarks(
                    null,
                    typeFilter.isEmpty() ? null : typeFilter,
                    colorFilter.isEmpty() ? null : colorFilter,
                    domainFilter.isEmpty() ? null : domainFilter,
                    urlFilter.isEmpty() ? null : urlFilter,
                    combinedExcludeExts.isEmpty() ? null : new java.util.ArrayList<>(combinedExcludeExts),
                    null, null
            );
        }

        // Storage mode filter
        String storageMode = filterBar.getStorageModeFilter();
        if (!storageMode.isEmpty()) {
            filtered = filtered.stream()
                    .filter(m -> m.getStorageType().name().equalsIgnoreCase(storageMode))
                    .collect(java.util.stream.Collectors.toList());
        }

        // Extended config filter
        String extendedFilter = filterBar.getExtendedFilter();
        if (!extendedFilter.isEmpty()) {
            boolean wantExtended = "yes".equalsIgnoreCase(extendedFilter);
            filtered = filtered.stream()
                    .filter(m -> m.isExtended() == wantExtended)
                    .collect(java.util.stream.Collectors.toList());
        }

        // Apply domain config filter when FilterBar domain field is empty
        if (filterBar.getDomainFilter().isEmpty()) {
            DomainFilter config = markManager.getDomainFilter();
            if (config != null) {
                if (config.isUseBurpScope()) {
                    filtered = filtered.stream()
                            .filter(m -> api.scope().isInScope(m.getUrl()))
                            .collect(java.util.stream.Collectors.toList());
                } else if (!config.getDomains().isEmpty()) {
                    filtered = filtered.stream()
                            .filter(m -> matchDomainFilter(m.getUrl(), config, api))
                            .collect(java.util.stream.Collectors.toList());
                }
            }
        }

        // Apply exclude methods filter
        java.util.List<String> excludeMethods = markManager.getExcludeMethods();
        if (!excludeMethods.isEmpty()) {
            filtered = filtered.stream()
                    .filter(m -> !excludeMethods.contains(m.getMethod().toUpperCase()))
                    .collect(java.util.stream.Collectors.toList());
        }

        tableModel.setMarks(filtered);
        sessionInfoLabel.setText(getSessionInfoText());
        statusLabel.setText("共 " + filtered.size() + " 条记录");
    }

    private void showConfigDialog() {
        ConfigDialog dialog = new ConfigDialog(
                SwingUtilities.getWindowAncestor(this), api, markManager, storageManager);
        dialog.setVisible(true);
        // Refresh UI in case templates or rules were modified
        filterBar.refreshTemplates(markManager);
        refreshTable();
    }

    /**
     * Shows the column chooser popup menu.
     */
    private void showColumnChooser(JComponent anchor) {
        JPopupMenu menu = new JPopupMenu();
        String[] labels = {"#", "Method", "域名", "模式URL", "URL",
                "标记类型", "颜色", "存储模式",
                "扩展", "Header标记", "URL参数标记", "Body参数标记",
                "Note", "时间"};
        for (int i = 0; i < labels.length; i++) {
            int col = i;
            JCheckBoxMenuItem item = new JCheckBoxMenuItem(labels[i], !hiddenColumns.contains(col));
            item.addActionListener(e -> {
                if (hiddenColumns.contains(col)) {
                    hiddenColumns.remove(col);
                } else {
                    hiddenColumns.add(col);
                }
                applyColumnVisibility();
            });
            menu.add(item);
        }
        menu.show(anchor, 0, anchor.getHeight());
    }

    /**
     * Applies column visibility by setting hidden columns' width to 0.
     */
    private void applyColumnVisibility() {
        int[] defaultWidths = {40, 60, 150, 200, 250, 80, 50, 70, 30, 250, 250, 250, 100, 120};
        java.awt.FontMetrics fm = table.getTableHeader().getFontMetrics(table.getTableHeader().getFont());
        int totalPref = 0;
        int visibleCount = 0;

        for (int i = 0; i < table.getColumnCount(); i++) {
            if (hiddenColumns.contains(i)) {
                table.getColumnModel().getColumn(i).setMinWidth(0);
                table.getColumnModel().getColumn(i).setMaxWidth(0);
                table.getColumnModel().getColumn(i).setPreferredWidth(0);
            } else if (i < defaultWidths.length) {
                int headerW = fm.stringWidth(tableModel.getColumnName(i)) + 16;
                int prefW = Math.max(defaultWidths[i], headerW);
                table.getColumnModel().getColumn(i).setMinWidth(Math.min(headerW, 30));
                table.getColumnModel().getColumn(i).setMaxWidth(Integer.MAX_VALUE);
                table.getColumnModel().getColumn(i).setPreferredWidth(prefW);
                totalPref += prefW;
                visibleCount++;
            }
        }

        // Fill viewport width
        if (visibleCount > 0) {
            SwingUtilities.invokeLater(() -> {
                int currentTotal = 0;
                int vCount = 0;
                for (int i = 0; i < table.getColumnCount(); i++) {
                    if (!hiddenColumns.contains(i)) {
                        currentTotal += table.getColumnModel().getColumn(i).getPreferredWidth();
                        vCount++;
                    }
                }
                if (vCount == 0) return;
                int viewW = tableScroll.getViewport().getWidth();
                if (viewW > currentTotal) {
                    int extra = viewW - currentTotal;
                    int each = extra / vCount;
                    for (int i = 0; i < table.getColumnCount(); i++) {
                        if (!hiddenColumns.contains(i)) {
                            var col = table.getColumnModel().getColumn(i);
                            col.setPreferredWidth(col.getPreferredWidth() + each);
                        }
                    }
                }
            });
        }
    }

    /**
     * Shows an editable dialog for a mark's extended config (headers/params).
     */
    private void showExtendedConfigDialog(Mark mark) {
        ExtendedConfigDialog dialog = new ExtendedConfigDialog(
                SwingUtilities.getWindowAncestor(this), api, mark,
                this::refreshTable);
        dialog.setVisible(true);
    }

    // ================================================================
    // Session Management
    // ================================================================

    private String getSessionInfoText() {
        java.nio.file.Path dir = storageManager.getStorageDir();
        String sessionName = markManager.getCurrentSessionName();
        String sessionInfo = sessionName != null
                ? "当前会话: " + sessionName + "  |  "
                : "";
        return sessionInfo + "存储目录: " + dir;
    }

    /**
     * Called from the settings panel when the user changes the storage path.
     * Updates the info bar display immediately (path is persisted, takes effect after restart).
     */
    public void refreshSessionInfo() {
        sessionInfoLabel.setText(getSessionInfoText());
    }

    /**
     * If there are current marks, asks whether to save before switching session.
     * @return true to proceed, false to cancel
     */
    private boolean confirmSaveCurrentBeforeSwitch(String title, String actionLabel) {
        if (markManager.getMarks().isEmpty()) return true;

        String[] options = {"保存并" + actionLabel, "不保存直接" + actionLabel, "取消"};
        int choice = JOptionPane.showOptionDialog(this,
                "当前会话有 " + markManager.getMarks().size() + " 条标记，是否先保存？",
                title,
                JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);

        if (choice == 2 || choice == JOptionPane.CLOSED_OPTION) return false;

        if (choice == 0) {
            // Save current session with a name
            String name = JOptionPane.showInputDialog(this,
                    "输入会话名称:", "保存当前会话", JOptionPane.PLAIN_MESSAGE);
            if (name == null) return false; // user cancelled naming
            if (!name.trim().isEmpty()) {
                try {
                    storageManager.saveNamedSession(markManager.getMarks(), name.trim());
                    markManager.setCurrentSessionName(name.trim());
                    api.logging().logToOutput("Saved current session: " + name);
                    statusLabel.setText("已保存当前会话: " + name);
                } catch (IOException e) {
                    api.logging().logToError("Error saving session: " + e.getMessage());
                    JOptionPane.showMessageDialog(this,
                            "保存失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
                }
            }
        }
        return true;
    }

    private void newSession() {
        if (!confirmSaveCurrentBeforeSwitch("新建会话", "新建")) return;

        markManager.setCurrentSessionName(null);
        markManager.replaceAllMarks(new java.util.ArrayList<>());
        refreshTable();
        statusLabel.setText("已新建空白会话");
        api.logging().logToOutput("Started new empty session");
    }

    private void saveSession() {
        String name = JOptionPane.showInputDialog(this,
                "输入会话名称:", "保存会话", JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.trim().isEmpty()) return;

        try {
            storageManager.saveNamedSession(markManager.getMarks(), name.trim());
            markManager.setCurrentSessionName(name.trim());
            refreshTable();
            statusLabel.setText("已保存会话: " + name.trim());
            api.logging().logToOutput("Session saved: " + name.trim());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this,
                    "保存失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            api.logging().logToError("Error saving session: " + e.getMessage());
        }
    }

    private void showLoadSessionDialog() {
        java.util.List<java.util.Map<String, Object>> sessions = storageManager.listSessions();
        if (sessions.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "存储目录中没有已保存的会话。\n请先通过「保存会话」保存当前会话。",
                    "没有已保存的会话", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        // Build display list
        String[] displayNames = new String[sessions.size()];
        for (int i = 0; i < sessions.size(); i++) {
            displayNames[i] = (String) sessions.get(i).get("displayName");
        }

        String selected = (String) JOptionPane.showInputDialog(this,
                "选择要加载的会话（将替换当前所有标记）:",
                "加载会话", JOptionPane.PLAIN_MESSAGE,
                null, displayNames, displayNames[0]);
        if (selected == null) return;

        // Find the selected session's filename
        String filename = null;
        for (java.util.Map<String, Object> entry : sessions) {
            if (selected.equals(entry.get("displayName"))) {
                filename = (String) entry.get("filename");
                break;
            }
        }
        if (filename == null) return;

        if (!confirmSaveCurrentBeforeSwitch("加载会话", "加载")) return;

        try {
            java.util.List<Mark> marks = storageManager.loadNamedSession(filename);
            if (!marks.isEmpty()) {
                markManager.replaceAllMarks(marks);
                markManager.setCurrentSessionName(selected);
                refreshTable();
                statusLabel.setText("已加载会话: " + selected + "（" + marks.size() + " 条记录）");
                api.logging().logToOutput("Loaded session: " + selected);
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                    "加载失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            api.logging().logToError("Error loading session: " + e.getMessage());
        }
    }

    private void importSessionFile() {
        if (!confirmSaveCurrentBeforeSwitch("导入文件", "导入")) return;

        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("导入标记文件");
        fileChooser.setFileFilter(new FileNameExtensionFilter(
                "JSON Files (*.json, *.json.gz)", "json", "json.gz", "gz"));

        if (fileChooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                java.util.List<Mark> imported = storageManager.importJson(fileChooser.getSelectedFile());
                if (imported.isEmpty()) {
                    statusLabel.setText("文件中没有标记数据");
                    return;
                }

                markManager.replaceAllMarks(imported);

                String fileName = fileChooser.getSelectedFile().getName();
                String sessionName = fileName.replaceFirst("\\.(json\\.gz|gz|json)$", "");
                markManager.setCurrentSessionName(sessionName);

                refreshTable();
                statusLabel.setText("已导入 " + imported.size() + " 条标记（来自 " + fileName + "）");
                api.logging().logToOutput("Imported " + imported.size() + " marks from: " + fileName);
            } catch (IOException e) {
                JOptionPane.showMessageDialog(this,
                        "导入失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void saveAsSession() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("另存为");
        fileChooser.setFileFilter(new FileNameExtensionFilter(
                "JSON Files (*.json, *.json.gz)", "json", "json.gz", "gz"));
        fileChooser.setSelectedFile(new java.io.File("apimark-session.json.gz"));

        if (fileChooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File outputFile = fileChooser.getSelectedFile();
        if (!outputFile.getName().contains(".")) {
            outputFile = new File(outputFile.getAbsolutePath() + ".json.gz");
        }

        try {
            java.util.List<Mark> marks = markManager.getMarks();
            if (outputFile.getName().endsWith(".gz")) {
                // GZIP compressed
                try (java.io.OutputStream fos = new java.io.FileOutputStream(outputFile);
                     java.io.OutputStream gos = new java.util.zip.GZIPOutputStream(fos)) {
                    new com.fasterxml.jackson.databind.ObjectMapper().writeValue(gos, marks);
                }
            } else {
                storageManager.exportJson(marks, outputFile);
            }
            statusLabel.setText("已保存到: " + outputFile.getName());
            api.logging().logToOutput("Session saved to: " + outputFile.getAbsolutePath());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                    "保存失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            api.logging().logToError("Error saving session: " + e.getMessage());
        }
    }

    /**
     * Scans proxy history and applies matching mark annotations.
     * When no marks exist, clears all annotations instead.
     * Runs in background — called from sync button or after manual marking.
     */
    public void scanHistoryAndApplyAnnotations() {
        java.util.List<ProxyHttpRequestResponse> history = api.proxy().history();
        int total = history.size();
        if (total == 0) return;

        java.util.List<Mark> allMarks = markManager.getMarks();
        SwingWorker<Void, String> worker;

        if (allMarks.isEmpty()) {
            // No marks: clear all annotations on history (e.g. Manager was cleared)
            worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() throws Exception {
                    int cleared = 0;
                    for (int i = 0; i < total; i++) {
                        ProxyHttpRequestResponse item = history.get(i);
                        if (item.request() == null) continue;
                        try {
                            item.annotations().setHighlightColor(
                                    burp.api.montoya.core.HighlightColor.NONE);
                            item.annotations().setNotes("");
                            cleared++;
                        } catch (Exception ignored) {}
                        if (i > 0 && i % 500 == 0) {
                            publish("清除中: " + i + "/" + total + "，已清除 " + cleared);
                            Thread.sleep(1);
                        }
                    }
                    publish("清除完成: 共清除 " + cleared + " 条标记状态");
                    return null;
                }

                @Override
                protected void process(java.util.List<String> chunks) {
                    statusLabel.setText(chunks.get(chunks.size() - 1));
                }

                @Override
                protected void done() {
                    refreshTable();
                }
            };
        } else {
            // Pre-build index by base key for marks WITHOUT extra config
            java.util.Map<String, Mark> defaultMarkIndex = new java.util.HashMap<>();
            java.util.List<Mark> extraConfigMarks = new java.util.ArrayList<>();
            for (Mark m : allMarks) {
                String suffix = m.getExtraDedupSuffix();
                if (suffix.isEmpty()) {
                    defaultMarkIndex.put(
                        MarkManager.generateDedupKey(m.getUrl(), m.getMethod(), m.getCanonicalKey()), m);
                } else {
                    extraConfigMarks.add(m);
                }
            }

            worker = new SwingWorker<>() {
                @Override
                protected Void doInBackground() throws Exception {
                    int matched = 0;
                    int annotated = 0;

                    for (int i = 0; i < total; i++) {
                        ProxyHttpRequestResponse item = history.get(i);
                        if (item.request() == null) continue;

                        String url = item.request().url();
                        String method = item.request().method();
                        String canonicalKey = markManager.getKeyGenerator().generate(url);
                        byte[] requestBytes = item.request().toByteArray().getBytes();

                        // First, check marks with extra config (exact header/param match)
                        Mark existingMark = null;
                        String baseKey = MarkManager.generateDedupKey(url, method, canonicalKey);
                        for (Mark em : extraConfigMarks) {
                            String mk = MarkManager.generateDedupKey(em.getUrl(), em.getMethod(), em.getCanonicalKey());
                            if (mk.equals(baseKey) && markManager.matchesExtraConfig(em, url, requestBytes)) {
                                existingMark = em;
                                break;
                            }
                        }

                        // Fall back to default mark (no extra config)
                        if (existingMark == null) {
                            existingMark = defaultMarkIndex.get(baseKey);
                        }

                        if (existingMark == null) continue;

                        matched++;
                        try {
                            String color = existingMark.getHighlightColor();
                            String note = existingMark.getNote();
                            boolean changed = false;

                            // Always set highlight: apply color or clear it
                            if (color != null && !color.isEmpty()) {
                                item.annotations().setHighlightColor(
                                        burp.api.montoya.core.HighlightColor.highlightColor(color));
                            } else {
                                item.annotations().setHighlightColor(
                                        burp.api.montoya.core.HighlightColor.NONE);
                            }
                            changed = true;

                            // Always set notes: apply note or clear it
                            if (note != null && !note.isEmpty()) {
                                item.annotations().setNotes(
                                        MarkManager.mergeAnnotationNote(note, item.annotations().notes()));
                            } else {
                                item.annotations().setNotes("");
                            }
                            changed = true;

                            if (changed) annotated++;
                        } catch (Exception ignored) {}

                        // Yield every 500 items to stay responsive
                        if (i > 0 && i % 500 == 0) {
                            publish("同步标记中: " + i + "/" + total
                                    + "，匹配 " + matched + "，标记 " + annotated);
                            Thread.sleep(1);
                        }
                    }

                    publish("同步完成: 匹配 " + matched + "，标记 " + annotated + " 条");
                    return null;
                }

                @Override
                protected void process(java.util.List<String> chunks) {
                    statusLabel.setText(chunks.get(chunks.size() - 1));
                }

                @Override
                protected void done() {
                    refreshTable();
                }
            };
        }
        worker.execute();
    }

    /**
     * Button-triggered version: same as scanHistoryAndApplyAnnotations but
     * with confirmation dialog for large histories.
     */
    private void applyMarksToHistory() {
        java.util.List<Mark> allMarks = markManager.getMarks();

        int total = api.proxy().history().size();
        if (total == 0) {
            statusLabel.setText("History 中没有请求");
            return;
        }

        if (allMarks.isEmpty()) {
            // No marks: ask user whether to clear all History annotations
            int result = JOptionPane.showConfirmDialog(this,
                    "Manager 中没有标记记录。\n将清除 History 中所有请求的高亮颜色和备注，是否继续？",
                    "清除 History 标记状态", JOptionPane.YES_NO_OPTION);
            if (result != JOptionPane.YES_OPTION) return;
            statusLabel.setText("正在清除 History 标记状态…");
            scanHistoryAndApplyAnnotations();
            return;
        }

        // For large histories, confirm first
        if (total > 2000) {
            int result = JOptionPane.showConfirmDialog(this,
                    "将基于 Manager 中的 " + allMarks.size() + " 条标记，扫描 History 中 "
                            + total + " 条请求进行匹配标记？\n该操作可能需要较长时间，是否继续？",
                    "同步标记到 History", JOptionPane.YES_NO_OPTION);
            if (result != JOptionPane.YES_OPTION) return;
        }

        scanHistoryAndApplyAnnotations();
        if (total <= 2000) {
            statusLabel.setText("正在同步 " + total + " 条 History 记录…");
        }
    }

    private void exportCsv() {
        // Define all available fields
        String[][] allFields = {
            {"seq",        "序号"},
            {"method",     "Method"},
            {"domain",     "域名"},
            {"canonical",  "模式URL"},
            {"url",        "URL"},
            {"markType",   "标记类型"},
            {"color",      "颜色"},
            {"storage",    "存储模式"},
            {"headerTags", "Header标记"},
            {"urlParams",  "URL参数标记"},
            {"bodyParams", "Body参数标记"},
            {"note",       "Note"},
            {"time",       "时间"},
            {"manual",     "手动标记"},
        };

        // Load previously selected fields from persistence
        String saved = api.persistence().extensionData().getString("csvExportFields");
        String[] defaultFields = {"seq","method","domain","url","markType","note","time"};
        String[] selectedKeys = (saved != null && !saved.isEmpty())
                ? saved.split(",") : defaultFields;
        java.util.Set<String> selectedSet = new java.util.HashSet<>(java.util.Arrays.asList(selectedKeys));

        // Build checkbox panel
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(2, 8, 2, 8);
        java.util.List<JCheckBox> checkboxes = new java.util.ArrayList<>();
        for (int i = 0; i < allFields.length; i++) {
            JCheckBox cb = new JCheckBox(allFields[i][1], selectedSet.contains(allFields[i][0]));
            cb.putClientProperty("fieldKey", allFields[i][0]);
            checkboxes.add(cb);
            gbc.gridx = i % 2;
            gbc.gridy = i / 2;
            panel.add(cb, gbc);
        }

        // Select/deselect all buttons
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        JButton allBtn = new JButton("全选");
        JButton noneBtn = new JButton("全不选");
        btnRow.add(allBtn);
        btnRow.add(noneBtn);

        JPanel wrapper = new JPanel(new BorderLayout(0, 4));
        wrapper.add(panel, BorderLayout.CENTER);
        wrapper.add(btnRow, BorderLayout.SOUTH);

        allBtn.addActionListener(e -> checkboxes.forEach(cb -> cb.setSelected(true)));
        noneBtn.addActionListener(e -> checkboxes.forEach(cb -> cb.setSelected(false)));

        int result = JOptionPane.showConfirmDialog(this, wrapper,
                "选择导出字段", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        // Collect chosen fields
        java.util.List<String[]> chosen = new java.util.ArrayList<>();
        for (int i = 0; i < checkboxes.size(); i++) {
            if (checkboxes.get(i).isSelected()) {
                chosen.add(allFields[i]);
            }
        }
        if (chosen.isEmpty()) {
            statusLabel.setText("未选择任何字段");
            return;
        }

        // Save selection to persistence
        String joined = chosen.stream()
                .map(f -> f[0])
                .collect(java.util.stream.Collectors.joining(","));
        api.persistence().extensionData().setString("csvExportFields", joined);

        // File chooser
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("导出 CSV");
        fileChooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        fileChooser.setSelectedFile(new java.io.File("apimark-export.csv"));
        if (fileChooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File outputFile = fileChooser.getSelectedFile();
        if (!outputFile.getName().toLowerCase().endsWith(".csv")) {
            outputFile = new File(outputFile.getAbsolutePath() + ".csv");
        }

        // Write CSV
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(outputFile), StandardCharsets.UTF_8)) {
            writer.write('﻿'); // BOM

            // Header row
            writer.write(String.join(",", chosen.stream().map(f -> f[1]).collect(java.util.stream.Collectors.toList())));
            writer.write('\n');

            List<Mark> marks = tableModel.getMarks();
            for (Mark mark : marks) {
                java.util.List<String> values = new java.util.ArrayList<>();
                for (String[] field : chosen) {
                    values.add(getFieldValue(mark, field[0]));
                }
                writer.write(String.join(",", values));
                writer.write('\n');
            }

            statusLabel.setText("已导出 " + marks.size() + " 条记录到 " + outputFile.getName());
            api.logging().logToOutput("Exported " + marks.size() + " marks to CSV: " + outputFile);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                    "导出失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            api.logging().logToError("Error exporting CSV: " + e.getMessage());
        }
    }

    private String getFieldValue(Mark mark, String fieldKey) {
        switch (fieldKey) {
            case "seq":        return String.valueOf(mark.getSequenceNumber());
            case "method":     return escapeCsv(mark.getMethod());
            case "domain":     return escapeCsv(MarkManager.extractDomain(mark.getUrl()));
            case "canonical":  return escapeCsv(mark.getCanonicalKey());
            case "url":        return escapeCsv(mark.getUrl());
            case "markType":   return escapeCsv(mark.getMarkType());
            case "color":      return escapeCsv(mark.getHighlightColor());
            case "storage":    return mark.getStorageType().name();
            case "headerTags": return escapeCsv(mark.getDedupHeadersDisplay());
            case "urlParams":  return escapeCsv(mark.getDedupUrlParamsDisplay());
            case "bodyParams": return escapeCsv(mark.getDedupBodyParamsDisplay());
            case "note":       return escapeCsv(mark.getNote());
            case "time":       return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                                    .format(new java.util.Date(mark.getCreateTime()));
            case "manual":     return String.valueOf(mark.isManual());
            default:           return "";
        }
    }

    private static String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return value.replace("\"", "\"\"");
        }
        return value;
    }

    private String getModeExplanation(MarkStorageType type) {
        return type == MarkStorageType.FULL
                ? "保存完整请求/响应数据包"
                : "只保存请求参数结构，响应截断至2000字节";
    }

    private String getModeDetail(MarkStorageType type) {
        return type == MarkStorageType.FULL
                ? "Full模式：保存完整的请求和响应报文，支持查看详情、发送到Repeater、升级标记等全部功能"
                : "Light模式：请求体参数值将被清空（保留key和结构），响应体大于2000字节时截断，大幅节省存储空间";
    }
}
