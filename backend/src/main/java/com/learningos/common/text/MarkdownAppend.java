package com.learningos.common.text;

public final class MarkdownAppend {

    private MarkdownAppend() {
    }

    public static String join(String existing, String content) {
        if (existing == null || existing.isBlank()) {
            return content;
        }
        return existing + (existing.endsWith("\n\n") ? "" : existing.endsWith("\n") ? "\n" : "\n\n") + content;
    }
}
