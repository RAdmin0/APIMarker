package com.burpmark.core;

import com.burpmark.model.PathParamRule;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkKeyValue;
import com.burpmark.model.MarkStorageType;
import com.burpmark.model.MarkTemplate;
import com.burpmark.model.DomainFilter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

public class MarkManager {
    private final List<Mark> marks = new CopyOnWriteArrayList<>();
    private final Map<String, Mark> dedupKeyIndex = new ConcurrentHashMap<>();
    private final List<PathParamRule> pathParamRules = new CopyOnWriteArrayList<>();
    private final List<MarkTemplate> templates = new CopyOnWriteArrayList<>();
    private final CanonicalKeyGenerator keyGenerator;
    private MarkStorageType defaultStorageType = MarkStorageType.FULL;

    private int nextSequence = 1;
    private Runnable changeListener;

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    private void notifyChange() {
        if (changeListener != null) {
            changeListener.run();
        }
    }

    public MarkManager() {
        this.keyGenerator = new CanonicalKeyGenerator(pathParamRules);
        initDefaultTemplates();
    }

    private void assignSequenceNumber(Mark mark) {
        if (mark.getSequenceNumber() <= 0) {
            mark.setSequenceNumber(nextSequence++);
        } else if (mark.getSequenceNumber() >= nextSequence) {
            nextSequence = mark.getSequenceNumber() + 1;
        }
    }

    private void initDefaultTemplates() {
        templates.add(new MarkTemplate("已测试", "green", "", 1));
        templates.add(new MarkTemplate("未测试", "", "", 2));
        templates.add(new MarkTemplate("存在漏洞", "red", "", 3));
        templates.add(new MarkTemplate("需复查", "yellow", "", 4));
    }

    // === Dedup key: {scheme}|{domain}|{method}|{canonicalKey} ===

    public static String generateDedupKey(String url, String method, String canonicalKey) {
        return extractScheme(url) + "|" + extractDomain(url) + "|" + method.toUpperCase() + "|" + canonicalKey;
    }

    public static String extractScheme(String url) {
        try {
            int idx = url.indexOf("://");
            if (idx > 0) return url.substring(0, idx).toLowerCase();
        } catch (Exception ignored) {}
        return "http";
    }

