package com.burpmark.core;

import com.burpmark.model.PathParamRule;

import java.net.URI;
import java.util.List;

public class CanonicalKeyGenerator {
    private final List<PathParamRule> rules;

    public CanonicalKeyGenerator(List<PathParamRule> rules) {
        this.rules = rules;
    }

    /**
     * Generates a canonical key from the given URL.
     * 1. Strips query string and fragment
     * 2. Checks against configured path parameter rules
     * 3. Falls back to the path-only URL if no rule matches
     */
    public String generate(String url) {
        String path = extractPath(url);

        for (PathParamRule rule : rules) {
            if (rule.isEnabled() && rule.getCompiledPattern().matcher(path).matches()) {
                return rule.getCanonicalForm();
            }
        }

        return path;
    }

    private String extractPath(String url) {
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            return (path != null && !path.isEmpty()) ? path : "/";
        } catch (Exception e) {
            int qIdx = url.indexOf('?');
            if (qIdx != -1) url = url.substring(0, qIdx);
            int fIdx = url.indexOf('#');
            if (fIdx != -1) url = url.substring(0, fIdx);
            return url;
        }
    }

    /**
     * Reloads rules from an updated list (called when user modifies rules in config).
     */
    public void reloadRules(List<PathParamRule> newRules) {
        this.rules.clear();
        this.rules.addAll(newRules);
    }
}
