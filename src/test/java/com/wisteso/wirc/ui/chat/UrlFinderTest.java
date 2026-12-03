package com.wisteso.wirc.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;

class UrlFinderTest {

    private static List<String> urls(String text) {
        return UrlFinder.find(text).stream().map(UrlFinder.Link::url).toList();
    }

    @Test
    void findsLinksAndTrimsPunctuation() {
        assertEquals(List.of("https://libera.chat"), urls("see https://libera.chat."));
        assertEquals(List.of("http://x.org/a?b=c"), urls("(http://x.org/a?b=c)"));
        assertEquals(List.of("https://en.wikipedia.org/wiki/IRC_(protocol)"),
                urls("read https://en.wikipedia.org/wiki/IRC_(protocol), it's good"));
        assertEquals(List.of("www.example.com"), urls("www.example.com!"));
        assertEquals(List.of(), urls("no links here"));
    }

    @Test
    void hrefAddsScheme() {
        assertEquals("http://www.example.com", UrlFinder.href("www.example.com"));
        assertEquals("https://a.b", UrlFinder.href("https://a.b"));
    }

    @Test
    void tabCompletionCyclesThroughMatches() {
        ChatPanel.NickCompletion completion = new ChatPanel.NickCompletion();
        completion.source = () -> List.of("kestrel", "Kevin", "morrow");
        JTextField field = new JTextField("ke");
        field.setCaretPosition(2);
        completion.complete(field);
        assertEquals("kestrel: ", field.getText());
        completion.complete(field);
        assertEquals("Kevin: ", field.getText());

        completion.reset();
        field.setText("hi mo");
        field.setCaretPosition(5);
        completion.complete(field);
        assertEquals("hi morrow ", field.getText());
    }
}
