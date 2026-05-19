package com.burpmark.storage;

import com.burpmark.model.PathParamRule;
import com.burpmark.model.Mark;
import com.burpmark.model.MarkTemplate;
import com.burpmark.model.DomainFilter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class MarkStorageManager {
    private final ObjectMapper objectMapper;
    private Path storageDir;

    public MarkStorageManager(String storageDirPath) {
        this.objectMapper = new ObjectMapper();
        objectMapper.enable(SerializationFeature.INDENT_OUTPUT);
        this.storageDir = Paths.get(storageDirPath).toAbsolutePath();
        ensureDirectories();
    }

    /**
     * Switches storage to a new directory. Creates the directory and
     * sessions/ subdirectory if they don't exist. Called when the user
     * changes the storage path in settings.
     */
    public void switchStorageDir(Path newStorageDir) throws IOException {
        this.storageDir = newStorageDir.toAbsolutePath();
        ensureDirectories();
    }

    private void ensureDirectories() {
        try {
            Files.createDirectories(storageDir.resolve("sessions"));
        } catch (IOException e) {
            throw new RuntimeException("Cannot create storage directory: " + storageDir, e);
        }
    }

    public Path getStorageDir() {
        return storageDir;
    }

    // === Current session (auto-save, transparent to user) ===

    public void saveCurrentSession(List<Mark> marks) throws IOException {
        saveSession(marks, "current.json.gz");
    }

    public List<Mark> loadCurrentSession() throws IOException {
        List<Mark> marks = loadSession("current.json.gz");
        // Migration from old file name
        if (marks.isEmpty()) {
            marks = loadSession("last-session.json.gz");
            if (!marks.isEmpty()) {
                saveCurrentSession(marks);
            }
        }
        return marks;
    }

    // === Named sessions (user-visible, saved to sessions/) ===

    public void saveNamedSession(List<Mark> marks, String sessionName) throws IOException {
        String timestamp = new java.text.SimpleDateFormat("yyyy-MM-dd_HHmmss")
                .format(new java.util.Date());
        String safeName = sessionName.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (safeName.isEmpty()) safeName = "未命名";
        String filename = "sessions/" + safeName + "_" + timestamp + ".json.gz";
        saveSession(marks, filename);
    }

    /**
     * Returns all session files in sessions/ directory, newest first.
     * Each entry: { "filename": "sessions/xxx.json.gz", "displayName": "xxx", "lastModified": timestamp }
     */
    public List<java.util.Map<String, Object>> listSessions() {
        List<java.util.Map<String, Object>> result = new ArrayList<>();
        Path sessionsDir = storageDir.resolve("sessions");
        if (!Files.exists(sessionsDir)) return result;

        try {
            java.util.stream.Stream<Path> files = Files.list(sessionsDir);
            files.filter(p -> p.toString().endsWith(".json.gz"))
                    .sorted((a, b) -> {
                        try {
                            return Long.compare(
                                    Files.getLastModifiedTime(b).toMillis(),
                                    Files.getLastModifiedTime(a).toMillis());
                        } catch (IOException e) {
                            return 0;
                        }
                    })
                    .forEach(p -> {
                        String filename = p.getFileName().toString();
                        String displayName = filename.replaceFirst("\\.json\\.gz$", "");
                        try {
                            java.util.Map<String, Object> entry = new java.util.LinkedHashMap<>();
                            entry.put("filename", "sessions/" + filename);
                            entry.put("displayName", displayName);
                            entry.put("lastModified", Files.getLastModifiedTime(p).toMillis());
                            result.add(entry);
                        } catch (IOException ignored) {}
                    });
            files.close();
        } catch (IOException ignored) {}

        return result;
    }

    public List<Mark> loadNamedSession(String filename) throws IOException {
        return loadSession(filename);
    }

    public void deleteNamedSession(String filename) throws IOException {
        Path file = storageDir.resolve(filename);
        Files.deleteIfExists(file);
    }

    // === Internal helpers ===

    public void saveSession(List<Mark> marks, String filename) throws IOException {
        Path file = storageDir.resolve(filename);
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, marks);
        }
    }

    public List<Mark> loadSession(String filename) throws IOException {
        Path file = storageDir.resolve(filename);
        if (!Files.exists(file)) return new ArrayList<>();
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, new TypeReference<List<Mark>>() {});
        }
    }

    // === Path Param Rules ===

    public void saveRules(List<PathParamRule> rules) throws IOException {
        Path file = storageDir.resolve("rules.json.gz");
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, rules);
        }
    }

    public List<PathParamRule> loadRules() throws IOException {
        Path file = storageDir.resolve("rules.json.gz");
        if (!Files.exists(file)) return new ArrayList<>();
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, new TypeReference<List<PathParamRule>>() {});
        }
    }

    // === Domain Filter ===

    public void saveDomainFilter(DomainFilter filter) throws IOException {
        Path file = storageDir.resolve("domain-filter.json.gz");
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, filter);
        }
    }

    public DomainFilter loadDomainFilter() {
        Path file = storageDir.resolve("domain-filter.json.gz");
        if (!Files.exists(file)) return new DomainFilter();
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, DomainFilter.class);
        } catch (IOException e) {
            return new DomainFilter();
        }
    }

    // === Exclude Extensions ===

    public void saveExcludeExtensions(List<String> extensions) throws IOException {
        Path file = storageDir.resolve("exclude-extensions.json.gz");
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, extensions);
        }
    }

    @SuppressWarnings("unchecked")
    public List<String> loadExcludeExtensions() {
        Path file = storageDir.resolve("exclude-extensions.json.gz");
        if (!Files.exists(file)) return null;
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, List.class);
        } catch (IOException e) {
            return null;
        }
    }

    // === Templates ===

    public void saveTemplates(List<MarkTemplate> templates) throws IOException {
        Path file = storageDir.resolve("templates.json.gz");
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, templates);
        }
    }

    public List<MarkTemplate> loadTemplates() throws IOException {
        Path file = storageDir.resolve("templates.json.gz");
        if (!Files.exists(file)) return new ArrayList<>();
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, new TypeReference<List<MarkTemplate>>() {});
        }
    }

    // === Exclude Methods ===

    public void saveExcludeMethods(List<String> methods) throws IOException {
        Path file = storageDir.resolve("exclude-methods.json.gz");
        try (OutputStream fos = new FileOutputStream(file.toFile());
             OutputStream gos = new GZIPOutputStream(fos)) {
            objectMapper.writeValue(gos, methods);
        }
    }

    @SuppressWarnings("unchecked")
    public List<String> loadExcludeMethods() {
        Path file = storageDir.resolve("exclude-methods.json.gz");
        if (!Files.exists(file)) return null;
        try (InputStream fis = new FileInputStream(file.toFile());
             InputStream gis = new GZIPInputStream(fis)) {
            return objectMapper.readValue(gis, List.class);
        } catch (IOException e) {
            return null;
        }
    }

    // === Export ===

    public void exportJson(List<Mark> marks, File outputFile) throws IOException {
        objectMapper.writeValue(outputFile, marks);
    }

    public void exportCsv(List<Mark> marks, File outputFile) throws IOException {
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(outputFile))) {
            writer.write("MarkType,HighlightColor,Method,URL,Note,Time,StorageType,Manual\n");
            for (Mark mark : marks) {
                writer.write(String.format("%s,%s,%s,\"%s\",\"%s\",%d,%s,%b\n",
                        escapeCsv(mark.getMarkType()),
                        escapeCsv(mark.getHighlightColor()),
                        escapeCsv(mark.getMethod()),
                        escapeCsv(mark.getUrl()),
                        escapeCsv(mark.getNote()),
                        mark.getCreateTime(),
                        mark.getStorageType().name(),
                        mark.isManual()));
            }
        }
    }

    public void exportMarkdown(List<Mark> marks, File outputFile) throws IOException {
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(outputFile))) {
            writer.write("# API Mark Manager - Test Report\n\n");
            writer.write("| 标记类型 | 颜色 | Method | URL | Note | 时间 |\n");
            writer.write("|---------|------|--------|-----|------|------|\n");
            for (Mark mark : marks) {
                writer.write(String.format("| %s | %s | %s | %s | %s | %tF %tT |\n",
                        mark.getMarkType(), mark.getHighlightColor(), mark.getMethod(),
                        mark.getUrl(), mark.getNote(),
                        mark.getCreateTime(), mark.getCreateTime()));
            }
        }
    }

    public List<Mark> importJson(File inputFile) throws IOException {
        if (inputFile.getName().endsWith(".gz")) {
            try (InputStream fis = new FileInputStream(inputFile);
                 InputStream gis = new GZIPInputStream(fis)) {
                return objectMapper.readValue(gis, new TypeReference<List<Mark>>() {});
            }
        }
        return objectMapper.readValue(inputFile, new TypeReference<List<Mark>>() {});
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        return value.replace("\"", "\"\"");
    }
}
