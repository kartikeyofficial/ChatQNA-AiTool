package com.chatqna.security;

public record AuthenticatedUser(Long userId, String email) {
}
