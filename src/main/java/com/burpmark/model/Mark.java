package com.burpmark.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Mark {
    private String id;
    private String markType;
    private String highlightColor;
    private String note;
    private String method;
    private String url;
    private String canonicalKey;
    private int requestHash;
    private byte[] requestBytes;
    private byte[] responseBytes;
    private MarkStorageType storageType;
    private long createTime;
    private boolean manual;

    // Optional dedup extras: headers and parameters for fine-grained dedup
    private List<MarkKeyValue> dedupHeaders;
    private List<MarkKeyValue> dedupUrlParams;
    private List<MarkKeyValue> dedupBodyParams;

    // Body parameter parsing type: "auto", "urlencode", "json", "xml", "from-data"
    private String bodyParamType = "auto";

    public Mark() {
        // Jackson deserialization
    }

    public Mark(String markType, String highlightColor, String note, String method,
                String url, String canonicalKey, byte[] requestBytes, byte[] responseBytes,
                boolean manual) {
        this.id = UUID.randomUUID().toString();
        this.markType = markType;
        this.highlightColor = highlightColor;
        this.note = note;
        this.method = method;
        this.url = url;
        this.canonicalKey = canonicalKey;
        this.requestHash = (requestBytes != null) ? java.util.Arrays.hashCode(requestBytes) : 0;
        this.requestBytes = requestBytes;
        this.responseBytes = responseBytes;
        this.storageType = (requestBytes != null) ? MarkStorageType.FULL : MarkStorageType.LIGHT;
        this.createTime = System.currentTimeMillis();
        this.manual = manual;
    }

    @JsonProperty("id")
    public String getId() { return id; }
    @JsonProperty("id")
    public void setId(String id) { this.id = id; }

    @JsonProperty("markType")
    public String getMarkType() { return markType; }
    @JsonProperty("markType")
    public void setMarkType(String markType) { this.markType = markType; }

    @JsonProperty("highlightColor")
    public String getHighlightColor() { return highlightColor; }
    @JsonProperty("highlightColor")
    public void setHighlightColor(String highlightColor) { this.highlightColor = highlightColor; }

    @JsonProperty("note")
    public String getNote() { return note; }
    @JsonProperty("note")
    public void setNote(String note) { this.note = note; }

    @JsonProperty("method")
    public String getMethod() { return method; }
    @JsonProperty("method")
    public void setMethod(String method) { this.method = method; }

    @JsonProperty("url")
    public String getUrl() { return url; }
    @JsonProperty("url")
    public void setUrl(String url) { this.url = url; }

    @JsonProperty("canonicalKey")
    public String getCanonicalKey() { return canonicalKey; }
    @JsonProperty("canonicalKey")
    public void setCanonicalKey(String canonicalKey) { this.canonicalKey = canonicalKey; }

    @JsonProperty("requestHash")
    public int getRequestHash() { return requestHash; }
    @JsonProperty("requestHash")
    public void setRequestHash(int requestHash) { this.requestHash = requestHash; }

    @JsonIgnore
    public byte[] getRequestBytes() { return requestBytes; }
    @JsonProperty("requestBytes")
    public void setRequestBytes(byte[] requestBytes) {
        this.requestBytes = requestBytes;
        this.requestHash = (requestBytes != null) ? java.util.Arrays.hashCode(requestBytes) : 0;
    }
    @JsonProperty("requestBytes")
    public byte[] getRequestBytesForSerialization() { return requestBytes; }

    @JsonIgnore
    public byte[] getResponseBytes() { return responseBytes; }
    @JsonProperty("responseBytes")
    public void setResponseBytes(byte[] responseBytes) { this.responseBytes = responseBytes; }
    @JsonProperty("responseBytes")
    public byte[] getResponseBytesForSerialization() { return responseBytes; }

    @JsonProperty("storageType")
    public MarkStorageType getStorageType() { return storageType; }
    @JsonProperty("storageType")
    public void setStorageType(MarkStorageType storageType) { this.storageType = storageType; }

    @JsonProperty("createTime")
    public long getCreateTime() { return createTime; }
    @JsonProperty("createTime")
    public void setCreateTime(long createTime) { this.createTime = createTime; }

    @JsonProperty("manual")
    public boolean isManual() { return manual; }
    @JsonProperty("manual")
    public void setManual(boolean manual) { this.manual = manual; }

    // Persistent sequence number (auto-increment, assigned at creation)
    private int sequenceNumber;

    @JsonProperty("sequenceNumber")
    public int getSequenceNumber() { return sequenceNumber; }
    @JsonProperty("sequenceNumber")
    public void setSequenceNumber(int sequenceNumber) { this.sequenceNumber = sequenceNumber; }

    // === Dedup Extras ===

    @JsonProperty("dedupHeaders")
    public List<MarkKeyValue> getDedupHeaders() {
        return dedupHeaders != null ? dedupHeaders : java.util.Collections.emptyList();
    }
    @JsonProperty("dedupHeaders")
    public void setDedupHeaders(List<MarkKeyValue> dedupHeaders) {
        this.dedupHeaders = dedupHeaders != null && !dedupHeaders.isEmpty() ? dedupHeaders : null;
    }

    @JsonProperty("dedupUrlParams")
    public List<MarkKeyValue> getDedupUrlParams() {
        return dedupUrlParams != null ? dedupUrlParams : java.util.Collections.emptyList();
    }
    @JsonProperty("dedupUrlParams")
    public void setDedupUrlParams(List<MarkKeyValue> dedupUrlParams) {
        this.dedupUrlParams = dedupUrlParams != null && !dedupUrlParams.isEmpty() ? dedupUrlParams : null;
    }

    @JsonProperty("dedupBodyParams")
    public List<MarkKeyValue> getDedupBodyParams() {
        return dedupBodyParams != null ? dedupBodyParams : java.util.Collections.emptyList();
    }
    @JsonProperty("dedupBodyParams")
    public void setDedupBodyParams(List<MarkKeyValue> dedupBodyParams) {
        this.dedupBodyParams = dedupBodyParams != null && !dedupBodyParams.isEmpty() ? dedupBodyParams : null;
    }

    /**
     * Returns the extra dedup suffix based on configured headers/params.
     * Only non-empty lists contribute to the suffix.
     */
    @JsonProperty("bodyParamType")
    public String getBodyParamType() { return bodyParamType; }
    @JsonProperty("bodyParamType")
    public void setBodyParamType(String bodyParamType) {
        if (bodyParamType != null) {
            this.bodyParamType = switch (bodyParamType) {
                case "form" -> "urlencode";
                case "multipart" -> "from-data";
                default -> bodyParamType;
            };
        } else {
            this.bodyParamType = "auto";
        }
    }

    @JsonIgnore
    public String getExtraDedupSuffix() {
        StringBuilder sb = new StringBuilder();
        appendExtra(sb, "h", null, dedupHeaders);
        appendExtra(sb, "uq", null, dedupUrlParams);
        appendExtra(sb, "b", bodyParamType, dedupBodyParams);
        return sb.toString();
    }

    private void appendExtra(StringBuilder sb, String prefix, String typeLabel, List<MarkKeyValue> pairs) {
        if (pairs == null || pairs.isEmpty()) return;
        sb.append('|').append(prefix);
        if (typeLabel != null && !typeLabel.equals("auto")) {
            sb.append('[').append(typeLabel).append(']');
        }
        sb.append(':');
        for (MarkKeyValue kv : pairs) {
            sb.append(kv.getKey()).append('=').append(kv.getValue()).append(',');
        }
        // Remove trailing comma
        sb.setLength(sb.length() - 1);
    }

    public void upgradeToFull(byte[] reqBytes, byte[] respBytes) {
        this.requestBytes = reqBytes;
        this.responseBytes = respBytes;
        this.storageType = MarkStorageType.FULL;
        this.requestHash = (reqBytes != null) ? java.util.Arrays.hashCode(reqBytes) : 0;
    }

    public void downgradeToLight() {
        this.requestBytes = (this.requestBytes != null)
                ? com.burpmark.core.MarkManager.sanitizeRequestBody(this.requestBytes)
                : null;
        this.responseBytes = (this.responseBytes != null)
                ? com.burpmark.core.MarkManager.truncateResponseBody(this.responseBytes, 2000)
                : null;
        this.storageType = MarkStorageType.LIGHT;
    }

    // ========================================================================
    // Extended config display helpers
    // ========================================================================

    @JsonIgnore
    public boolean isExtended() {
        return (dedupHeaders != null && !dedupHeaders.isEmpty())
            || (dedupUrlParams != null && !dedupUrlParams.isEmpty())
            || (dedupBodyParams != null && !dedupBodyParams.isEmpty());
    }

    /**
     * Formats a list of MarkKeyValue for table display.
     * Uses displayKey (alias if present) + "=" + value.
     */
    private static String formatKvList(List<MarkKeyValue> list) {
        if (list == null || list.isEmpty()) return "";
        return list.stream()
                .map(kv -> kv.getDisplayKey() + "=" + kv.getValue())
                .collect(java.util.stream.Collectors.joining(", "));
    }

    @JsonIgnore
    public String getDedupHeadersDisplay() { return formatKvList(dedupHeaders); }

    @JsonIgnore
    public String getDedupUrlParamsDisplay() { return formatKvList(dedupUrlParams); }

    @JsonIgnore
    public String getDedupBodyParamsDisplay() { return formatKvList(dedupBodyParams); }
}
