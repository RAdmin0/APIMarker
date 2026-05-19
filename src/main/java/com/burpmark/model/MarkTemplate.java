package com.burpmark.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public class MarkTemplate {
    private String id;
    private String name;
    private String highlightColor;
    private String defaultNote;
    private int sortOrder;

    public MarkTemplate() {
        // Jackson deserialization
    }

    public MarkTemplate(String name, String highlightColor, String defaultNote) {
        this(name, highlightColor, defaultNote, 0);
    }

    public MarkTemplate(String name, String highlightColor, String defaultNote, int sortOrder) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.highlightColor = highlightColor;
        this.defaultNote = defaultNote;
        this.sortOrder = sortOrder;
    }

    @JsonProperty("id")
    public String getId() { return id; }
    @JsonProperty("id")
    public void setId(String id) { this.id = id; }

    @JsonProperty("name")
    public String getName() { return name; }
    @JsonProperty("name")
    public void setName(String name) { this.name = name; }

    @JsonProperty("highlightColor")
    public String getHighlightColor() { return highlightColor; }
    @JsonProperty("highlightColor")
    public void setHighlightColor(String highlightColor) { this.highlightColor = highlightColor; }

    @JsonProperty("defaultNote")
    public String getDefaultNote() { return defaultNote; }
    @JsonProperty("defaultNote")
    public void setDefaultNote(String defaultNote) { this.defaultNote = defaultNote; }

    @JsonProperty("sortOrder")
    public int getSortOrder() { return sortOrder; }
    @JsonProperty("sortOrder")
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
