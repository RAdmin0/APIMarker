package com.burpmark.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

/**
 * A key-value pair used for header/parameter dedup configuration.
 * Both key and value are user-configurable strings.
 */
public class MarkKeyValue {
    private String key;
    private String value;
    private String alias; // display alias for JSON Path/XPath expressions

    public MarkKeyValue() {
        // Jackson deserialization
    }

    public MarkKeyValue(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public MarkKeyValue(String key, String value, String alias) {
        this.key = key;
        this.value = value;
        this.alias = alias;
    }

    @JsonProperty("key")
    public String getKey() { return key; }
    @JsonProperty("key")
    public void setKey(String key) { this.key = key; }

    @JsonProperty("value")
    public String getValue() { return value; }
    @JsonProperty("value")
    public void setValue(String value) { this.value = value; }

    @JsonProperty("alias")
    public String getAlias() { return alias; }
    @JsonProperty("alias")
    public void setAlias(String alias) { this.alias = alias; }

    /**
     * Creates a deep copy of this MarkKeyValue.
     */
    public MarkKeyValue copy() {
        return new MarkKeyValue(key, value, alias);
    }

    /**
     * Returns the display key: alias if present, otherwise the actual key.
     */
    @JsonIgnore
    public String getDisplayKey() {
        return (alias != null && !alias.isEmpty()) ? alias : key;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MarkKeyValue)) return false;
        MarkKeyValue that = (MarkKeyValue) o;
        return Objects.equals(key, that.key) && Objects.equals(value, that.value)
            && Objects.equals(alias, that.alias);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, value, alias);
    }
}
