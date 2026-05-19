package com.burpmark.handler;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.http.message.HttpRequestResponse;
import burp.api.montoya.ui.contextmenu.ContextMenuEvent;
import burp.api.montoya.ui.contextmenu.ContextMenuItemsProvider;
import com.burpmark.core.MarkManager;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkStorageType;
import com.burpmark.model.MarkTemplate;
import com.burpmark.ui.MarkDialog;
import com.burpmark.ui.MarkSuiteTab;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;


public class ContextMenuProvider implements ContextMenuItemsProvider {
    private final MontoyaApi api;
    private final MarkManager markManager;
    private MarkSuiteTab markSuiteTab;

    public ContextMenuProvider(MontoyaApi api, MarkManager markManager) {
        this.api = api;
        this.markManager = markManager;
    }

    public void setMarkSuiteTab(MarkSuiteTab tab) {
        this.markSuiteTab = tab;
    }

    @Override
    public List<Component> provideMenuItems(ContextMenuEvent event) {
        List<Component> menuItems = new ArrayList<>();

        try {
            // Collect request/response from both list selection and editor context (Repeater/Intruder)
            List<HttpRequestResponse> selected = new ArrayList<>();
            if (event.selectedRequestResponses() != null) {
                selected.addAll(event.selectedRequestResponses());
            }
            if (event.messageEditorRequestResponse().isPresent()) {
                selected.add(event.messageEditorRequestResponse().get().requestResponse());
            }
            if (selected.isEmpty()) {
                return menuItems;
            }

            api.logging().logToOutput("[ContextMenu] Invocation type: " + event.invocationType()
                    + ", selected: " + selected.size() + " items");

            // Template items
            List<MarkTemplate> templates = markManager.getTemplates();
            for (MarkTemplate template : templates) {
                JMenuItem item = new JMenuItem("标记为" + template.getName());
                item.addActionListener(e -> directMark(selected, template.getName()));
                menuItems.add(item);
            }

            menuItems.add(new JSeparator());

            JMenuItem customMarkItem = new JMenuItem("自定义标记...");
            customMarkItem.addActionListener(e -> showMarkDialog(event, selected));
            menuItems.add(customMarkItem);

        } catch (Exception e) {
            api.logging().logToError("[ContextMenu] Error building menu: " + e.getMessage());
            e.printStackTrace();
        }

        return menuItems;
    }

    private void directMark(List<HttpRequestResponse> selected, String markType) {
        try {
            MarkTemplate template = null;
            for (MarkTemplate t : markManager.getTemplates()) {
                if (t.getName().equals(markType)) {
                    template = t;
                    break;
                }
            }

            String color = (template != null) ? template.getHighlightColor() : "";
            String note = (template != null) ? template.getDefaultNote() : "";
            boolean saveData = markManager.getDefaultStorageType() == MarkStorageType.FULL;

            for (HttpRequestResponse reqResp : selected) {
                if (reqResp.request() == null) continue;

                String url = reqResp.request().url();
                String method = reqResp.request().method();
                byte[] rawBytes = reqResp.request().toByteArray().getBytes();
                int originalHash = java.util.Arrays.hashCode(rawBytes);
                byte[] reqBytes = saveData ? rawBytes : MarkManager.sanitizeRequestBody(rawBytes);
                byte[] respBytes;
                if (reqResp.response() != null) {
                    byte[] rawResp = reqResp.response().toByteArray().getBytes();
                    respBytes = saveData ? rawResp : MarkManager.truncateResponseBody(rawResp, 2000);
                } else {
                    respBytes = null;
                }

                Mark mark = markManager.addMark(url, markType, color, note,
                        method, reqBytes, respBytes, true);
                mark.setRequestHash(originalHash);
                mark.setStorageType(saveData ? MarkStorageType.FULL : MarkStorageType.LIGHT);

                try {
                    if (!color.isEmpty()) {
                        reqResp.annotations().setHighlightColor(
                                burp.api.montoya.core.HighlightColor.highlightColor(color));
                    }
                    if (!note.isEmpty()) {
                        String merged = MarkManager.mergeAnnotationNote(note, reqResp.annotations().notes());
                        reqResp.annotations().setNotes(merged);
                    }
                } catch (Exception ignored) {
                }
            }

            api.logging().logToOutput("[ContextMenu] Marked " + selected.size() + " items as " + markType);
            if (markSuiteTab != null) {
                SwingUtilities.invokeLater(markSuiteTab::refreshTable);
                // Auto-scan history to apply this mark to matching requests
                markSuiteTab.scanHistoryAndApplyAnnotations();
            }
        } catch (Exception e) {
            api.logging().logToError("[ContextMenu] Error direct marking: " + e.getMessage());
        }
    }

    private MarkTemplate getTemplateByName(String name) {
        for (MarkTemplate t : markManager.getTemplates()) {
            if (t.getName().equals(name)) return t;
        }
        return null;
    }

    private void showMarkDialog(ContextMenuEvent event, List<HttpRequestResponse> selected) {
        try {
            Window parent = null;
            try {
                Component frame = api.userInterface().swingUtils().suiteFrame();
                if (frame != null) {
                    parent = SwingUtilities.getWindowAncestor(frame);
                }
            } catch (Exception e) {
                api.logging().logToError("[ContextMenu] Could not get parent window: " + e.getMessage());
            }

            MarkDialog.showOrCreate(parent, api, markManager, selected, () -> {
                refreshTab();
                if (markSuiteTab != null) {
                    markSuiteTab.scanHistoryAndApplyAnnotations();
                }
            });
        } catch (Exception e) {
            api.logging().logToError("[ContextMenu] Error showing mark dialog: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void refreshTab() {
        if (markSuiteTab != null) {
            SwingUtilities.invokeLater(markSuiteTab::refreshTable);
        }
    }
}
