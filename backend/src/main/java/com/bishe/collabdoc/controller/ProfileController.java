package com.bishe.collabdoc.controller;

import com.bishe.collabdoc.dto.ApiResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ProfileController extends BaseController {
    @GetMapping("/me")
    public ApiResponse<?> me() {
        var user = currentUser();
        return ApiResponse.ok(Map.of("id", user.getId(), "username", user.getUsername(), "nickname", user.getNickname(), "role", user.getRole()));
    }

    @GetMapping("/health")
    public ApiResponse<?> health() {
        return ApiResponse.ok(Map.of("status", "UP"));
    }
}