    public static String extractDomain(String url) {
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

    /**
     * Merges API Mark's note into Burp annotations: places our note on the first line,
     * preserving any existing content from other extensions after it.
     */
    public static String mergeAnnotationNote(String ourNote, String existingNotes) {
        if (existingNotes == null || existingNotes.isEmpty()) return ourNote;
        int newlineIdx = existingNotes.indexOf('\n');
        if (newlineIdx > 0) {
            // Has content after first line: replace first line, keep the rest
            return ourNote + existingNotes.substring(newlineIdx);
        }
        // Single line: replace entirely
        return ourNote;
    }

    // === Mark CRUD ===

    public synchronized Mark addMark(Mark mark, boolean manual) {
        mark.setManual(manual);
        assignSequenceNumber(mark);
        String fullKey = getFullDedupKey(mark);

        Mark existing = dedupKeyIndex.get(fullKey);
        if (existing != null) {
            marks.remove(existing);
        }

        marks.add(mark);
        dedupKeyIndex.put(fullKey, mark);
        notifyChange();
        return mark;
    }

    /**
     * Returns the full dedup key including any header/param extra suffix.
     */
    public static String getFullDedupKey(Mark mark) {
        return generateDedupKey(mark.getUrl(), mark.getMethod(), mark.getCanonicalKey())
             + mark.getExtraDedupSuffix();
    }

    public synchronized Mark addMark(String url, String markType, String highlightColor,
                                      String note, String method, byte[] requestBytes,
                                      byte[] responseBytes, boolean manual) {
        String canonicalKey = keyGenerator.generate(url);
        String dedupKey = generateDedupKey(url, method, canonicalKey);

        Mark existing = dedupKeyIndex.get(dedupKey);
        if (existing != null) {
            marks.remove(existing);
        }

        Mark mark = new Mark(markType, highlightColor, note, method, url,
                canonicalKey, requestBytes, responseBytes, manual);
        assignSequenceNumber(mark);
        marks.add(mark);
        dedupKeyIndex.put(dedupKey, mark);
        notifyChange();
        return mark;
    }

    public void removeMark(String id) {
        marks.stream()
                .filter(m -> m.getId().equals(id))
                .findFirst()
                .ifPresent(m -> {
                    marks.remove(m);
                    dedupKeyIndex.remove(getFullDedupKey(m));
                });
        notifyChange();
    }

    public synchronized void updateMark(String id, String markType, String highlightColor, String note) {
        marks.stream()
                .filter(m -> m.getId().equals(id))
                .findFirst()
                .ifPresent(m -> {
                    m.setMarkType(markType);
                    m.setHighlightColor(highlightColor);
                    m.setNote(note);
                });
        notifyChange();
    }

    public Mark getMarkById(String id) {
        return marks.stream()
                .filter(m -> m.getId().equals(id))
                .findFirst()
                .orElse(null);
    }

    public Mark getMarkByKey(String url, String method, String canonicalKey) {
        return dedupKeyIndex.get(generateDedupKey(url, method, canonicalKey));
    }

    public Mark getMarkByFullKey(String url, String method, String canonicalKey, String extraSuffix) {
        return dedupKeyIndex.get(generateDedupKey(url, method, canonicalKey) + (extraSuffix != null ? extraSuffix : ""));
    }

    /**
     * Finds a mark by base key only (scheme|domain|method|canonicalKey),
     * ignoring any extra dedup suffix and without validating header/param values.
     * This is useful for pre-filling dialogs where we want the existing mark
     * regardless of whether the current request's values match the saved config.
     */
    public Mark findMarkByBaseKey(String url, String method, String canonicalKey) {
        String baseKey = generateDedupKey(url, method, canonicalKey);
        for (Mark m : marks) {
            String mk = generateDedupKey(m.getUrl(), m.getMethod(), m.getCanonicalKey());
            if (mk.equals(baseKey)) return m;
        }
        return null;
    }

    /**
     * Finds a mark matching the given request, considering both base key and
     * any header/param extra configuration. For marks with extra config, the
     * request's actual headers/params are checked. Falls back to a default mark
     * (no extra config) if no exact extra-config match is found.
     */
    public Mark findMatchingMark(String url, String method, String canonicalKey, byte[] requestBytes) {
        String baseKey = generateDedupKey(url, method, canonicalKey);
        Mark defaultMatch = null;

        for (Mark m : marks) {
            String mk = generateDedupKey(m.getUrl(), m.getMethod(), m.getCanonicalKey());
            if (!mk.equals(baseKey)) continue;

            String extraSuffix = m.getExtraDedupSuffix();
            if (extraSuffix.isEmpty()) {
                defaultMatch = m;
            } else if (matchesExtraConfig(m, url, requestBytes)) {
                return m;
            }
        }
        return defaultMatch;
    }

    /**
     * Checks whether a request matches a mark's extra header/param config.
     */
    public boolean matchesExtraConfig(Mark mark, String url, byte[] requestBytes) {
        List<MarkKeyValue> hdrs = mark.getDedupHeaders();
        if (!hdrs.isEmpty()) {
            Map<String, String> parsed = parseRequestHeaders(requestBytes);
            for (MarkKeyValue kv : hdrs) {
                String val = parsed.get(kv.getKey());
                if (val == null || !val.equals(kv.getValue())) return false;
            }
        }

        List<MarkKeyValue> up = mark.getDedupUrlParams();
        if (!up.isEmpty()) {
            Map<String, String> parsed = parseUrlParams(url);
            for (MarkKeyValue kv : up) {
                String val = parsed.get(kv.getKey());
                if (val == null || !val.equals(kv.getValue())) return false;
            }
        }

        List<MarkKeyValue> bp = mark.getDedupBodyParams();
        if (!bp.isEmpty()) {
            for (MarkKeyValue kv : bp) {
                if (!matchBodyParam(requestBytes, kv.getKey(), kv.getValue(), mark.getBodyParamType())) return false;
            }
        }

        return true;
    }

    /**
     * Checks if a key=value pair matches in the request body.
     * Supports bodyType: "auto", "urlencode", "json", "xml", "from-data".
     */
    private static boolean matchBodyParam(byte[] requestBytes, String key, String expectedValue, String bodyType) {
        String raw = new String(requestBytes, StandardCharsets.UTF_8);
        int bodyStart = raw.indexOf("\r\n\r\n");
        String body = (bodyStart >= 0) ? raw.substring(bodyStart + 4) : raw;
        if (body.isEmpty()) return expectedValue == null || expectedValue.isEmpty();

        bodyType = normalizeBodyType(bodyType);

        if ("json".equals(bodyType) || ("auto".equals(bodyType) && looksLikeJson(body))) {
            List<String> values = resolveJsonBodyParamAll(body, key);
            for (String val : values) {
                if (val != null && val.equals(expectedValue)) return true;
            }
            return false;
        }
        if ("urlencode".equals(bodyType) || "auto".equals(bodyType)) {
            String val = resolveFormParam(body, key);
            return val != null && val.equals(expectedValue);
        }
        if ("xml".equals(bodyType)) {
            String val = resolveXPath(body, key);
            return val != null && val.equals(expectedValue);
        }
        if ("from-data".equals(bodyType)) {
            String contentType = extractContentTypeFromRaw(new String(requestBytes, StandardCharsets.UTF_8));
            String val = resolveMultipartField(body, contentType, key);
            return val != null && val.equals(expectedValue);
        }
        if ("generic".equals(bodyType)) {
            String bodyLower = body.toLowerCase();
            // Key must be present; Value is optional additional check
            if (!bodyLower.contains(key.toLowerCase())) return false;
            if (expectedValue != null && !expectedValue.isEmpty() && !bodyLower.contains(expectedValue.toLowerCase())) return false;
            return true;
        }
        return false;
    }

    // ========================================================================
    // Header/Param parsing helpers
    // ========================================================================

    /**
     * Parses HTTP request headers into a Map (lowercase key -> value).
     */
    public static Map<String, String> parseRequestHeaders(byte[] requestBytes) {
        Map<String, String> result = new LinkedHashMap<>();
        if (requestBytes == null) return result;
        String raw = new String(requestBytes, StandardCharsets.UTF_8);
        int headerEnd = raw.indexOf("\r\n\r\n");
        if (headerEnd < 0) headerEnd = raw.length();
        String[] lines = raw.substring(0, headerEnd).split("\r\n");
        for (int i = 1; i < lines.length; i++) { // skip request line
            String line = lines[i];
            int colon = line.indexOf(':');
            if (colon > 0) {
                String key = line.substring(0, colon).trim();
                String value = line.substring(colon + 1).trim();
                result.put(key, value);
            }
        }
        return result;
    }

    /**
     * Parses URL query parameters into a Map.
     */
    public static Map<String, String> parseUrlParams(String url) {
        Map<String, String> result = new LinkedHashMap<>();
        if (url == null) return result;
        int qIdx = url.indexOf('?');
        if (qIdx < 0) return result;
        String query = url.substring(qIdx + 1);
        int fIdx = query.indexOf('#');
        if (fIdx >= 0) query = query.substring(0, fIdx);
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int eqIdx = pair.indexOf('=');
            if (eqIdx > 0) {
                try {
                    String key = URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8");
                    String val = URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8");
                    result.put(key, val);
                } catch (Exception ignored) {}
            }
        }
        return result;
    }

