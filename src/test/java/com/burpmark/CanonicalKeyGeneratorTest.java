package com.burpmark;

import com.burpmark.core.CanonicalKeyGenerator;
import com.burpmark.model.PathParamRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CanonicalKeyGeneratorTest {
    private List<PathParamRule> rules;
    private CanonicalKeyGenerator generator;

    @BeforeEach
    void setUp() {
        rules = new ArrayList<>();
        rules.add(new PathParamRule("/api/user/{id}/delete"));
        rules.add(new PathParamRule("/api/order/{int}/detail"));
        rules.add(new PathParamRule("/static/*/images/*"));
        generator = new CanonicalKeyGenerator(rules);
    }

    @Test
    void shouldMatchPathWithIdWildcard() {
        String result = generator.generate("https://example.com/api/user/123/delete");
        assertEquals("/api/user/{id}/delete", result);
    }

    @Test
    void shouldMatchPathWithIntWildcard() {
        String result = generator.generate("https://example.com/api/order/456/detail");
        assertEquals("/api/order/{int}/detail", result);
    }

    @Test
    void shouldMatchPathWithStarWildcard() {
        String result = generator.generate("https://example.com/static/v1/images/logo.png");
        assertEquals("/static/*/images/*", result);
    }

    @Test
    void shouldReturnPathWhenNoRuleMatches() {
        String result = generator.generate("https://example.com/api/other/endpoint");
        assertEquals("/api/other/endpoint", result);
    }

    @Test
    void shouldStripQueryString() {
        String result = generator.generate("https://example.com/api/user/999/delete?token=abc&page=1");
        assertEquals("/api/user/{id}/delete", result);
    }

    @Test
    void shouldHandlePathOnlyUrl() {
        String result = generator.generate("/api/user/555/delete");
        assertEquals("/api/user/{id}/delete", result);
    }

    @Test
    void shouldReturnRootForRootPath() {
        String result = generator.generate("https://example.com/");
        assertEquals("/", result);
    }

    @Test
    void shouldRespectDisabledRules() {
        rules.get(0).setEnabled(false);
        generator.reloadRules(rules);
        String result = generator.generate("https://example.com/api/user/123/delete");
        assertEquals("/api/user/123/delete", result);
    }
}
