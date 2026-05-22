package com.bishe.collabdoc.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.User;
import com.bishe.collabdoc.mapper.UserMapper;
import com.bishe.collabdoc.security.AppUser;
import com.bishe.collabdoc.security.JwtService;
import com.bishe.collabdoc.service.LogService;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController extends BaseController {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final LogService logService;
    private final StringRedisTemplate redisTemplate;

    public AuthController(AuthenticationManager authenticationManager, JwtService jwtService, UserMapper userMapper,
                          PasswordEncoder passwordEncoder, LogService logService, StringRedisTemplate redisTemplate) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.logService = logService;
        this.redisTemplate = redisTemplate;
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        var auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(body.get("username"), body.get("password")));
        AppUser user = (AppUser) auth.getPrincipal();
        String token = jwtService.createToken(user);
        redisTemplate.opsForValue().set("login:" + user.getId(), user.getUsername());
        logService.log(user.getId(), "LOGIN", "USER", user.getId(), "用户登录");
        return ApiResponse.ok(Map.of(
                "token", token,
                "user", Map.of("id", user.getId(), "username", user.getUsername(), "nickname", user.getNickname(), "role", user.getRole())
        ));
    }

    @PostMapping("/register")
    public ApiResponse<?> register(@RequestBody Map<String, String> body) {
        if (userMapper.selectCount(new QueryWrapper<User>().eq("username", body.get("username"))) > 0) {
            return ApiResponse.fail("用户名已存在");
        }
        User user = new User();
        user.setUsername(body.get("username"));
        user.setPassword(passwordEncoder.encode(body.get("password")));
        user.setNickname(body.getOrDefault("nickname", body.get("username")));
        user.setEmail(body.get("email"));
        user.setRole("USER");
        user.setStatus("ACTIVE");
        userMapper.insert(user);
        logService.log(user.getId(), "REGISTER", "USER", user.getId(), "用户注册");
        return ApiResponse.ok(Map.of("id", user.getId()));
    }
}
