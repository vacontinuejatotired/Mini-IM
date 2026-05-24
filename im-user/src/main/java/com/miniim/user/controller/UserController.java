package com.miniim.user.controller;

import com.miniim.common.Result;
import com.miniim.user.service.UserService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;


@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Slf4j
public class UserController {

    private final UserService userService;

    @PostMapping("/register")
    public Result<?> register(@RequestBody RegisterRequest req) {
        userService.register(req.getUsername(), req.getPassword(), req.getNickname());
        return Result.ok();
    }

    @PostMapping("/login")
    public Result<String> login(@RequestBody LoginRequest req) {
        String token = userService.login(req.getUsername(), req.getPassword());
        return Result.ok(token);
    }
private static final String DB_URL = "jdbc:mysql://localhost:3306/test";
    private static final String USER = "root";
    private static final String PASSWORD = "123456";
    
    //** 测试接口
    // 仅用于核查连接泄露问题 */
    @GetMapping("/test/{param}")
    public Result<String> testResult(@PathVariable String param) {
        Connection conn;
        try {
            conn = DriverManager.getConnection(DB_URL, USER, PASSWORD);
            
        } catch (SQLException e) {
            // TODO Auto-generated catch block
            log.error("test error: {}", e.getMessage(), e);
            return Result.fail("test error");
        }
        log.debug("test conn: {}", conn);
        
        return Result.ok(param);
    }
    
    @Data
    public static class RegisterRequest {
        private String username;
        private String password;
        private String nickname;
    }

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
    }
}
