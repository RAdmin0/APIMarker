package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkKeyValue;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Editable dialog for viewing and modifying a mark's extended dedup config
 * (headers, URL params, body params with alias support).
 */
public class ExtendedConfigDialog extends JDialog {
    private final MontoyaApi api;
    private final Mark mark;
    private final Runnable onSaveCallback;

    private final KeyValueTablePanel headerPanel;
    private final KeyValueTablePanel urlParamPanel;
    private final KeyValueTablePanel bodyParamPanel;
    private final JComboBox<String> bodyParamTypeCombo;

    public ExtendedConfigDialog(Window parent, MontoyaApi api,
                                Mark mark, Runnable onSaveCallback) {
        super(parent, "扩展标记配置", ModalityType.APPLICATION_MODAL);
        this.api = api;
        this.mark = mark;
        this.onSaveCallback = onSaveCallback;

        setLayout(new BorderLayout(8, 8));

        // Content panel with vertical BoxLayout — auto-sizes each section
        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        // Header panel
        headerPanel = new KeyValueTablePanel("请求头规则", "header", new ArrayList<>());
        headerPanel.setItems(mark.getDedupHeaders());
        content.add(headerPanel);

        // URL param panel
        content.add(Box.createVerticalStrut(4));
        urlParamPanel = new KeyValueTablePanel("URL参数规则", "urlParam", new ArrayList<>());
        urlParamPanel.setItems(mark.getDedupUrlParams());
        content.add(urlParamPanel);

        // Body param panel
        content.add(Box.createVerticalStrut(4));
        JPanel bodyContainer = new JPanel(new BorderLayout(4, 2));
        JPanel typePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        typePanel.add(new JLabel("Body类型:"));

        bodyParamPanel = new KeyValueTablePanel("请求体参数规则", "bodyParam", new ArrayList<>());
        bodyParamPanel.setBodyParamType(mark.getBodyParamType());
        bodyParamPanel.setItems(mark.getDedupBodyParams());

        bodyParamTypeCombo = new JComboBox<>(new String[]{"auto", "urlencode", "json", "xml", "from-data", "generic"});
        bodyParamTypeCombo.setSelectedItem(mark.getBodyParamType());
        bodyParamTypeCombo.addActionListener(e -> {
            String type = (String) bodyParamTypeCombo.getSelectedItem();
            bodyParamPanel.setBodyParamType(type != null ? type : "auto");
        });
        typePanel.add(bodyParamTypeCombo);
        bodyContainer.add(typePanel, BorderLayout.NORTH);
        bodyContainer.add(bodyParamPanel, BorderLayout.CENTER);
        content.add(bodyContainer);

        // Wrap content in scroll pane so it expands/shrinks naturally
        JScrollPane scrollPane = new JScrollPane(content);
        scrollPane.setBorder(null);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        // Buttons
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton saveBtn = new JButton("保存");
        JButton cancelBtn = new JButton("取消");
        saveBtn.addActionListener(e -> onSave());
        cancelBtn.addActionListener(e -> dispose());
        btnPanel.add(saveBtn);
        btnPanel.add(cancelBtn);
        add(btnPanel, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(saveBtn);

        // Size: let content determine preferred width, cap height to screen
        pack();
        int maxH = parent != null ? parent.getHeight() - 80 : 700;
        int w = Math.max(getWidth(), 580);
        int h = Math.min(getHeight(), maxH);
        setSize(w, h);
        setLocationRelativeTo(parent);
    }

    private void onSave() {
        try {
            List<MarkKeyValue> headers = headerPanel.getItems();
            List<MarkKeyValue> urlParams = urlParamPanel.getItems();
            List<MarkKeyValue> bodyParams = bodyParamPanel.getItems();
            String bodyType = (String) bodyParamTypeCombo.getSelectedItem();

            mark.setDedupHeaders(headers.isEmpty() ? null : headers);
            mark.setDedupUrlParams(urlParams.isEmpty() ? null : urlParams);
            mark.setDedupBodyParams(bodyParams.isEmpty() ? null : bodyParams);
            mark.setBodyParamType(bodyType != null ? bodyType : "auto");

            api.logging().logToOutput("[ExtendedConfig] Updated extended config for: " + mark.getUrl());

            if (onSaveCallback != null) {
                onSaveCallback.run();
            }
            dispose();
        } catch (Exception e) {
            api.logging().logToError("[ExtendedConfig] Error saving: " + e.getMessage());
            JOptionPane.showMessageDialog(this,
                    "保存失败: " + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
        }
    }
}
