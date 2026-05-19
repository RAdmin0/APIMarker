package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import com.burpmark.core.MarkManager;
import com.burpmark.model.PathParamRule;
import com.burpmark.model.MarkTemplate;
import com.burpmark.model.DomainFilter;
import com.burpmark.storage.MarkStorageManager;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;

public class ConfigPanel extends JPanel {
    private final MarkManager markManager;
    private final MarkStorageManager storageManager;
    private final MontoyaApi api;
    private final RulesTableModel rulesTableModel;
    private final TemplatesTableModel templatesTableModel;

    public ConfigPanel(MontoyaApi api, MarkManager markManager, MarkStorageManager storageManager) {
        this.api = api;
        this.markManager = markManager;
        this.storageManager = storageManager;
        setLayout(new BorderLayout());

        BurpUITheme theme = new BurpUITheme(api);

        rulesTableModel = new RulesTableModel(markManager);
        templatesTableModel = new TemplatesTableModel(markManager);

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.addTab("路径参数API", createRulesPanel(theme));
        tabbedPane.addTab("标记模板", createTemplatesPanel(theme));
        tabbedPane.addTab("域名过滤", createDomainsPanel(theme));
        tabbedPane.addTab("排除扩展", createExcludeExtensionsPanel(theme));
        tabbedPane.addTab("排除请求方法", createExcludeMethodsPanel(theme));
        tabbedPane.addTab("存储目录", createStorageDirPanel(theme));
        add(tabbedPane, BorderLayout.CENTER);
    }

    void fireTableDataChanged() {
        rulesTableModel.fireTableDataChanged();
        templatesTableModel.fireTableDataChanged();
    }

    // ================================================================
    // Path Param Rules Tab
    // ================================================================

