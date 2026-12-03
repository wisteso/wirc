package com.wisteso.wirc.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/** A channel buffer: the scrollback plus who's in it and its topic. Only used on the UI thread. */
public final class Channel extends Buffer {

    /** Case-folds nicks the way the server does (CASEMAPPING), for lookups. */
    private final UnaryOperator<String> fold;
    private Map<String, Member> members = new HashMap<>();
    /** Collects a NAMES reply until RPL_ENDOFNAMES; null when no reply is in progress. */
    private Map<String, Member> incomingNames;
    private String topic = "";
    private boolean joined;
    private boolean rejoin;
    private boolean pinned;

    public Channel(String name, Runnable onChange, UnaryOperator<String> fold) {
        super(Kind.CHANNEL, name, onChange);
        this.fold = fold;
    }

    public String topic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic == null ? "" : topic;
        changed();
    }

    /** False after being kicked or disconnected: the buffer stays, but we're not in the channel. */
    public boolean isJoined() {
        return joined;
    }

    public void setJoined(boolean joined) {
        this.joined = joined;
        changed();
    }

    /** Pinned channels stay in the list when we're not in them, and are joined on connect. */
    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
        changed();
    }

    /** Set when the connection dropped while we were in the channel, so we join again on reconnect. */
    public boolean wantsRejoin() {
        return rejoin;
    }

    public void setWantsRejoin(boolean rejoin) {
        this.rejoin = rejoin;
    }

    // ---- members ----

    public Member member(String nick) {
        return members.get(fold.apply(nick));
    }

    public boolean hasMember(String nick) {
        return members.containsKey(fold.apply(nick));
    }

    public List<Member> members() {
        return new ArrayList<>(members.values());
    }

    public int memberCount() {
        return members.size();
    }

    public void addMember(Member member) {
        members.put(fold.apply(member.nick()), member);
        changed();
    }

    public Member removeMember(String nick) {
        Member removed = members.remove(fold.apply(nick));
        if (removed != null) {
            changed();
        }
        return removed;
    }

    public void renameMember(String oldNick, String newNick) {
        Member member = members.remove(fold.apply(oldNick));
        if (member != null) {
            member.setNick(newNick);
            members.put(fold.apply(newNick), member);
            changed();
        }
    }

    /** Tells listeners a member's prefixes or away state changed. */
    public void memberChanged() {
        changed();
    }

    public void clearMembers() {
        members.clear();
        incomingNames = null;
        changed();
    }

    /** Adds one entry of an RPL_NAMREPLY (353). */
    public void addName(Member member) {
        if (incomingNames == null) {
            incomingNames = new HashMap<>();
        }
        incomingNames.put(fold.apply(member.nick()), member);
    }

    /** RPL_ENDOFNAMES (366): the collected names replace the member list. */
    public void endNames() {
        if (incomingNames != null) {
            members = incomingNames;
            incomingNames = null;
            changed();
        }
    }
}