    /**
     * Resolves a body parameter value from request bytes by key/path.
     * Auto-detects body type.
     */
    public static String resolveBodyParam(byte[] requestBytes, String key) {
        return resolveBodyParam(requestBytes, key, "auto");
    }

    /**
     * Resolves a body parameter value from request bytes by key/path and body type.
     * Supported body types: "auto", "urlencode", "json", "xml", "from-data".
     * For JSON: key is a JSON Path (e.g. "user.name", "items[*].id").
     * For XML: key is an XPath expression.
     * For urlencode/from-data: key is the field name.
     */
    public static String resolveBodyParam(byte[] requestBytes, String key, String bodyType) {
        if (requestBytes == null || key == null) return null;
        String raw = new String(requestBytes, StandardCharsets.UTF_8);
        int bodyStart = raw.indexOf("\r\n\r\n");
        String body = (bodyStart >= 0) ? raw.substring(bodyStart + 4) : raw;
        if (body.isEmpty()) return null;

        bodyType = normalizeBodyType(bodyType);
        String contentType = (bodyStart >= 0) ? extractContentTypeFromRaw(raw) : null;

        return switch (bodyType) {
            case "json" -> resolveJsonBodyParam(body, key);
            case "urlencode" -> resolveFormParam(body, key);
            case "xml" -> resolveXPath(body, key);
            case "from-data" -> resolveMultipartField(body, contentType, key);
            case "generic" -> containsSubstring(body, key) ? key : null;
            default -> resolveBodyContent(body, key);
        };
    }

    /**
     * Resolves a key/path from a raw body string.
     * Tries JSON first (content-type check + looks-like-JSON heuristic),
     * falls back to form-encoded parsing.
     */
    private static String resolveBodyContent(String body, String key) {
        if (body.isEmpty() || key == null) return null;
        // Try JSON: either content-type says JSON, or body looks like JSON
        if (looksLikeJson(body)) {
            String val = resolveJsonBodyParam(body, key);
            if (val != null) return val;
        }
        // Fall back to form-encoded
        return resolveFormParam(body, key);
    }

    /**
     * Heuristic check: does this body look like JSON?
     * Handles leading whitespace and BOM.
     */
    private static boolean looksLikeJson(String body) {
        String trimmed = body.trim();
        return trimmed.startsWith("{") || trimmed.startsWith("[");
    }

    /**
     * Case-insensitive substring check for generic body matching.
     */
    private static boolean containsSubstring(String body, String search) {
        return body != null && search != null && body.toLowerCase().contains(search.toLowerCase());
    }

    /**
     * Resolves a JSON Path expression in a JSON body string and returns the first match.
     * Supports dot notation, array indices, and wildcards:
     *   "name"                    → {"name":"v"} → "v"
     *   "user.name"               → {"user":{"name":"v"}} → "v"
     *   "$.user.name"             → same (optional $ prefix)
     *   "items.0.id"              → {"items":[{"id":"v"}]} → "v"
     *   "items[0].id"             → same (bracket notation)
     *   "items[*].id"             → all items' id (returns first)
     *   "items.*.id"              → same (dot wildcard)
     *   "items[*].events[*].event" → nested wildcards
     * Returns null if no match.
     */
    public static String resolveJsonBodyParam(String body, String path) {
        List<String> results = resolveJsonBodyParamAll(body, path);
        return results.isEmpty() ? null : results.get(0);
    }

    /**
     * Resolves a JSON Path expression and returns ALL matching leaf values.
     * Handles array wildcards (*) by collecting values from all matching elements.
     * The $ root marker is optional.
     */
    public static List<String> resolveJsonBodyParamAll(String body, String path) {
        try {
            JsonNode root = new ObjectMapper().readTree(body);
            return resolveJsonPathCollect(root, path);
        } catch (Exception e) {
            return java.util.Collections.emptyList();
        }
    }

    /**
     * Internal: resolves a path against a JsonNode, returns all matching leaf values.
     */
    private static List<String> resolveJsonPathCollect(JsonNode root, String path) {
        String p = path.trim();
        if (p.startsWith("$.")) p = p.substring(2);
        else if (p.startsWith("$")) p = p.substring(1);

        String[] parts = p.split("\\.");
        List<JsonNode> current = new ArrayList<>();
        current.add(root);

        for (String part : parts) {
            if (current.isEmpty()) return java.util.Collections.emptyList();
            if (part.isEmpty()) continue;

            List<JsonNode> next = new ArrayList<>();
            int bracketIdx = part.indexOf('[');
            String fieldName = (bracketIdx >= 0) ? part.substring(0, bracketIdx) : part;

            for (JsonNode node : current) {
                if (node == null || node.isNull()) continue;
                next.addAll(expandJsonSegment(node, fieldName, part, bracketIdx));
            }
            current = next;
        }

        List<String> results = new ArrayList<>();
        for (JsonNode node : current) {
            if (node != null && node.isValueNode()) {
                results.add(node.asText());
            }
        }
        return results;
    }

