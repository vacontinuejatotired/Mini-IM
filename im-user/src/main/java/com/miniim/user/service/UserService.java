package com.miniim.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.miniim.common.BizException;
import com.miniim.common.ErrorCode;
import com.miniim.user.entity.User;
import com.miniim.user.mapper.UserMapper;
import com.miniim.user.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, Object> redisTemplate;

    private static final String ONLINE_KEY_PREFIX = "im:online:";

    /**
     * 注册。
     */
    public User register(String username, String password, String nickname) {
        // 检查用户名唯一
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        if (userMapper.selectCount(wrapper) > 0) {
            throw new BizException(ErrorCode.PARAM_INVALID.getCode(), "用户名已存在");
        }

        User user = User.builder()
                .username(username)
                .password(encodePassword(password))
                .nickname(nickname != null ? nickname : username)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        userMapper.insert(user);
        log.info("User registered: {} (id={})", username, user.getId());
        return user;
    }

    /**
     * 登录，返回 JWT token。
     */
    public String login(String username, String password) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getUsername, username);
        User user = userMapper.selectOne(wrapper);

        if (user == null) {
            throw new BizException(ErrorCode.USER_NOT_FOUND);
        }

        if (!encodePassword(password).equals(user.getPassword())) {
            log.warn("User {} password {} error", username,password);
            throw new BizException(ErrorCode.USER_PASSWORD_ERROR);
        }
        log.info("User {} login success", username);
        return jwtUtil.generateToken(user.getId(), user.getUsername());
    }

    /**
     * 根据 token 获取用户信息。
     */
    public User getUserByToken(String token) {
        Long userId = jwtUtil.getUserIdFromToken(token);
        if (userId == null) {
            throw new BizException(ErrorCode.USER_TOKEN_INVALID);
        }
        return userMapper.selectById(userId);
    }

    /**
     * 验证 token 是否有效。
     */
    public boolean validateToken(String token) {
        return jwtUtil.validateToken(token);
    }

    /**
     * 获取 token 中的 userId。
     */
    public Long getUserIdFromToken(String token) {
        return jwtUtil.getUserIdFromToken(token);
    }

    /**
     * 更新在线状态。
     */
    public void setOnline(Long userId, String nodeId) {
        redisTemplate.opsForValue().set(
                ONLINE_KEY_PREFIX + userId,
                nodeId,
                Duration.ofMinutes(5));
    }

    /**
     * 标记离线。
     */
    public void setOffline(Long userId) {
        redisTemplate.delete(ONLINE_KEY_PREFIX + userId);
    }

    /**
     * 查询是否在线。
     */
    public boolean isOnline(Long userId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(ONLINE_KEY_PREFIX + userId));
    }

    private String encodePassword(String raw) {
        return DigestUtils.md5DigestAsHex(raw.getBytes(StandardCharsets.UTF_8));
    }
}
