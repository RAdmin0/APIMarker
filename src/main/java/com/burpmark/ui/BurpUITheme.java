package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.ui.Theme;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;

/**
 * 统一的 Burp UI 主题工具，集中管理字体、颜色、表格样式。
 * 所有界面组件统一通过此类获取 Burp 当前主题的样式配置，
 * 避免重复代码和不一致的显示效果。
 */
public class BurpUITheme {
    private final Font displayFont;
    private final Color tableBg;
    private final Color tableAlt;
    private final Color tableFg;

    public BurpUITheme(MontoyaApi api) {
        boolean isDark = api.userInterface().currentTheme() == Theme.DARK;
        this.displayFont = api.userInterface().currentDisplayFont();
        this.tableBg = isDark ? new Color(0x3C3F41) : Color.WHITE;
        this.tableAlt = isDark ? new Color(0x323234) : new Color(245, 245, 245);
        this.tableFg = isDark ? new Color(0xBBBBBB) : Color.BLACK;
    }

    public Font displayFont() {
        return displayFont;
    }

    public Color tableBg() {
        return tableBg;
    }

    public Color tableAlt() {
        return tableAlt;
    }

    public Color tableFg() {
        return tableFg;
    }

    /**
     * 对指定 JTable 应用统一的 Burp 主题样式：
     * 字体、行高、隐藏网格线、交替行颜色。
     */
    public void styleTable(JTable table) {
        table.setFont(displayFont);
        table.getTableHeader().setFont(displayFont.deriveFont(Font.BOLD));
        table.setRowHeight(Math.max(displayFont.getSize() + 10, 22));
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setBackground(tableBg);
        table.setForeground(tableFg);

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value,
                                                           boolean isSelected, boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, col);
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? tableBg : tableAlt);
                    c.setForeground(tableFg);
                }
                return c;
            }
        });
    }
}
