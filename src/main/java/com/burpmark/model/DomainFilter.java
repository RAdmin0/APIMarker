package com.burpmark.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.List;

/**
 * 域名过滤器配置，用于控制从 History 导入 API 时的范围。
 */
public class DomainFilter {
    private boolean useBurpScope;
    private List<String> domains;

    public DomainFilter() {
        this.useBurpScope = false;
        this.domains = new ArrayList<>();
    }

    public DomainFilter(boolean useBurpScope, List<String> domains) {
        this.useBurpScope = useBurpScope;
        this.domains = (domains != null) ? new ArrayList<>(domains) : new ArrayList<>();
    }

    @JsonProperty("useBurpScope")
    public boolean isUseBurpScope() { return useBurpScope; }
    @JsonProperty("useBurpScope")
    public void setUseBurpScope(boolean useBurpScope) { this.useBurpScope = useBurpScope; }

    @JsonProperty("domains")
    public List<String> getDomains() { return domains; }
    @JsonProperty("domains")
    public void setDomains(List<String> domains) { this.domains = (domains != null) ? new ArrayList<>(domains) : new ArrayList<>(); }
}
