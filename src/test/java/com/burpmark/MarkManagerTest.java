package com.burpmark;

import com.burpmark.core.MarkManager;
import com.burpmark.model.Mark;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MarkManagerTest {
    private MarkManager manager;

    @BeforeEach
    void setUp() {
        manager = new MarkManager();
    }

    @Test
    void shouldAddManualMark() {
        Mark mark = new Mark("未测试", "red", "test note", "GET",
                "https://example.com/api/test", "/api/test", null, null, true);
        manager.addMark(mark, true);

        assertEquals(1, manager.getMarks().size());
        assertTrue(manager.getMarks().get(0).isManual());
    }

    @Test
    void shouldAddAutoMark() {
        Mark mark = new Mark("未测试", "red", "auto", "GET",
                "https://example.com/api/foo", "/api/foo", null, null, false);
        manager.addMark(mark, false);

        assertEquals(1, manager.getMarks().size());
        assertFalse(manager.getMarks().get(0).isManual());
    }

    @Test
    void shouldOverwriteManualMarkWithSameKey() {
        Mark first = new Mark("已测试", "blue", "manual", "GET",
                "https://example.com/api/foo", "/api/foo", null, null, true);
        manager.addMark(first, true);

        Mark second = new Mark("未测试", "red", "auto", "GET",
                "https://example.com/api/foo", "/api/foo", null, null, false);
        Mark result = manager.addMark(second, false);

        assertEquals(1, manager.getMarks().size());
        assertEquals("未测试", result.getMarkType());
        assertFalse(result.isManual());
    }

    @Test
    void shouldOverwriteAutoMarkWithNewAutoMark() {
        Mark first = new Mark("已测试", "blue", "first", "GET",
                "https://example.com/api/foo", "/api/foo", null, null, false);
        manager.addMark(first, false);

        Mark second = new Mark("未测试", "red", "second", "GET",
                "https://example.com/api/foo", "/api/foo", null, null, false);
        Mark result = manager.addMark(second, false);

        assertEquals(1, manager.getMarks().size());
        assertEquals("未测试", result.getMarkType());
    }

    @Test
    void shouldSearchByKeyword() {
        manager.addMark(new Mark("未测试", "red", "needs review", "GET",
                "https://example.com/api/user", "/api/user", null, null, true), true);
        manager.addMark(new Mark("已测试", "blue", "done", "POST",
                "https://example.com/api/order", "/api/order", null, null, true), true);

        List<Mark> results = manager.searchMarks("user");
        assertEquals(1, results.size());
        assertEquals("/api/user", results.get(0).getCanonicalKey());
    }

    @Test
    void shouldSearchByType() {
        manager.addMark(new Mark("未测试", "red", "", "GET",
                "https://example.com/a", "/a", null, null, true), true);
        manager.addMark(new Mark("已测试", "blue", "", "POST",
                "https://example.com/b", "/b", null, null, true), true);

        List<Mark> results = manager.searchMarks(null, "未测试", null, null, null);
        assertEquals(1, results.size());
    }

    @Test
    void shouldRemoveMark() {
        Mark mark = new Mark("未测试", "red", "", "GET",
                "https://example.com/a", "/a", null, null, true);
        manager.addMark(mark, true);

        manager.removeMark(mark.getId());
        assertTrue(manager.getMarks().isEmpty());
    }
}
