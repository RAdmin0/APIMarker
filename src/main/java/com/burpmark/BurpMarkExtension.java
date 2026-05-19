package com.burpmark;

import burp.api.montoya.BurpExtension;
import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.Registration;
import com.burpmark.core.MarkManager;
import com.burpmark.handler.ContextMenuProvider;
import com.burpmark.handler.MarkProxyHandler;
import com.burpmark.storage.MarkStorageManager;
import com.burpmark.storage.StartupManager;
import com.burpmark.ui.MarkSuiteTab;

import javax.swing.SwingUtilities;

public class BurpMarkExtension implements BurpExtension {
    private MontoyaApi api;
    private MarkManager markManager;
    private MarkStorageManager storageManager;
    private StartupManager startupManager;
    private MarkSuiteTab markSuiteTab;

    private final java.util.List<Registration> registrations = new java.util.ArrayList<>();

    private static String resolveStoragePath(MontoyaApi api) {
        // Try custom path from Burp persistence first
        String customPath = api.persistence().extensionData().getString("storagePath");
        if (customPath != null && !customPath.isEmpty()) {
            return customPath;
        }
        return System.getProperty("user.home") + "/.burpmark";
    }

    @Override
    public void initialize(MontoyaApi montoyaApi) {
        try {
            this.api = montoyaApi;
            api.extension().setName("API Mark Manager");

            // Core
            markManager = new MarkManager();

            // Storage — load custom path from persistence before creating storage manager
            String storagePath = resolveStoragePath(api);
            storageManager = new MarkStorageManager(storagePath);
            startupManager = new StartupManager(api, markManager, storageManager);
            startupManager.setOnLoadCallback(() -> {
                if (markSuiteTab != null) {
                    SwingUtilities.invokeLater(markSuiteTab::refreshTable);
                }
            });

            // Register main suite tab
            markSuiteTab = new MarkSuiteTab(api, markManager, storageManager);
            registrations.add(api.userInterface().registerSuiteTab("API Mark Manager", markSuiteTab));

            // Register context menu
            ContextMenuProvider menuProvider = new ContextMenuProvider(api, markManager);
            menuProvider.setMarkSuiteTab(markSuiteTab);
            registrations.add(api.userInterface().registerContextMenuItemsProvider(menuProvider));

            // Register proxy handler
            MarkProxyHandler proxyHandler = new MarkProxyHandler(markManager);
            registrations.add(api.proxy().registerRequestHandler(proxyHandler));

            // Register unload handler
            registrations.add(api.extension().registerUnloadingHandler(this::extensionUnloaded));

            // Initialize session — load current.json.gz silently, no dialog
            startupManager.initializeSession();

            // Auto-save on every data change (direct synchronous save).
            // Set AFTER initializeSession so loadGlobalConfigs / loadCurrentSession
            // don't trigger redundant saves during startup.
            markManager.setChangeListener(() -> {
                try {
                    startupManager.saveSessionSnapshot();
                } catch (Exception e) {
                    api.logging().logToError("Auto-save error: " + e.getMessage());
                }
            });

            api.logging().logToOutput("API Mark Manager loaded successfully");

        } catch (Throwable t) {
            if (api != null) {
                api.logging().logToError("API Mark Manager initialization failed: " + t.getMessage());
            }
            t.printStackTrace();
        }
    }

    private void extensionUnloaded() {
        // Save final state
        if (startupManager != null) {
            try {
                startupManager.saveSessionSnapshot();
            } catch (Exception e) {
                api.logging().logToError("Error on final save: " + e.getMessage());
            }
        }

        // Deregister all handlers
        for (Registration reg : registrations) {
            reg.deregister();
        }
        registrations.clear();

        api.logging().logToOutput("API Mark Manager unloaded");
    }
}