    private JPanel createRulesPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new BorderLayout());

        JTable table = new JTable(rulesTableModel);
        theme.styleTable(table);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = table.getSelectedRow();
                    if (row >= 0) editRule(row);
                }
            }
        });
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton addButton = new JButton("添加");
        JButton editButton = new JButton("编辑");
        JButton deleteButton = new JButton("删除");
        JButton testButton = new JButton("测试匹配");

        addButton.addActionListener(e -> addRule());
        editButton.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) editRule(row);
        });
        deleteButton.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                String id = rulesTableModel.getRuleIdAt(row);
                markManager.removePathParamRule(id);
                rulesTableModel.fireTableDataChanged();
            }
        });
        testButton.addActionListener(e -> testRule());

        buttonPanel.add(addButton);
        buttonPanel.add(editButton);
        buttonPanel.add(deleteButton);
        buttonPanel.add(testButton);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        return panel;
    }

    private void addRule() {
        String pattern = JOptionPane.showInputDialog(this,
                "输入路径模板 (支持 {id}, {int}, {uuid}, {param}, *):\n" +
                "例如: /api/user/{id}/delete",
                "添加路径参数API", JOptionPane.PLAIN_MESSAGE);
        if (pattern != null && !pattern.trim().isEmpty()) {
            markManager.addPathParamRule(pattern.trim());
            rulesTableModel.fireTableDataChanged();
        }
    }

    private void editRule(int row) {
        java.util.List<PathParamRule> rules = markManager.getPathParamRules();
        if (row >= rules.size()) return;
        PathParamRule rule = rules.get(row);

        String newPattern = (String) JOptionPane.showInputDialog(this,
                "编辑路径模板:",
                "编辑路径参数API", JOptionPane.PLAIN_MESSAGE,
                null, null, rule.getPattern());
        if (newPattern != null && !newPattern.trim().isEmpty()
                && !newPattern.trim().equals(rule.getPattern())) {
            markManager.updatePathParamRule(rule.getId(), newPattern.trim());
            rulesTableModel.fireTableDataChanged();
        }
    }

    private void testRule() {
        String url = JOptionPane.showInputDialog(this,
                "输入 URL 测试匹配:",
                "测试路径参数API", JOptionPane.PLAIN_MESSAGE);
        if (url != null && !url.trim().isEmpty()) {
            String canonicalKey = markManager.getKeyGenerator().generate(url.trim());
            JOptionPane.showMessageDialog(this,
                    "规范化 Key: " + canonicalKey,
                    "匹配结果", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    // ================================================================
    // Templates Tab
    // ================================================================

    private JPanel createTemplatesPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new BorderLayout());

        JTable table = new JTable(templatesTableModel);
        theme.styleTable(table);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = table.getSelectedRow();
                    if (row >= 0) {
                        MarkTemplate t = templatesTableModel.getTemplateAt(row);
                        if (t != null) editTemplate(t);
                    }
                }
            }
        });
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton addButton = new JButton("添加");
        JButton editButton = new JButton("编辑");
        JButton deleteButton = new JButton("删除");

        addButton.addActionListener(e -> addTemplate());
        editButton.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                MarkTemplate t = templatesTableModel.getTemplateAt(row);
                if (t != null) editTemplate(t);
            }
        });
        deleteButton.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                String id = templatesTableModel.getTemplateIdAt(row);
                markManager.removeTemplate(id);
                templatesTableModel.fireTableDataChanged();
            }
        });

        buttonPanel.add(addButton);
        buttonPanel.add(editButton);
        buttonPanel.add(deleteButton);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        return panel;
    }

    private void addTemplate() {
        JTextField nameField = new JTextField(25);
        JComboBox<String> colorCombo = new JComboBox<>(
                new String[]{"", "red", "blue", "green", "orange", "yellow", "gray", "pink", "cyan"});
        JTextField noteField = new JTextField(25);
        JTextField sortField = new JTextField("0", 5);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 4, 4, 4);

        gbc.gridy = 0; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("名称:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(nameField, gbc);

        gbc.gridy = 1; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("颜色:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(colorCombo, gbc);

        gbc.gridy = 2; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("默认 Note:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(noteField, gbc);

        gbc.gridy = 3; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("排序:"), gbc);
        gbc.gridx = 1; gbc.weightx = 0;
        form.add(sortField, gbc);

        int result = JOptionPane.showConfirmDialog(this, form,
                "添加标记模板", JOptionPane.OK_CANCEL_OPTION);
        if (result == JOptionPane.OK_OPTION) {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                int sortOrder = 0;
                try { sortOrder = Integer.parseInt(sortField.getText().trim()); } catch (NumberFormatException ignored) {}
                markManager.addTemplate(new MarkTemplate(name,
                        (String) colorCombo.getSelectedItem(), noteField.getText().trim(), sortOrder));
                templatesTableModel.fireTableDataChanged();
            }
        }
    }

    private void editTemplate(MarkTemplate template) {
        JTextField nameField = new JTextField(template.getName(), 25);
        JComboBox<String> colorCombo = new JComboBox<>(
                new String[]{"", "red", "blue", "green", "orange", "yellow", "gray", "pink", "cyan"});
        colorCombo.setSelectedItem(template.getHighlightColor());
        JTextField noteField = new JTextField(template.getDefaultNote(), 25);
        JTextField sortField = new JTextField(String.valueOf(template.getSortOrder()), 5);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 4, 4, 4);

        gbc.gridy = 0; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("名称:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(nameField, gbc);

        gbc.gridy = 1; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("颜色:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(colorCombo, gbc);

        gbc.gridy = 2; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("默认 Note:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        form.add(noteField, gbc);

        gbc.gridy = 3; gbc.gridx = 0; gbc.weightx = 0;
        form.add(new JLabel("排序:"), gbc);
        gbc.gridx = 1; gbc.weightx = 0;
        form.add(sortField, gbc);

        int result = JOptionPane.showConfirmDialog(this, form,
                "编辑标记模板", JOptionPane.OK_CANCEL_OPTION);
        if (result == JOptionPane.OK_OPTION) {
            String newName = nameField.getText().trim();
            if (!newName.isEmpty()) {
                template.setName(newName);
                template.setHighlightColor((String) colorCombo.getSelectedItem());
                template.setDefaultNote(noteField.getText().trim());
                try { template.setSortOrder(Integer.parseInt(sortField.getText().trim())); } catch (NumberFormatException ignored) {}
                templatesTableModel.fireTableDataChanged();
            }
        }
    }

    // ================================================================
    // Domain Filter Tab
    // ================================================================

    private JPanel createDomainsPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));

        // Description
        JLabel desc = new JLabel("配置从 Burp History 导入 API 时的域名范围，为空或 * 匹配所有。");
        desc.setFont(theme.displayFont().deriveFont(Font.PLAIN, Math.max(theme.displayFont().getSize() - 1, 10)));
        panel.add(desc, BorderLayout.NORTH);

        // Center: scope checkbox + domain list
        JPanel centerPanel = new JPanel(new BorderLayout(0, 4));

        JCheckBox scopeCheck = new JCheckBox("仅使用 Burp Scope");
        DomainFilter currentFilter = markManager.getDomainFilter();
        scopeCheck.setSelected(currentFilter.isUseBurpScope());
        centerPanel.add(scopeCheck, BorderLayout.NORTH);

        DefaultListModel<String> listModel = new DefaultListModel<>();
        for (String d : currentFilter.getDomains()) {
            listModel.addElement(d);
        }
        JList<String> domainList = new JList<>(listModel);
        domainList.setFont(theme.displayFont());
        domainList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        domainList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int idx = domainList.getSelectedIndex();
                    if (idx >= 0) {
                        String current = listModel.get(idx);
                        String input = (String) JOptionPane.showInputDialog(panel,
                                "编辑域名：", "编辑域名", JOptionPane.PLAIN_MESSAGE,
                                null, null, current);
                        if (input != null && !input.trim().isEmpty() && !input.trim().equals(current)) {
                            listModel.set(idx, input.trim().toLowerCase());
                            saveDomainConfig(scopeCheck.isSelected(), listModel);
                        }
                    }
                }
            }
        });
        JScrollPane listScroll = new JScrollPane(domainList);
        listScroll.setBorder(BorderFactory.createTitledBorder("自定义域名（一行一个，支持 *.example.com）"));
        centerPanel.add(listScroll, BorderLayout.CENTER);

        panel.add(centerPanel, BorderLayout.CENTER);

        // Buttons
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JButton addBtn = new JButton("添加域名");
        JButton editBtn = new JButton("编辑");
        JButton removeBtn = new JButton("删除选中");

        addBtn.addActionListener(e -> {
            String input = JOptionPane.showInputDialog(panel,
                    "输入域名（如 api.example.com，支持 *.example.com）：",
                    "添加域名", JOptionPane.PLAIN_MESSAGE);
            if (input != null && !input.trim().isEmpty()) {
                listModel.addElement(input.trim().toLowerCase());
                saveDomainConfig(scopeCheck.isSelected(), listModel);
            }
        });
        editBtn.addActionListener(e -> {
            int idx = domainList.getSelectedIndex();
            if (idx >= 0) {
                String current = listModel.get(idx);
                String input = (String) JOptionPane.showInputDialog(panel,
                        "编辑域名：", "编辑域名", JOptionPane.PLAIN_MESSAGE,
                        null, null, current);
                if (input != null && !input.trim().isEmpty() && !input.trim().equals(current)) {
                    listModel.set(idx, input.trim().toLowerCase());
                    saveDomainConfig(scopeCheck.isSelected(), listModel);
                }
            }
        });
        removeBtn.addActionListener(e -> {
            int idx = domainList.getSelectedIndex();
            if (idx >= 0) {
                listModel.remove(idx);
                saveDomainConfig(scopeCheck.isSelected(), listModel);
            }
        });
        scopeCheck.addActionListener(e -> {
            saveDomainConfig(scopeCheck.isSelected(), listModel);
        });

        buttonPanel.add(addBtn);
        buttonPanel.add(editBtn);
        buttonPanel.add(removeBtn);
        panel.add(buttonPanel, BorderLayout.SOUTH);

        return panel;
    }

    private void saveDomainConfig(boolean useBurpScope, DefaultListModel<String> listModel) {
        java.util.List<String> domains = new ArrayList<>();
        for (int i = 0; i < listModel.size(); i++) {
            domains.add(listModel.get(i));
        }
        markManager.setDomainFilter(new DomainFilter(useBurpScope, domains));
    }

    // ================================================================
    // Exclude Extensions Tab
    // ================================================================

    private JPanel createExcludeExtensionsPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));

        JLabel desc = new JLabel("配置排除的文件扩展名，匹配的请求不会显示在列表中，也不会从 History 导入。一行一个，支持 jpg 或 .jpg 格式。");
        desc.setFont(theme.displayFont().deriveFont(Font.PLAIN, Math.max(theme.displayFont().getSize() - 1, 10)));
        panel.add(desc, BorderLayout.NORTH);

        JTextArea textArea = new JTextArea(12, 30);
        textArea.setFont(theme.displayFont());
        for (String ext : markManager.getExcludeExtensions()) {
            textArea.append(ext.startsWith(".") ? ext.substring(1) : ext);
            textArea.append("\n");
        }
        textArea.setCaretPosition(0);
        JScrollPane scrollPane = new JScrollPane(textArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder("扩展名列表"));
        panel.add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JButton resetBtn = new JButton("恢复默认");
        resetBtn.addActionListener(e -> {
            textArea.setText("");
            for (String ext : MarkManager.getDefaultExcludeExtensions()) {
                textArea.append(ext.startsWith(".") ? ext.substring(1) : ext);
                textArea.append("\n");
            }
            saveExcludeConfig(textArea);
        });
        buttonPanel.add(resetBtn);

        JButton applyBtn = new JButton("应用");
        applyBtn.addActionListener(e -> saveExcludeConfig(textArea));
        buttonPanel.add(applyBtn);

        panel.add(buttonPanel, BorderLayout.SOUTH);
        return panel;
    }

    private void saveExcludeConfig(JTextArea textArea) {
        java.util.List<String> exts = new ArrayList<>();
        for (String line : textArea.getText().split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                exts.add(trimmed);
            }
        }
        markManager.setExcludeExtensions(exts);
    }

    // ================================================================
    // Exclude Methods Tab
    // ================================================================

    private JPanel createExcludeMethodsPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));

        JLabel desc = new JLabel("配置排除的 HTTP 请求方法，匹配的请求不会显示在列表中，也不会从 History 导入。一行一个，如 OPTIONS、HEAD、TRACE。");
        desc.setFont(theme.displayFont().deriveFont(Font.PLAIN, Math.max(theme.displayFont().getSize() - 1, 10)));
        panel.add(desc, BorderLayout.NORTH);

        JTextArea textArea = new JTextArea(12, 30);
        textArea.setFont(theme.displayFont());
        for (String m : markManager.getExcludeMethods()) {
            textArea.append(m);
            textArea.append("\n");
        }
        textArea.setCaretPosition(0);
        JScrollPane scrollPane = new JScrollPane(textArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder("请求方法列表"));
        panel.add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JButton resetBtn = new JButton("恢复默认");
        resetBtn.addActionListener(e -> {
            textArea.setText("");
            for (String m : MarkManager.getDefaultExcludeMethods()) {
                textArea.append(m + "\n");
            }
            saveExcludeMethodsConfig(textArea);
        });
        buttonPanel.add(resetBtn);

        JButton applyBtn = new JButton("应用");
        applyBtn.addActionListener(e -> saveExcludeMethodsConfig(textArea));
        buttonPanel.add(applyBtn);

        panel.add(buttonPanel, BorderLayout.SOUTH);
        return panel;
    }

    private void saveExcludeMethodsConfig(JTextArea textArea) {
        java.util.List<String> methods = new ArrayList<>();
        for (String line : textArea.getText().split("\n")) {
            String trimmed = line.trim().toUpperCase();
            if (!trimmed.isEmpty()) {
                methods.add(trimmed);
            }
        }
        markManager.setExcludeMethods(methods);
    }

    // ================================================================
    // Storage Directory Tab
    // ================================================================

    private JPanel createStorageDirPanel(BurpUITheme theme) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.weightx = 1;

        gbc.gridy = 0; gbc.gridx = 0; gbc.gridwidth = 2;
        JLabel title = new JLabel("存储目录配置");
        title.setFont(theme.displayFont().deriveFont(Font.BOLD, 13f));
        panel.add(title, gbc);

        gbc.gridy = 1; gbc.gridwidth = 1; gbc.weightx = 0;
        gbc.insets = new Insets(4, 8, 2, 8);
        panel.add(new JLabel("当前目录:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        JLabel currentPathLabel = new JLabel(storageManager.getStorageDir().toString());
        currentPathLabel.setFont(theme.displayFont());
        panel.add(currentPathLabel, gbc);

        gbc.gridy = 2; gbc.gridx = 0; gbc.weightx = 0;
        gbc.insets = new Insets(8, 8, 2, 8);
        panel.add(new JLabel("新目录:"), gbc);
        gbc.gridx = 1; gbc.weightx = 1;
        JTextField pathField = new JTextField(storageManager.getStorageDir().toString());
        panel.add(pathField, gbc);

        gbc.gridy = 3; gbc.gridx = 0; gbc.gridwidth = 2;
        gbc.insets = new Insets(4, 8, 2, 8);
        gbc.weightx = 0;
        JButton switchBtn = new JButton("切换到新目录并新建会话");
        switchBtn.setToolTipText("切换到新存储目录并创建空白会话，原目录数据不受影响");
        switchBtn.addActionListener(e -> {
            String newPath = pathField.getText().trim();
            if (newPath.isEmpty()) {
                JOptionPane.showMessageDialog(panel, "存储目录不能为空", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                // Save to Burp persistence for future starts
                api.persistence().extensionData().setString("storagePath", newPath);
                // Switch storage manager
                storageManager.switchStorageDir(java.nio.file.Paths.get(newPath));
                // Clear marks, start blank session
                markManager.setCurrentSessionName(null);
                markManager.replaceAllMarks(new java.util.ArrayList<>());
                // Update display
                currentPathLabel.setText(storageManager.getStorageDir().toString());
                JOptionPane.showMessageDialog(panel,
                        "已切换到新存储目录并创建空白会话。\n原目录的数据仍然存在。",
                        "切换成功", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                api.logging().logToError("Failed to switch storage path: " + ex.getMessage());
                JOptionPane.showMessageDialog(panel,
                        "切换存储目录失败: " + ex.getMessage(),
                        "错误", JOptionPane.ERROR_MESSAGE);
            }
        });
        panel.add(switchBtn, gbc);

        gbc.gridy = 4; gbc.gridwidth = 2;
        gbc.insets = new Insets(8, 8, 8, 8);
        JLabel hint = new JLabel("切换后将创建空白会话，原目录的标记数据仍保留。重启 Burp 时自动使用新目录。");
        hint.setFont(theme.displayFont().deriveFont(Font.PLAIN, Math.max(theme.displayFont().getSize() - 1, 10)));
        panel.add(hint, gbc);

        // Push remaining space to bottom
        gbc.gridy = 5; gbc.weighty = 1;
        panel.add(new JPanel(), gbc);

        return panel;
    }

    // ================================================================
    // Rules Table Model
    // ================================================================

    private static class RulesTableModel extends AbstractTableModel {
        private final MarkManager manager;
        private final String[] columns = {"Pattern", "启用"};

        RulesTableModel(MarkManager manager) {
            this.manager = manager;
        }

        @Override
        public int getRowCount() { return manager.getPathParamRules().size(); }

        @Override
        public int getColumnCount() { return columns.length; }

        @Override
        public String getColumnName(int col) { return columns[col]; }

        @Override
        public Object getValueAt(int row, int col) {
            java.util.List<PathParamRule> rules = manager.getPathParamRules();
            if (row >= rules.size()) return null;
            PathParamRule rule = rules.get(row);
            return switch (col) {
                case 0 -> rule.getPattern();
                case 1 -> rule.isEnabled();
                default -> "";
            };
        }

        @Override
        public Class<?> getColumnClass(int col) {
            return col == 1 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int col) {
            return col == 1;
        }

        @Override
        public void setValueAt(Object value, int row, int col) {
            java.util.List<PathParamRule> rules = manager.getPathParamRules();
            if (row >= rules.size()) return;
            if (col == 1) {
                rules.get(row).setEnabled((Boolean) value);
            }
        }

        String getRuleIdAt(int row) {
            java.util.List<PathParamRule> rules = manager.getPathParamRules();
            return (row < rules.size()) ? rules.get(row).getId() : null;
        }
    }

    // ================================================================
    // Templates Table Model
    // ================================================================

    private static class TemplatesTableModel extends AbstractTableModel {
        private final MarkManager manager;
        private final String[] columns = {"名称", "颜色", "默认 Note", "排序"};

        TemplatesTableModel(MarkManager manager) {
            this.manager = manager;
        }

        @Override
        public int getRowCount() { return manager.getTemplates().size(); }

        @Override
        public int getColumnCount() { return columns.length; }

        @Override
        public String getColumnName(int col) { return columns[col]; }

        @Override
        public Object getValueAt(int row, int col) {
            java.util.List<MarkTemplate> templates = manager.getTemplates();
            if (row >= templates.size()) return null;
            MarkTemplate t = templates.get(row);
            return switch (col) {
                case 0 -> t.getName();
                case 1 -> t.getHighlightColor();
                case 2 -> t.getDefaultNote();
                case 3 -> t.getSortOrder();
                default -> "";
            };
        }

        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }

        MarkTemplate getTemplateAt(int row) {
            java.util.List<MarkTemplate> templates = manager.getTemplates();
            return (row < templates.size()) ? templates.get(row) : null;
        }

        String getTemplateIdAt(int row) {
            java.util.List<MarkTemplate> templates = manager.getTemplates();
            return (row < templates.size()) ? templates.get(row).getId() : null;
        }
    }
}
