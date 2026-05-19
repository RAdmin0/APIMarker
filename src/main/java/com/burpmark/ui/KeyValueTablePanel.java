package com.burpmark.ui;

import burp.api.montoya.http.message.HttpRequestResponse;
import com.burpmark.core.MarkManager;
import com.burpmark.model.MarkKeyValue;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * A reusable panel with a key-value table for configuring header/param dedup.
 * Supports auto-fill from selected requests. For bodyParam, includes an Alias column.
 */
public class KeyValueTablePanel extends JPanel {
    private final KeyValueTableModel tableModel;
    private final JTable table;
    private final String configType; // "header", "urlParam", "bodyParam"
    private final List<HttpRequestResponse> selectedItems;
    private String bodyParamType = "auto";
    private final JLabel hintLabel;
    private Runnable customAutoFillAction;
    private JButton addBtn, removeBtn, autoFillBtn;
    private boolean markingEnabled = true;

    /**
     * Enables or disables parameter marking (table editing + buttons).
     */
    public void setMarkingEnabled(boolean enabled) {
        this.markingEnabled = enabled;
        tableModel.setEditable(enabled);
        table.setEnabled(enabled);
        if (addBtn != null) addBtn.setEnabled(enabled);
        if (removeBtn != null) removeBtn.setEnabled(enabled);
        if (autoFillBtn != null) autoFillBtn.setEnabled(enabled);
    }

    /**
     * Replaces the default auto-fill button action with a custom action.
     * Used by MarkDialog for multi-request auto-extraction grouping.
     */
    public void setCustomAutoFillAction(Runnable action) {
        this.customAutoFillAction = action;
    }

    public KeyValueTablePanel(String title, String configType, List<HttpRequestResponse> selectedItems) {
        this.configType = configType;
        this.selectedItems = selectedItems;

        setLayout(new BorderLayout(4, 4));
        setBorder(BorderFactory.createTitledBorder(title));

        boolean hasAlias = "bodyParam".equals(configType);
        tableModel = new KeyValueTableModel(hasAlias);
        table = new JTable(tableModel);

        // Column widths
        table.getColumnModel().getColumn(0).setPreferredWidth(hasAlias ? 120 : 150);
        table.getColumnModel().getColumn(1).setPreferredWidth(200);
        if (hasAlias) {
            table.getColumnModel().getColumn(2).setPreferredWidth(100);
            table.getColumnModel().getColumn(0).setHeaderValue("Key (表达式)");
            table.getColumnModel().getColumn(2).setHeaderValue("Alias");
        }

        table.setFillsViewportHeight(true);
        table.setRowHeight(Math.max(table.getRowHeight(), 24));

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(450, 120));
        add(scrollPane, BorderLayout.CENTER);

        // Button panel
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        addBtn = new JButton("添加");
        addBtn.addActionListener(e -> addRow());
        btnPanel.add(addBtn);

        removeBtn = new JButton("删除选中");
        removeBtn.addActionListener(e -> removeSelectedRows());
        btnPanel.add(removeBtn);

        autoFillBtn = new JButton("自动填充");
        autoFillBtn.setToolTipText("从选中的请求中提取值填充当前行");
        autoFillBtn.addActionListener(e -> {
            if (customAutoFillAction != null) {
                customAutoFillAction.run();
            } else {
                autoFillFromRequests();
            }
        });
        btnPanel.add(autoFillBtn);

        add(btnPanel, BorderLayout.SOUTH);

