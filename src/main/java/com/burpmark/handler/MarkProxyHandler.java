package com.burpmark.handler;

import burp.api.montoya.core.Annotations;
import burp.api.montoya.core.HighlightColor;
import burp.api.montoya.proxy.http.InterceptedRequest;
import burp.api.montoya.proxy.http.ProxyRequestHandler;
import burp.api.montoya.proxy.http.ProxyRequestReceivedAction;
import com.burpmark.core.MarkManager;
import com.burpmark.model.Mark;

public class MarkProxyHandler implements ProxyRequestHandler {
    private final MarkManager markManager;

    public MarkProxyHandler(MarkManager markManager) {
        this.markManager = markManager;
    }

    @Override
    public ProxyRequestReceivedAction handleRequestReceived(InterceptedRequest request) {
        String url = request.url();
        String method = request.method();
        String canonicalKey = markManager.getKeyGenerator().generate(url);
        byte[] requestBytes = request.toByteArray().getBytes();

        Mark existingMark = markManager.findMatchingMark(url, method, canonicalKey, requestBytes);
        if (existingMark == null) {
            return ProxyRequestReceivedAction.continueWith(request);
        }

        HighlightColor color = parseHighlightColor(existingMark.getHighlightColor());
        String note = existingMark.getNote();

        Annotations annotations = request.annotations();
        if (color != null) {
            annotations.setHighlightColor(color);
        }
        if (note != null && !note.isEmpty()) {
            annotations.setNotes(MarkManager.mergeAnnotationNote(note, annotations.notes()));
        }

        return ProxyRequestReceivedAction.continueWith(request, annotations);
    }

    @Override
    public burp.api.montoya.proxy.http.ProxyRequestToBeSentAction handleRequestToBeSent(InterceptedRequest request) {
        return burp.api.montoya.proxy.http.ProxyRequestToBeSentAction.continueWith(request);
    }

    private HighlightColor parseHighlightColor(String colorName) {
        if (colorName == null || colorName.isEmpty()) return null;
        return switch (colorName.toLowerCase()) {
            case "red" -> HighlightColor.RED;
            case "orange" -> HighlightColor.ORANGE;
            case "yellow" -> HighlightColor.YELLOW;
            case "green" -> HighlightColor.GREEN;
            case "cyan" -> HighlightColor.CYAN;
            case "blue" -> HighlightColor.BLUE;
            case "pink" -> HighlightColor.PINK;
            case "magenta" -> HighlightColor.MAGENTA;
            case "gray" -> HighlightColor.GRAY;
            default -> null;
        };
    }
}
