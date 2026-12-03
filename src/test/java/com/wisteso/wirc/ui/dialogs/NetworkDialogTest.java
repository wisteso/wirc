package com.wisteso.wirc.ui.dialogs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.wisteso.wirc.ui.components.ChannelName;
import java.util.List;
import org.junit.jupiter.api.Test;

class NetworkDialogTest {

    @Test
    void parsesPinnedChannels() {
        assertEquals(List.of("#a", "#b", "##c", "&local"), NetworkDialog.parseChannels(" #a, b  ##c,,&local #a"));
        assertEquals(List.of(), NetworkDialog.parseChannels("  "));
    }

    @Test
    void splitsChannelNamesForDisplay() {
        assertEquals(new ChannelName("#", "java"), ChannelName.split("#java"));
        assertEquals(new ChannelName("##", "chat"), ChannelName.split("##chat"));
        assertEquals(new ChannelName("", "&local"), ChannelName.split("&local"));
        assertEquals(new ChannelName("", "#"), ChannelName.split("#"));
    }
}
