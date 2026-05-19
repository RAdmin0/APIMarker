package com.burpmark.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 路径参数API规则：定义 URL 路径中的参数化模板，
 * 用于识别和归并同一 API 端点的不同请求。
 * 例如 /api/user/{id} 可匹配 /api/user/123 和 /api/user/456。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PathParamRule {
    private String id;
    private String pattern;
    private boolean enabled;
    private transient Pattern compiledPattern;

    public PathParamRule() {
        // Jackson deserialization
    }

    public PathParamRule(String pattern) {
        this.id = UUID.randomUUID().toString();
        this.pattern = pattern;
        this.enabled = true;
    }

    @JsonProperty("id")
    public String getId() { return id; }
    @JsonProperty("id")
    public void setId(String id) { this.id = id; }

    @JsonProperty("pattern")
    public String getPattern() { return pattern; }
    @JsonProperty("pattern")
    public void setPattern(String pattern) {
        this.pattern = pattern;
        this.compiledPattern = null;
    }

    @JsonProperty("enabled")
    public boolean isEnabled() { return enabled; }
    @JsonProperty("enabled")
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    /**
     * Converts the user-friendly pattern to a regex Pattern.
     * Supports {id}, {uuid}, {int} as typed wildcards,
     * any {param} as general wildcard, and * as segment wildcard.
     */
    @JsonIgnore
    public Pattern getCompiledPattern() {
        if (compiledPattern == null) {
            StringBuilder regex = new StringBuilder();
            int i = 0;
            while (i < pattern.length()) {
                if (pattern.startsWith("{id}", i)) {
                    regex.append("[^/]+");
                    i += 4;
                } else if (pattern.startsWith("{uuid}", i)) {
                    regex.append("[0-9a-fA-F-]{36}");
                    i += 6;
                } else if (pattern.startsWith("{int}", i)) {
                    regex.append("\\d+");
                    i += 5;
                } else if (pattern.charAt(i) == '*') {
                    regex.append("[^/]+");
                    i++;
                } else if (pattern.charAt(i) == '{') {
                    // Any {param} as general wildcard
                    int end = pattern.indexOf('}', i);
                    if (end > i) {
                        regex.append("[^/]+");
                        i = end + 1;
                    } else {
                        regex.append(Pattern.quote(String.valueOf(pattern.charAt(i))));
                        i++;
                    }
                } else {
                    regex.append(Pattern.quote(String.valueOf(pattern.charAt(i))));
                    i++;
                }
            }
            compiledPattern = Pattern.compile("^" + regex + "$");
        }
        return compiledPattern;
    }

    /**
     * Returns the canonical form of this rule (the pattern itself).
     */
    public String getCanonicalForm() {
        return pattern;
    }
}