    /**
     * Expands a JsonNode for one path segment, handling arrays, wildcards, and brackets.
     */
    private static List<JsonNode> expandJsonSegment(JsonNode node, String fieldName,
                                                     String rawPart, int bracketIdx) {
        List<JsonNode> result = new ArrayList<>();

        if (bracketIdx >= 0) {
            // Has bracket: field[n], field[*], [n], [*]
            int closeIdx = rawPart.indexOf(']', bracketIdx);
            String indexStr = (closeIdx > bracketIdx) ? rawPart.substring(bracketIdx + 1, closeIdx) : null;

            if (!fieldName.isEmpty()) {
                // Navigate to field, then apply index
                if (node.isArray()) {
                    for (int i = 0; i < node.size(); i++) {
                        JsonNode child = node.get(i).get(fieldName);
                        expandJsonIndex(child, indexStr, result);
                    }
                } else {
                    JsonNode child = node.get(fieldName);
                    expandJsonIndex(child, indexStr, result);
                }
            } else {
                // Bare bracket on current node: [*], [0]
                expandJsonIndex(node, indexStr, result);
            }
        } else if (rawPart.equals("*")) {
            // Dot wildcard: iterate array elements
            if (node.isArray()) {
                for (int i = 0; i < node.size(); i++) {
                    result.add(node.get(i));
                }
            }
        } else if (rawPart.matches("\\d+")) {
            // Numeric index on array, or field name on object
            if (node.isArray()) {
                int idx = Integer.parseInt(rawPart);
                if (idx >= 0 && idx < node.size()) {
                    result.add(node.get(idx));
                }
            } else {
                JsonNode child = node.get(rawPart);
                if (child != null) result.add(child);
            }
        } else {
            // Regular field access
            if (node.isArray()) {
                // Auto-unwrap or iterate array to find field
                for (int i = 0; i < node.size(); i++) {
                    JsonNode child = node.get(i).get(fieldName);
                    if (child != null) { result.add(child); break; }
                }
            } else {
                JsonNode child = node.get(fieldName);
                if (child != null) result.add(child);
            }
        }
        return result;
    }

    /**
     * Resolves an index expression ("*", number, or null) on a node.
     */
    private static void expandJsonIndex(JsonNode node, String indexStr, List<JsonNode> result) {
        if (node == null) return;
        if (indexStr == null || (!indexStr.equals("*") && !indexStr.matches("\\d+"))) {
            result.add(node);
            return;
        }
        if (!node.isArray()) { result.add(node); return; }
        if (indexStr.equals("*")) {
            for (int i = 0; i < node.size(); i++) result.add(node.get(i));
        } else {
            int idx = Integer.parseInt(indexStr);
            if (idx >= 0 && idx < node.size()) result.add(node.get(idx));
        }
    }

