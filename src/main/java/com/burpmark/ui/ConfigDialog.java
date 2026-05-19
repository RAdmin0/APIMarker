package com.burpmark.ui;

import burp.api.montoya.MontoyaApi;
import com.burpmark.core.MarkManager;
import com.burpmark.storage.MarkStorageManager;

import javax.swing.*;
import java.awt.*;

public class ConfigDialog extends JDialog {

    public ConfigDialog(Window owner, MontoyaApi api, MarkManager markManager, MarkStorageManager storageManager) {
        super(owner, "配置管理", ModalityType.APPLICATION_MODAL);

        ConfigPanel configPanel = new ConfigPanel(api, markManager, storageManager);
        add(configPanel, BorderLayout.CENTER);

        // Close button at bottom
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton closeButton = new JButton("关闭");
        closeButton.addActionListener(e -> dispose());
        bottomPanel.add(closeButton);
        add(bottomPanel, BorderLayout.SOUTH);

        // Size: 55% of screen width, 65% of screen height
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        Rectangle bounds = ge.getDefaultScreenDevice().getDefaultConfiguration().getBounds();
        int w = (int) (bounds.width * 0.55);
        int h = (int) (bounds.height * 0.65);
        setPreferredSize(new Dimension(w, h));
        pack();
        setLocationRelativeTo(owner);
        setMinimumSize(new Dimension(500, 350));
    }
}
