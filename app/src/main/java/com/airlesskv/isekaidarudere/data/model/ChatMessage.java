package com.airlesskv.isekaidarudere.data.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ChatMessage {

    public enum Sender {
        USER,
        BOT
    }

    public enum Type {
        TEXT,
        THINKING
    }

    /** A cited anime entry shown as a clickable card under a bot answer. */
    public static class Source {
        private final String title;
        private final String subtitle;
        private final String url;

        public Source(String title, String subtitle, String url) {
            this.title = title;
            this.subtitle = subtitle;
            this.url = url;
        }

        public String getTitle() { return title; }
        public String getSubtitle() { return subtitle; }
        public String getUrl() { return url; }
    }

    private final String text;
    private final Sender sender;
    private final Type type;
    private final long timestamp;
    private final List<Source> sources;

    public ChatMessage(String text, Sender sender) {
        this(text, sender, Type.TEXT, null);
    }

    public ChatMessage(String text, Sender sender, List<Source> sources) {
        this(text, sender, Type.TEXT, sources);
    }

    private ChatMessage(String text, Sender sender, Type type, List<Source> sources) {
        this.text = text;
        this.sender = sender;
        this.type = type;
        this.timestamp = System.currentTimeMillis();
        this.sources = sources == null
                ? Collections.emptyList()
                : new ArrayList<>(sources);
    }

    public static ChatMessage thinking() {
        return new ChatMessage("", Sender.BOT, Type.THINKING, null);
    }

    public String getText() { return text; }
    public Sender getSender() { return sender; }
    public Type getType() { return type; }
    public long getTimestamp() { return timestamp; }
    public List<Source> getSources() { return sources; }

    public boolean isUser() { return sender == Sender.USER; }
    public boolean isThinking() { return type == Type.THINKING; }
    public boolean hasSources() { return !sources.isEmpty(); }
}