    private static String resolveFormParam(String body, String key) {
        String[] pairs = body.split("&");
        for (String pair : pairs) {
            int eqIdx = pair.indexOf('=');
            if (eqIdx > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8");
                    if (k.equals(key)) {
                        return URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8");
                    }
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    /**
     * Resolves an XPath expression against an XML body string.
     * Element nodes are serialized back to XML (like online XPath testers).
     * Text/attribute nodes return their text value directly.
     */
    private static String resolveXPath(String body, String xpathExpr) {
        try {
            javax.xml.parsers.DocumentBuilderFactory factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            org.w3c.dom.Document doc = builder.parse(
                new java.io.ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
            javax.xml.xpath.XPath xpath = javax.xml.xpath.XPathFactory.newInstance().newXPath();
            org.w3c.dom.NodeList nodes = (org.w3c.dom.NodeList) xpath.evaluate(
                xpathExpr, doc, javax.xml.xpath.XPathConstants.NODESET);
            if (nodes.getLength() > 0) {
                org.w3c.dom.Node node = nodes.item(0);
                if (node.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                    // Serialize element to XML string (matches online XPath tester behavior)
                    javax.xml.transform.TransformerFactory tf = javax.xml.transform.TransformerFactory.newInstance();
                    javax.xml.transform.Transformer transformer = tf.newTransformer();
                    transformer.setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "yes");
                    java.io.StringWriter writer = new java.io.StringWriter();
                    transformer.transform(new javax.xml.transform.dom.DOMSource(node),
                        new javax.xml.transform.stream.StreamResult(writer));
                    return writer.toString().trim();
                }
                return node.getTextContent();
            }
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Resolves a field value from a multipart/form-data body.
     */
    private static String resolveMultipartField(String body, String contentType, String fieldName) {
        if (body == null || contentType == null || fieldName == null) return null;
        String boundary = extractBoundary(contentType);
        if (boundary == null || boundary.isEmpty()) return null;

        try {
            String delim = "--" + boundary;
            String[] parts = body.split(java.util.regex.Pattern.quote(delim));
            for (String part : parts) {
                part = part.trim();
                if (part.isEmpty() || part.equals("--")) continue;

                int headerEnd = part.indexOf("\r\n\r\n");
                if (headerEnd < 0) continue;

                String partHeaders = part.substring(0, headerEnd);
                String partBody = part.substring(headerEnd + 4).trim();
                // Strip trailing boundary remnants
                if (partBody.endsWith("\r\n")) partBody = partBody.substring(0, partBody.length() - 2).trim();
                if (partBody.endsWith("\r\n")) partBody = partBody.substring(0, partBody.length() - 2).trim();
                if (partBody.endsWith("--")) partBody = partBody.substring(0, partBody.length() - 2).trim();
                partBody = partBody.trim();

                java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                    "name\\s*=\\s*\"([^\"]*)\"").matcher(partHeaders);
                if (m.find() && fieldName.equals(m.group(1))) {
                    return partBody;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String extractContentTypeFromRaw(String raw) {
        int headerEnd = raw.indexOf("\r\n\r\n");
        if (headerEnd < 0) return null;
        String[] headers = raw.substring(0, headerEnd).split("\r\n");
        for (String h : headers) {
            if (h.toLowerCase().startsWith("content-type:")) {
                return h.substring("content-type:".length()).trim();
            }
        }
        return null;
    }

    /**
     * Normalizes body type values for backward compatibility.
     * Old persisted values: "form", "multipart"
     * New values: "urlencode", "from-data"
     */
    private static String normalizeBodyType(String bodyType) {
        if (bodyType == null) return "auto";
        return switch (bodyType) {
            case "form" -> "urlencode";
            case "multipart" -> "from-data";
            default -> bodyType;
        };
    }

    /**
     * Parses request body parameters into a flat key-value map.
     * For JSON bodies, nested paths are flattened with dot notation.
     * For form-encoded bodies, uses standard URL-decoded key-value pairs.
     */
    public static Map<String, String> parseBodyParams(byte[] requestBytes) {
        Map<String, String> result = new LinkedHashMap<>();
        if (requestBytes == null) return result;
        String raw = new String(requestBytes, StandardCharsets.UTF_8);

        int bodyStart = raw.indexOf("\r\n\r\n");
        if (bodyStart < 0) return result;
        String body = raw.substring(bodyStart + 4);
        if (body.isEmpty()) return result;

        String contentType = extractContentTypeFromRaw(raw);
        boolean isJson = (contentType != null && contentType.toLowerCase().contains("application/json"))
                      || looksLikeJson(body);

        if (isJson) {
            // Flatten JSON with dot notation
            try {
                JsonNode root = new ObjectMapper().readTree(body);
                // Auto-unwrap single-element array root for consistent path access
                if (root.isArray() && root.size() == 1) {
                    root = root.get(0);
                }
                flattenJson("", root, result);
            } catch (Exception ignored) {}
        } else {
            // URL-encoded form
            String[] pairs = body.split("&");
            for (String pair : pairs) {
                int eqIdx = pair.indexOf('=');
                if (eqIdx > 0) {
                    try {
                        String key = URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8");
                        String val = URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8");
                        result.put(key, val);
                    } catch (Exception ignored) {}
                }
            }
        }
        return result;
    }

    /**
     * Recursively flattens a JSON node into dot-notation key-value pairs.
     * {"user":{"name":"a"},"items":[{"id":1}]}
     * → {"user.name":"a", "items.0.id":"1"}
     */
    private static void flattenJson(String prefix, JsonNode node, Map<String, String> result) {
        if (node == null) return;

        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String childKey = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
                JsonNode child = entry.getValue();
                if (child.isValueNode()) {
                    result.put(childKey, child.asText());
                } else if (child.isObject() || child.isArray()) {
                    flattenJson(childKey, child, result);
                }
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                String childKey = prefix.isEmpty() ? String.valueOf(i) : prefix + "." + i;
                JsonNode child = node.get(i);
                if (child.isValueNode()) {
                    result.put(childKey, child.asText());
                } else if (child.isObject() || child.isArray()) {
                    flattenJson(childKey, child, result);
                }
            }
        }
    }

    public List<Mark> getMarks() {
        return Collections.unmodifiableList(marks);
    }

    // === Search ===

    public List<Mark> searchMarks(String keyword, String typeFilter, String colorFilter, Long timeFrom, Long timeTo) {
        return searchMarks(keyword, typeFilter, colorFilter, null, null, null, timeFrom, timeTo);
    }

    public List<Mark> searchMarks(String keyword, String typeFilter, String colorFilter,
                                  String domainFilter, String urlFilter, List<String> excludeExtensions,
                                  Long timeFrom, Long timeTo) {
        return marks.stream()
                .filter(m -> keyword == null || keyword.isEmpty()
                        || m.getUrl().toLowerCase().contains(keyword.toLowerCase())
                        || m.getMethod().toLowerCase().contains(keyword.toLowerCase())
                        || (m.getNote() != null && m.getNote().toLowerCase().contains(keyword.toLowerCase())))
                .filter(m -> typeFilter == null || typeFilter.isEmpty() || typeFilter.equals(m.getMarkType()))
                .filter(m -> colorFilter == null || colorFilter.isEmpty() || colorFilter.equals(m.getHighlightColor()))
                .filter(m -> domainFilter == null || domainFilter.isEmpty()
                        || extractDomain(m.getUrl()).contains(domainFilter.toLowerCase()))
                .filter(m -> urlFilter == null || urlFilter.isEmpty()
                        || m.getUrl().toLowerCase().contains(urlFilter.toLowerCase())
                        || m.getCanonicalKey().toLowerCase().contains(urlFilter.toLowerCase()))
                .filter(m -> excludeExtensions == null || excludeExtensions.isEmpty()
                        || excludeExtensions.stream().noneMatch(ext -> m.getUrl().toLowerCase().endsWith(ext)))
                .filter(m -> timeFrom == null || m.getCreateTime() >= timeFrom)
                .filter(m -> timeTo == null || m.getCreateTime() <= timeTo)
                .sorted((a, b) -> Long.compare(b.getCreateTime(), a.getCreateTime()))
                .collect(Collectors.toList());
    }

    public List<Mark> searchMarks(String keyword) {
        return searchMarks(keyword, null, null, null, null, null, null, null);
    }

    // === Path Param Rules ===

    public void addPathParamRule(String pattern) {
        pathParamRules.add(new PathParamRule(pattern));
        notifyChange();
        reapplyRules();
    }

    public synchronized void updatePathParamRule(String ruleId, String newPattern) {
        for (PathParamRule rule : pathParamRules) {
            if (rule.getId().equals(ruleId)) {
                rule.setPattern(newPattern);
                keyGenerator.reloadRules(pathParamRules);
                notifyChange();
                reapplyRules();
                return;
            }
        }
    }

    /**
     * Re-applies all path param rules to existing marks, merging duplicates
     * and updating canonicalKeys. Called automatically when a rule changes.
     */
    public synchronized void reapplyRules() {
        if (pathParamRules.isEmpty()) return;

        // Sort by createTime descending so newest wins on conflict
        List<Mark> sorted = new ArrayList<>(marks);
        sorted.sort((a, b) -> Long.compare(b.getCreateTime(), a.getCreateTime()));

        Map<String, Mark> newIndex = new HashMap<>();
        List<Mark> normalized = new ArrayList<>();

        for (Mark mark : sorted) {
            String canonicalKey = keyGenerator.generate(mark.getUrl());
            String fullKey = generateDedupKey(mark.getUrl(), mark.getMethod(), canonicalKey)
                           + mark.getExtraDedupSuffix();

            if (!newIndex.containsKey(fullKey)) {
                mark.setCanonicalKey(canonicalKey);
                newIndex.put(fullKey, mark);
                normalized.add(mark);
            }
            // duplicate: skip, newest already kept
        }

        marks.clear();
        marks.addAll(normalized);
        dedupKeyIndex.clear();
        dedupKeyIndex.putAll(newIndex);
        notifyChange();
    }

    public void removePathParamRule(String ruleId) {
        pathParamRules.removeIf(r -> r.getId().equals(ruleId));
        notifyChange();
        reapplyRules();
    }

    public List<PathParamRule> getPathParamRules() {
        return Collections.unmodifiableList(pathParamRules);
    }

    public void setPathParamRules(List<PathParamRule> rules) {
        pathParamRules.clear();
        pathParamRules.addAll(rules);
        keyGenerator.reloadRules(pathParamRules);
        notifyChange();
        reapplyRules();
    }

    // === Templates ===

    public void addTemplate(MarkTemplate template) {
        templates.add(template);
        notifyChange();
    }

    public void removeTemplate(String templateId) {
        templates.removeIf(t -> t.getId().equals(templateId));
        notifyChange();
    }

    public List<MarkTemplate> getTemplates() {
        List<MarkTemplate> sorted = new ArrayList<>(templates);
        sorted.sort(java.util.Comparator.comparingInt(MarkTemplate::getSortOrder));
        return Collections.unmodifiableList(sorted);
    }

    public void setTemplates(List<MarkTemplate> newTemplates) {
        templates.clear();
        templates.addAll(newTemplates);
        notifyChange();
    }

    // === Bulk ===

    public synchronized void replaceAllMarks(List<Mark> newMarks) {
        marks.clear();
        dedupKeyIndex.clear();
        // Recalculate nextSequence from loaded marks (handles import of old data)
        nextSequence = 1;
        for (Mark mark : newMarks) {
            assignSequenceNumber(mark);
            marks.add(mark);
            dedupKeyIndex.put(getFullDedupKey(mark), mark);
        }
        notifyChange();
    }

    public synchronized void importMarks(List<Mark> importedMarks) {
        for (Mark mark : importedMarks) {
            String fullKey = getFullDedupKey(mark);
            Mark existing = dedupKeyIndex.get(fullKey);
            if (existing == null) {
                assignSequenceNumber(mark);
                marks.add(mark);
                dedupKeyIndex.put(fullKey, mark);
            }
        }
        notifyChange();
    }

    public CanonicalKeyGenerator getKeyGenerator() {
        return keyGenerator;
    }

    public MarkStorageType getDefaultStorageType() {
        return defaultStorageType;
    }

    public void setDefaultStorageType(MarkStorageType type) {
        this.defaultStorageType = type;
        notifyChange();
    }

    // === Session Name ===

    private String currentSessionName;

    public String getCurrentSessionName() {
        return currentSessionName;
    }

    public void setCurrentSessionName(String name) {
        this.currentSessionName = name;
    }

    // === Domain Filter ===

    private DomainFilter domainFilter = new DomainFilter();

    public DomainFilter getDomainFilter() {
        return domainFilter;
    }

    public void setDomainFilter(DomainFilter domainFilter) {
        this.domainFilter = (domainFilter != null) ? domainFilter : new DomainFilter();
        notifyChange();
    }

    // === Exclude Extensions ===

    private static final List<String> DEFAULT_EXCLUDE_EXTENSIONS = List.of(
            ".jpg", ".png", ".js", ".css", ".gif", ".ico", ".svg",
            ".woff", ".woff2", ".ttf", ".eot");

    private List<String> excludeExtensions = new ArrayList<>(DEFAULT_EXCLUDE_EXTENSIONS);

    public List<String> getExcludeExtensions() {
        return Collections.unmodifiableList(excludeExtensions);
    }

    public void setExcludeExtensions(List<String> extensions) {
        this.excludeExtensions.clear();
        for (String ext : extensions) {
            String normalized = ext.trim().toLowerCase();
            if (!normalized.isEmpty()) {
                if (!normalized.startsWith(".")) normalized = "." + normalized;
                if (!this.excludeExtensions.contains(normalized)) {
                    this.excludeExtensions.add(normalized);
                }
            }
        }
        notifyChange();
    }

    public static List<String> getDefaultExcludeExtensions() {
        return new ArrayList<>(DEFAULT_EXCLUDE_EXTENSIONS);
    }

    // === Exclude Methods ===

    private static final List<String> DEFAULT_EXCLUDE_METHODS = List.of("OPTIONS");

    private List<String> excludeMethods = new ArrayList<>(DEFAULT_EXCLUDE_METHODS);

    public List<String> getExcludeMethods() {
        return Collections.unmodifiableList(excludeMethods);
    }

    public void setExcludeMethods(List<String> methods) {
        this.excludeMethods.clear();
        for (String m : methods) {
            String normalized = m.trim().toUpperCase();
            if (!normalized.isEmpty() && !this.excludeMethods.contains(normalized)) {
                this.excludeMethods.add(normalized);
            }
        }
        notifyChange();
    }

    public static List<String> getDefaultExcludeMethods() {
        return new ArrayList<>(DEFAULT_EXCLUDE_METHODS);
    }

    // ========================================================================
    // Structural key generation for path-based matching
    // ========================================================================

    /**
     * Generates a structural key from a URL's path by replacing segments
     * that look like IDs (all digits, UUIDs) with wildcards.
     * This allows matching "same path structure" without requiring explicit PathParamRules.
     * E.g. /api/user/123 and /api/user/456 both produce /api/user/{int}
     */
    public static String generateStructuralKey(String url) {
        try {
            String s = url.toLowerCase();
            int start = s.indexOf("://");
            if (start == -1) start = 0;
            else start += 3;

            // Find path start
            int pathStart = s.indexOf('/', start);
            if (pathStart == -1) return "/";

            int qIdx = s.indexOf('?', pathStart);
            int fIdx = s.indexOf('#', pathStart);
            int end = s.length();
            if (qIdx != -1 && qIdx < end) end = qIdx;
            if (fIdx != -1 && fIdx < end) end = fIdx;

            String path = s.substring(pathStart, end);

            String[] segments = path.split("/");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < segments.length; i++) {
                if (i == 0 && segments[i].isEmpty()) continue;
                sb.append('/');
                String seg = segments[i];
                if (seg.matches("\\d+")) {
                    sb.append("{int}");
                } else if (seg.matches("[0-9a-fA-F-]{36}")) {
                    sb.append("{uuid}");
                } else if (seg.matches("[0-9a-fA-F]{8}")) {
                    // Looks like a short hex token
                    sb.append("{token}");
                } else {
                    sb.append(seg);
                }
            }
            if (path.endsWith("/")) sb.append('/');
            return sb.toString();
        } catch (Exception e) {
            return url;
        }
    }

    // ========================================================================
    // Light mode body sanitization
    // ========================================================================

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private enum BodyType { FORM, JSON, MULTIPART, UNKNOWN }

    private static BodyType detectBodyType(String contentType) {
        String ct = contentType.toLowerCase();
        if (ct.contains("application/x-www-form-urlencoded")) return BodyType.FORM;
        if (ct.contains("application/json")) return BodyType.JSON;
        if (ct.contains("multipart/form-data")) return BodyType.MULTIPART;
        return BodyType.UNKNOWN;
    }

    private static int findHeaderBoundary(byte[] bytes) {
        for (int i = 0; i < bytes.length - 3; i++) {
            if (bytes[i] == '\r' && bytes[i + 1] == '\n'
                    && bytes[i + 2] == '\r' && bytes[i + 3] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private static String extractContentType(String headers) {
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase().startsWith("content-type:")) {
                return line.substring("content-type:".length()).trim();
            }
        }
        return null;
    }

    private static String extractBoundary(String contentType) {
        for (String part : contentType.split(";")) {
            String trimmed = part.trim();
            if (trimmed.toLowerCase().startsWith("boundary=")) {
                String b = trimmed.substring("boundary=".length());
                if (b.startsWith("\"") && b.endsWith("\"")) {
                    b = b.substring(1, b.length() - 1);
                }
                return b;
            }
        }
        return null;
    }

    private static byte[] sanitizeFormBody(byte[] bodyBytes) {
        String body = new String(bodyBytes, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(body.length());
        String[] pairs = body.split("&");
        for (int i = 0; i < pairs.length; i++) {
            if (i > 0) sb.append('&');
            int eqIdx = pairs[i].indexOf('=');
            if (eqIdx > 0) {
                sb.append(pairs[i], 0, eqIdx + 1); // key + =, value blanked
            } else {
                sb.append(pairs[i]); // no '=' sign, keep raw
            }
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] sanitizeJsonBody(byte[] bodyBytes) {
        try {
            JsonNode root = JSON_MAPPER.readTree(bodyBytes);
            blankJsonValues(root);
            return JSON_MAPPER.writeValueAsBytes(root);
        } catch (Exception e) {
            return new byte[0];
        }
    }

    private static void blankJsonValues(JsonNode node) {
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            Iterator<String> fields = obj.fieldNames();
            while (fields.hasNext()) {
                String field = fields.next();
                JsonNode child = obj.get(field);
                if (child.isObject() || child.isArray()) {
                    blankJsonValues(child);
                } else {
                    obj.put(field, "");
                }
            }
        } else if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (int i = 0; i < arr.size(); i++) {
                JsonNode child = arr.get(i);
                if (child.isObject() || child.isArray()) {
                    blankJsonValues(child);
                } else {
                    arr.set(i, new TextNode(""));
                }
            }
        }
    }

    private static byte[] sanitizeMultipartBody(byte[] bodyBytes, String boundary) {
        if (boundary == null || boundary.isEmpty()) return new byte[0];
        try {
            String body = new String(bodyBytes, StandardCharsets.UTF_8);
            String delim = "--" + boundary;
            String endDelim = delim + "--";

            StringBuilder sb = new StringBuilder(body.length() / 2);
            int pos = 0;

            while (pos < body.length()) {
                int boundaryStart = body.indexOf(delim, pos);
                if (boundaryStart == -1) break;

                int boundaryLineEnd = body.indexOf("\r\n", boundaryStart);
                if (boundaryLineEnd == -1) boundaryLineEnd = body.length();

                String boundaryMarker = body.substring(boundaryStart, boundaryLineEnd);
                sb.append(boundaryMarker).append("\r\n");

                if (boundaryMarker.equals(endDelim)) break;

                int contentStart = boundaryLineEnd + 2;
                int nextBoundary = body.indexOf(delim, contentStart);
                if (nextBoundary == -1) nextBoundary = body.length();

                // Find the boundary between part-headers and part-body
                int partBoundary = body.indexOf("\r\n\r\n", contentStart);
                if (partBoundary > 0 && partBoundary < nextBoundary) {
                    // Copy part headers, blank the body content
                    sb.append(body, contentStart, partBoundary + 4);
                }

                pos = nextBoundary;
            }

            return sb.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            return new byte[0];
        }
    }

    /**
     * Sanitizes request body for Light mode storage:
     * - URL-encoded form: blanks values, keeps keys (a=1&b=2 → a=&b=)
     * - JSON: blanks all leaf values, keeps structure ({"a":1} → {"a":""})
     * - Multipart/form-data: blanks content of each part, keeps field names
     * - Other content types: strips body entirely, keeps only headers
     */
    public static byte[] sanitizeRequestBody(byte[] requestBytes) {
        if (requestBytes == null) return null;

        int boundaryIdx = findHeaderBoundary(requestBytes);
        if (boundaryIdx < 0) return requestBytes;

        byte[] headerBytes = Arrays.copyOfRange(requestBytes, 0, boundaryIdx + 4);
        byte[] bodyBytes = Arrays.copyOfRange(requestBytes, boundaryIdx + 4, requestBytes.length);

        if (bodyBytes.length == 0) return requestBytes;

        String headers = new String(headerBytes, StandardCharsets.UTF_8);
        String contentType = extractContentType(headers);

        byte[] sanitizedBody;
        if (contentType == null) {
            sanitizedBody = new byte[0];
        } else {
            sanitizedBody = switch (detectBodyType(contentType)) {
                case FORM -> sanitizeFormBody(bodyBytes);
                case JSON -> sanitizeJsonBody(bodyBytes);
                case MULTIPART -> sanitizeMultipartBody(bodyBytes, extractBoundary(contentType));
                case UNKNOWN -> new byte[0];
            };
        }

        byte[] result = new byte[headerBytes.length + sanitizedBody.length];
        System.arraycopy(headerBytes, 0, result, 0, headerBytes.length);
        System.arraycopy(sanitizedBody, 0, result, headerBytes.length, sanitizedBody.length);
        return result;
    }

    /**
     * Truncates response body to maxBodySize bytes for Light mode storage.
     * Keeps headers intact, truncates the body portion.
     */
    public static byte[] truncateResponseBody(byte[] responseBytes, int maxBodySize) {
        if (responseBytes == null) return null;
        int boundaryIdx = findHeaderBoundary(responseBytes);
        if (boundaryIdx < 0) return responseBytes;

        int bodyStart = boundaryIdx + 4;
        int bodyLength = responseBytes.length - bodyStart;

        if (bodyLength <= maxBodySize) return responseBytes;

        byte[] truncated = new byte[bodyStart + maxBodySize];
        System.arraycopy(responseBytes, 0, truncated, 0, bodyStart + maxBodySize);
        return truncated;
    }
}
