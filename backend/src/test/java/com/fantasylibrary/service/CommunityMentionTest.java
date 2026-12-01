package com.fantasylibrary.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityMentionTest {
    @Test
    void detectsAnExactDisplayNameAtTextBoundaries() {
        assertTrue(CommunityService.containsMention("你好@白夜，来看看。", "白夜"));
        assertTrue(CommunityService.containsMention("请 @Alice (馆员) 看看。", "Alice (馆员)"));
        assertTrue(CommunityService.containsMention("@Mary Jane", "Mary Jane"));
        assertFalse(CommunityService.containsMention("地址是 user@alice", "alice"));
        assertFalse(CommunityService.containsMention("@AliceSmith", "Alice"));
        assertFalse(CommunityService.containsMention("@白夜书房", "白夜"));
        assertFalse(CommunityService.containsMention("我提到了 Alice。", "Alice"));
    }
}