        // Hint label — only for bodyParam config
        if ("bodyParam".equals(configType)) {
            hintLabel = new JLabel("");
            hintLabel.setFont(hintLabel.getFont().deriveFont(hintLabel.getFont().getSize() - 2f));
            hintLabel.setForeground(Color.GRAY);
            add(hintLabel, BorderLayout.NORTH);
        } else {
            hintLabel = null;
        }
    }

    /**
     * Sets the body parameter type (auto/urlencode/json/xml/from-data).
     * Updates the hint text accordingly.
     */
    public void setBodyParamType(String type) {
        this.bodyParamType = (type != null) ? type : "auto";
        if (hintLabel != null) {
            String hint = switch (this.bodyParamType) {
                case "json" -> "JSON Path 语法: $.user.name, $[0].events[0].event(根数组), $.items[*].id";
                case "xml" -> "XPath 语法: /root/user/name, //name/text() → 纯文本, //name → XML片段";
                case "generic" -> "通用文本匹配: Body 包含 Key(及可选 Value)即匹配，不区分大小写";
                default -> "";
            };
            hintLabel.setText(hint);
            hintLabel.setVisible(!hint.isEmpty());
        }
    }

    public void setItems(List<MarkKeyValue> items) {
        tableModel.setItems(items);
    }

    public List<MarkKeyValue> getItems() {
        return tableModel.getItems();
    }

    public void addRow() {
        tableModel.addRow("", "", "");
        int lastRow = tableModel.getRowCount() - 1;
        table.setRowSelectionInterval(lastRow, lastRow);
        table.editCellAt(lastRow, 0);
        table.requestFocus();
    }

    public void removeSelectedRows() {
        int[] selectedRows = table.getSelectedRows();
        for (int i = selectedRows.length - 1; i >= 0; i--) {
            tableModel.removeRow(selectedRows[i]);
        }
    }

    /**
     * Auto-fill values: for each selected row's key, collect unique values
     * from all selected requests and set them (comma-separated if multiple).
     * Only fills the Value column (index 1), not Key or Alias.
     */
    public void autoFillFromRequests() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            for (int i = 0; i < tableModel.getRowCount(); i++) {
                String key = (String) tableModel.getValueAt(i, 0);
                String val = (String) tableModel.getValueAt(i, 1);
                if (key != null && !key.trim().isEmpty() && (val == null || val.isEmpty())) {
                    String filled = collectValuesFromRequests(key.trim());
                    tableModel.setValueAt(filled, i, 1);
                }
            }
            return;
        }
        for (int row : selectedRows) {
            String key = (String) tableModel.getValueAt(row, 0);
            if (key != null && !key.trim().isEmpty()) {
                String filled = collectValuesFromRequests(key.trim());
                tableModel.setValueAt(filled, row, 1);
            }
        }
    }

    /**
     * Collects unique values for a given header/param key across all selected requests.
     */
    private String collectValuesFromRequests(String key) {
        java.util.Set<String> uniqueValues = new java.util.LinkedHashSet<>();
        for (HttpRequestResponse item : selectedItems) {
            if (item.request() == null) continue;
            String value = extractValueFromRequest(item, key);
            if (value != null && !value.isEmpty()) {
                uniqueValues.add(value);
            }
        }
        if (uniqueValues.isEmpty()) return "";
        return String.join(", ", uniqueValues);
    }

    private String extractValueFromRequest(HttpRequestResponse item, String key) {
        try {
            byte[] rawBytes = item.request().toByteArray().getBytes();
            String url = item.request().url();

            switch (configType) {
                case "header":
                    return MarkManager.parseRequestHeaders(rawBytes).get(key);
                case "urlParam":
                    return MarkManager.parseUrlParams(url).get(key);
                case "bodyParam":
                    return MarkManager.resolveBodyParam(rawBytes, key, bodyParamType);
            }
        } catch (Exception ignored) {}
        return null;
    }

    // ================================================================
    // Table Model
    // ================================================================

    private static class KeyValueTableModel extends AbstractTableModel {
        private final boolean hasAlias;
        private String[] columns;
        private final List<MarkKeyValue> items = new ArrayList<>();
        private boolean editable = true;

        KeyValueTableModel(boolean hasAlias) {
            this.hasAlias = hasAlias;
            this.columns = hasAlias ? new String[]{"Key", "Value", "Alias"} : new String[]{"Key", "Value"};
        }

        void setEditable(boolean e) { this.editable = e; }


        @Override
        public int getRowCount() { return items.size(); }

        @Override
        public int getColumnCount() { return columns.length; }

        @Override
        public String getColumnName(int col) { return columns[col]; }

        @Override
        public Object getValueAt(int row, int col) {
            MarkKeyValue kv = items.get(row);
            return switch (col) {
                case 0 -> kv.getKey();
                case 1 -> kv.getValue();
                case 2 -> kv.getAlias();
                default -> "";
            };
        }

        @Override
        public void setValueAt(Object value, int row, int col) {
            MarkKeyValue kv = items.get(row);
            String str = (value != null) ? value.toString() : "";
            switch (col) {
                case 0 -> kv.setKey(str);
                case 1 -> kv.setValue(str);
                case 2 -> kv.setAlias(str.isEmpty() ? null : str);
            }
            fireTableCellUpdated(row, col);
        }

        @Override
        public boolean isCellEditable(int row, int col) { return this.editable; }

        public void setItems(List<MarkKeyValue> newItems) {
            items.clear();
            if (newItems != null) {
                for (MarkKeyValue kv : newItems) {
                    items.add(kv.copy());
                }
            }
            fireTableDataChanged();
        }

        public List<MarkKeyValue> getItems() {
            List<MarkKeyValue> result = new ArrayList<>();
            for (MarkKeyValue kv : items) {
                if (kv.getKey() != null && !kv.getKey().trim().isEmpty()) {
                    result.add(kv);
                }
            }
            return result;
        }

        public void addRow(String key, String value, String alias) {
            items.add(new MarkKeyValue(key, value, alias));
            fireTableRowsInserted(items.size() - 1, items.size() - 1);
        }

        public void removeRow(int row) {
            if (row >= 0 && row < items.size()) {
                items.remove(row);
                fireTableRowsDeleted(row, row);
            }
        }
    }
}
