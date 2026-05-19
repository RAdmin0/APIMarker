package com.burpmark.ui;

import com.burpmark.core.MarkManager;
import com.burpmark.model.MarkTemplate;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class FilterBar extends JPanel {
    private final JTextField domainField;
    private final JTextField urlField;
    private final JTextField excludeExtField;
    private final JComboBox<String> typeCombo;
    private final JComboBox<String> colorCombo;
    private final JComboBox<String> storageModeCombo;
    private final JComboBox<String> extendedCombo;
    private final Consumer<Void> onFilterChanged;

    private static final String[] COLORS = {"", "red", "blue", "green", "orange", "yellow", "gray", "pink", "cyan"};

    private static Dimension wrappedPrefSize(Dimension pref, JPanel row, int availWidth) {
        int insetX = row.getInsets().left + row.getInsets().right;
        int aw = availWidth - insetX;
        if (aw >= pref.width) return pref;

        FlowLayout fl = (FlowLayout) row.getLayout();
        int rowW = 0, rowH = 0;
        int h = row.getInsets().top + row.getInsets().bottom;
        boolean first = true;
        for (int j = 0; j < row.getComponentCount(); j++) {
            Component c = row.getComponent(j);
            if (!c.isVisible()) continue;
            Dimension ps = c.getPreferredSize();
            if (!first && rowW + ps.width + fl.getHgap() > aw) {
                h += rowH + fl.getVgap();
                rowW = 0; rowH = 0;
                first = true;
            }
            rowW += (first ? ps.width : ps.width + fl.getHgap());
            rowH = Math.max(rowH, ps.height);
            first = false;
        }
        h += rowH;
        return new Dimension(pref.width, h);
    }

    public FilterBar(MarkManager markManager, Consumer<Void> onFilterChanged) {
        this.onFilterChanged = onFilterChanged;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(1, 2, 1, 2));

        // Helper: creates a FlowLayout panel wrapping a label + component pair,
        // so they always wrap together as a unit when the parent row wraps.
        java.util.function.BiFunction<String, JComponent, JPanel> group = (label, comp) -> {
            JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
            p.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
            p.add(new JLabel(label));
            p.add(comp);
            return p;
        };

        // === Row 0: domain + URL ===
        JPanel row0 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2)) {
            @Override
            public Dimension getPreferredSize() {
                Container p = getParent();
                int pw = (p != null) ? p.getWidth() : 0;
                return wrappedPrefSize(super.getPreferredSize(), this, pw);
            }
        };
        domainField = new JTextField(18);
        domainField.setToolTipText("按域名筛选，如 example.com");
        domainField.getDocument().addDocumentListener(new SimpleDocumentListener(e -> fireFilterChanged()));
        row0.add(group.apply("域名:", domainField));

        urlField = new JTextField(30);
        urlField.setToolTipText("按 API 路径筛选，如 /api/user");
        urlField.getDocument().addDocumentListener(new SimpleDocumentListener(e -> fireFilterChanged()));
        row0.add(group.apply("URL:", urlField));

        add(row0);
        add(Box.createVerticalStrut(2));

        // === Row 1: exclude + type + color + storage + clear ===
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2)) {
            @Override
            public Dimension getPreferredSize() {
                Container p = getParent();
                int pw = (p != null) ? p.getWidth() : 0;
                return wrappedPrefSize(super.getPreferredSize(), this, pw);
            }
        };
        excludeExtField = new JTextField(16);
        excludeExtField.setToolTipText("排除的文件扩展名，逗号分隔，如 .jpg,.png,.css,.js");
        excludeExtField.getDocument().addDocumentListener(new SimpleDocumentListener(e -> fireFilterChanged()));
        row1.add(group.apply("排除扩展:", excludeExtField));

        typeCombo = new JComboBox<>();
        typeCombo.addItem("");
        for (MarkTemplate t : markManager.getTemplates()) {
            typeCombo.addItem(t.getName());
        }
        typeCombo.setEditable(true);
        int maxChars = 0;
        for (MarkTemplate t : markManager.getTemplates()) {
            if (t.getName().length() > maxChars) maxChars = t.getName().length();
        }
        typeCombo.setPreferredSize(new Dimension(
                Math.max(maxChars * 14 + 40, 80), typeCombo.getPreferredSize().height));
        typeCombo.addActionListener(e -> fireFilterChanged());
        row1.add(group.apply("类型:", typeCombo));

        colorCombo = new JComboBox<>(COLORS);
        colorCombo.setEditable(true);
        colorCombo.addActionListener(e -> fireFilterChanged());
        row1.add(group.apply("颜色:", colorCombo));

        storageModeCombo = new JComboBox<>(new String[]{"", "Full", "Light"});
        storageModeCombo.addActionListener(e -> fireFilterChanged());
        row1.add(group.apply("存储模式:", storageModeCombo));

        extendedCombo = new JComboBox<>(new String[]{"", "Yes", "No"});
        extendedCombo.addActionListener(e -> fireFilterChanged());
        row1.add(group.apply("扩展:", extendedCombo));

        JButton clearButton = new JButton("清除筛选");
        clearButton.addActionListener(e -> clearFilters());
        row1.add(clearButton);

        add(row1);

        addComponentListener(new java.awt.event.ComponentAdapter() {
            private int prevWidth = -1;
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                int w = getWidth();
                if (w != prevWidth && prevWidth > 0) {
                    row0.invalidate();
                    row1.invalidate();
                    revalidate();
                }
                prevWidth = w;
            }
        });
    }

    public String getDomainFilter() {
        return domainField.getText().trim();
    }

    public String getUrlFilter() {
        return urlField.getText().trim();
    }

    public List<String> getExcludeExtensions() {
        String text = excludeExtField.getText().trim();
        if (text.isEmpty()) return new ArrayList<>();
        List<String> exts = new ArrayList<>();
        for (String s : text.split(",")) {
            String ext = s.trim().toLowerCase();
            if (!ext.isEmpty()) {
                if (!ext.startsWith(".")) ext = "." + ext;
                exts.add(ext);
            }
        }
        return exts;
    }

    public String getTypeFilter() {
        Object selected = typeCombo.getSelectedItem();
        return selected != null ? selected.toString().trim() : "";
    }

    public String getColorFilter() {
        Object selected = colorCombo.getSelectedItem();
        return selected != null ? selected.toString().trim() : "";
    }

    public String getStorageModeFilter() {
        Object selected = storageModeCombo.getSelectedItem();
        return selected != null ? selected.toString().trim() : "";
    }

    public String getExtendedFilter() {
        Object selected = extendedCombo.getSelectedItem();
        return selected != null ? selected.toString().trim() : "";
    }

    private void clearFilters() {
        domainField.setText("");
        urlField.setText("");
        excludeExtField.setText("");
        typeCombo.setSelectedItem("");
        colorCombo.setSelectedItem("");
        storageModeCombo.setSelectedItem("");
        extendedCombo.setSelectedItem("");
    }

    public void refreshTemplates(MarkManager markManager) {
        Object selected = typeCombo.getSelectedItem();
        typeCombo.removeAllItems();
        typeCombo.addItem("");
        for (MarkTemplate t : markManager.getTemplates()) {
            typeCombo.addItem(t.getName());
        }
        if (selected != null) {
            typeCombo.setSelectedItem(selected);
        }
    }

    public void syncExcludeExtensions(MarkManager markManager) {
        StringBuilder sb = new StringBuilder();
        for (String ext : markManager.getExcludeExtensions()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(ext);
        }
        excludeExtField.setText(sb.toString());
    }

    private void fireFilterChanged() {
        if (onFilterChanged != null) {
            onFilterChanged.accept(null);
        }
    }

    private static class SimpleDocumentListener implements javax.swing.event.DocumentListener {
        private final Consumer<javax.swing.event.DocumentEvent> consumer;

        SimpleDocumentListener(Consumer<javax.swing.event.DocumentEvent> consumer) {
            this.consumer = consumer;
        }

        @Override
        public void insertUpdate(javax.swing.event.DocumentEvent e) { consumer.accept(e); }
        @Override
        public void removeUpdate(javax.swing.event.DocumentEvent e) { consumer.accept(e); }
        @Override
        public void changedUpdate(javax.swing.event.DocumentEvent e) { consumer.accept(e); }
    }
}
