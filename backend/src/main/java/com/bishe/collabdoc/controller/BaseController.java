package com.bishe.collabdoc.controller;

import com.bishe.collabdoc.security.AppUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public abstract class BaseController {
    protected AppUser currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return (AppUser) auth.getPrincipal();
    }
}
