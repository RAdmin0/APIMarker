package com.burpmark.storage;

import burp.api.montoya.MontoyaApi;
import com.burpmark.core.MarkManager;
import com.burpmark.model.PathParamRule;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkTemplate;
import com.burpmark.model.DomainFilter;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.List;

public class StartupManager {
    private final MontoyaApi api;
    private final MarkManager markManager;
    private final MarkStorageManager storageManager;
    private Runnable onLoadCallback;

    public StartupManager(MontoyaApi api, MarkManager markManager, MarkStorageManager storageManager) {
        this.api = api;
        this.markManager = markManager;
        this.storageManager = storageManager;
    }

    public void setOnLoadCallback(Runnable callback) {
        this.onLoadCallback = callback;
    }

    /**
     * Called once at extension startup. Loads global configs and the
     * current session (current.json.gz) silently — no dialog.
     */
    public void initializeSession() {
        // Load global configs first (exclude extensions, templates, etc.)
        loadGlobalConfigs();

        // Load current session (transparent crash-recovery file)
        loadCurrentSession();

        // Save current state to ensure current.json.gz exists
        // (important for first-time startup)
        saveSessionSnapshot();
    }

    /**
     * Loads global configs on startup (always loaded, not tied to sessions).
     */
    private void loadGlobalConfigs() {
        List<String> exts = storageManager.loadExcludeExtensions();
        if (exts != null) {
            markManager.setExcludeExtensions(exts);
        }

        List<String> methods = storageManager.loadExcludeMethods();
        if (methods != null) {
            markManager.setExcludeMethods(methods);
        }

        try {
            List<MarkTemplate> templates = storageManager.loadTemplates();
            if (!templates.isEmpty()) {
                markManager.setTemplates(templates);
            }
        } catch (IOException e) {
            api.logging().logToError("Error loading templates: " + e.getMessage());
        }
    }

    /**
     * Loads the current session from current.json.gz.
     * Falls back to legacy last-session.json.gz if current doesn't exist.
     */
    private void loadCurrentSession() {
        try {
            List<Mark> marks = storageManager.loadCurrentSession();
            if (!marks.isEmpty()) {
                markManager.replaceAllMarks(marks);
                api.logging().logToOutput("Restored current session: " + marks.size() + " marks");
            } else {
                api.logging().logToOutput("No current session found, starting fresh");
            }

            List<PathParamRule> rules = storageManager.loadRules();
            if (!rules.isEmpty()) {
                markManager.setPathParamRules(rules);
            }

            markManager.setDomainFilter(storageManager.loadDomainFilter());
        } catch (IOException e) {
            api.logging().logToError("Error loading current session: " + e.getMessage());
        }

        if (onLoadCallback != null) {
            SwingUtilities.invokeLater(onLoadCallback);
        }
    }

    /**
     * Saves current session + all configs to disk.
     * Only writes current.json.gz (the transparent auto-save file).
     * Does NOT write to sessions/ — that's only done on explicit "保存会话".
     */
    public void saveSessionSnapshot() {
        try {
            MarkStorageManager mgr = storageManager;
            mgr.saveCurrentSession(markManager.getMarks());
            mgr.saveRules(markManager.getPathParamRules());
            mgr.saveTemplates(markManager.getTemplates());
            mgr.saveDomainFilter(markManager.getDomainFilter());
            mgr.saveExcludeExtensions(markManager.getExcludeExtensions());
            mgr.saveExcludeMethods(markManager.getExcludeMethods());
        } catch (IOException e) {
            api.logging().logToError("Error saving session: " + e.getMessage());
        }
    }
}
