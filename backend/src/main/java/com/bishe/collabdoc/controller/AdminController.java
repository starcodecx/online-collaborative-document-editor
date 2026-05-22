package com.bishe.collabdoc.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.OperationLog;
import com.bishe.collabdoc.entity.User;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.mapper.OperationLogMapper;
import com.bishe.collabdoc.mapper.UserMapper;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final UserMapper userMapper;
    private final DocumentMapper documentMapper;
    private final OperationLogMapper logMapper;
    private final StringRedisTemplate redisTemplate;

    public AdminController(UserMapper userMapper, DocumentMapper documentMapper, OperationLogMapper logMapper, StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.documentMapper = documentMapper;
        this.logMapper = logMapper;
        this.redisTemplate = redisTemplate;
    }

    @GetMapping("/stats")
    public ApiResponse<?> stats() {
        Long online = redisTemplate.keys("online:*") == null ? 0L : (long) redisTemplate.keys("online:*").size();
        return ApiResponse.ok(Map.of(
                "users", userMapper.selectCount(new QueryWrapper<User>()),
                "documents", documentMapper.activeCount(),
                "logs", logMapper.selectCount(new QueryWrapper<OperationLog>()),
                "onlineUsers", online,
                "mysql", "127.0.0.1:3306",
                "mongodb", "127.0.0.1:27017",
                "redis", "127.0.0.1:6379"
        ));
    }

    @GetMapping("/users")
    public ApiResponse<?> users() {
        return ApiResponse.ok(userMapper.selectMaps(new QueryWrapper<User>()
                .select("id", "username", "nickname", "email", "role", "status", "created_at")
                .orderByDesc("created_at")));
    }

    @PutMapping("/users/{id}/status")
    public ApiResponse<?> status(@PathVariable Long id, @RequestBody Map<String, String> body) {
        User user = userMapper.selectById(id);
        user.setStatus(body.getOrDefault("status", "ACTIVE"));
        userMapper.updateById(user);
        return ApiResponse.ok(user);
    }

    @GetMapping("/logs")
    public ApiResponse<?> logs() {
        return ApiResponse.ok(logMapper.selectList(new QueryWrapper<OperationLog>().orderByDesc("created_at").last("limit 200")));
    }
}
