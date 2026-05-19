package com.burpmark.ui;

import com.burpmark.model.Mark;

import javax.swing.table.AbstractTableModel;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class MarkTableModel extends AbstractTableModel {
    private final String[] columns = {"#", "Method", "域名", "模式URL", "URL",
            "标记类型", "颜色", "存储模式",
            "扩展", "Header标记", "URL参数标记", "Body参数标记",
            "Note", "时间"};
    private final List<Mark> marks = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    @Override
    public int getRowCount() {
        return marks.size();
    }

    @Override
    public int getColumnCount() {
        return columns.length;
    }

    @Override
    public String getColumnName(int column) {
        return columns[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == 0 ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Mark mark = marks.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> mark.getSequenceNumber();
            case 1 -> mark.getMethod();
            case 2 -> extractDomain(mark.getUrl());
            case 3 -> mark.getCanonicalKey();
            case 4 -> mark.getUrl();
            case 5 -> mark.getMarkType();
            case 6 -> mark.getHighlightColor();
            case 7 -> mark.getStorageType() == com.burpmark.model.MarkStorageType.FULL ? "Full" : "Light";
            case 8 -> mark.isExtended() ? "●" : "";
            case 9 -> mark.getDedupHeadersDisplay();
            case 10 -> mark.getDedupUrlParamsDisplay();
            case 11 -> mark.getDedupBodyParamsDisplay();
            case 12 -> mark.getNote();
            case 13 -> dateFormat.format(new Date(mark.getCreateTime()));
            default -> "";
        };
    }

    private String extractDomain(String url) {
        try {
            String s = url.toLowerCase();
            int start = s.indexOf("://");
            if (start == -1) start = 0;
            else start += 3;

            int end = s.indexOf('/', start);
            if (end == -1) end = s.length();

            int port = s.indexOf(':', start);
            if (port != -1 && port < end) end = port;

            return s.substring(start, end);
        } catch (Exception e) {
            return url;
        }
    }

    public Mark getMarkAt(int row) {
        if (row >= 0 && row < marks.size()) {
            return marks.get(row);
        }
        return null;
    }

    public List<Mark> getMarks() {
        return marks;
    }

    public void setMarks(List<Mark> newMarks) {
        marks.clear();
        marks.addAll(newMarks);
        fireTableDataChanged();
    }

    public void addMark(Mark mark) {
        marks.add(0, mark);
        fireTableRowsInserted(0, 0);
    }

    public void removeMark(int row) {
        if (row >= 0 && row < marks.size()) {
            marks.remove(row);
            fireTableRowsDeleted(row, row);
        }
    }
}
