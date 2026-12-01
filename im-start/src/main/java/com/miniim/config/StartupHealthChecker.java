package com.miniim.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * 应用启动完成后打印中间件连接状态诊断信息。
 *
 * <p>实现 {@link ApplicationRunner}，在所有 Bean 初始化完毕、ApplicationContext 就绪后执行。
 * 输出内容包括：激活的 Profile、各层配置类型、MySQL 连通性、Redis 连通性。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupHealthChecker implements ApplicationRunner {

    private final DataSource dataSource;
    private final RedisConnectionFactory redisFactory;
    private final Environment env;

    @Override
    public void run(ApplicationArguments args) {
        log.info("");
        log.info("============================================");
        log.info("  Mini-IM 启动诊断");
        log.info("--------------------------------------------");
        log.info("  Active Profile(s) : {}", profile());
        log.info("  Protocol          : {}", env.getProperty("im.protocol.type", "?"));
        log.info("  Transport         : {}", env.getProperty("im.transport.type", "?"));
        log.info("  Router            : {}", env.getProperty("im.router.type", "?"));
        log.info("  Registry          : {}", env.getProperty("im.registry.type", "?"));
        log.info("  MySQL             : {}", checkMySQL());
        log.info("  Redis             : {}", checkRedis());
        log.info("============================================");
        log.info("");
    }

    private String profile() {
        String[] profiles = env.getActiveProfiles();
        return profiles.length > 0 ? String.join(",", profiles) : "default";
    }

    private String checkMySQL() {
        try (Connection c = dataSource.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT 1")) {
            return "✅ " + c.getMetaData().getURL();
        } catch (Exception e) {
            return "❌ " + e.getMessage();
        }
    }

    private String checkRedis() {
        try (RedisConnection c = redisFactory.getConnection()) {
            c.ping();
            String host = env.getProperty("spring.data.redis.host", "?");
            String port = env.getProperty("spring.data.redis.port", "?");
            return "✅ " + host + ":" + port;
        } catch (Exception e) {
            return "❌ " + e.getMessage();
        }
    }
}
