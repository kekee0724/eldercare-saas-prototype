package com.eldercare.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;

/**
 * 平台管理员初始化：密码只来自环境变量；未配置时随机生成并写入 0600 本地凭据文件（不进仓、不打印日志）。
 */
@Component
public class PlatformBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final String configuredPassword;

    public PlatformBootstrap(JdbcTemplate jdbc,
                             @Value("${app.security.platform-admin-password:}") String configuredPassword) {
        this.jdbc = jdbc;
        this.configuredPassword = configuredPassword;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        jdbc.update("INSERT IGNORE INTO sys_tenant (tenant_id, name, status, is_demo) VALUES ('T-PLATFORM', '平台管理租户', 'ACTIVE', 0)");
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_account WHERE username = 'platform'", Integer.class);
        if (count != null && count > 0) return;

        String password;
        if (configuredPassword != null && configuredPassword.length() >= 12) {
            password = configuredPassword;
        } else {
            password = randomPassword();
            Path file = Path.of(System.getProperty("user.home"), ".eldercare-demo", "admin-credentials.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "platform-admin (erupt + backend platform): " + password + "\n", StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            System.err.println("[SECURITY] Platform admin credentials written to ~/.eldercare-demo/admin-credentials.txt (mode 0600)");
        }
        jdbc.update("INSERT INTO sys_account (tenant_id, username, password_hash, role, status, display_name) "
                        + "VALUES ('T-PLATFORM', 'platform', ?, 'PLATFORM_ADMIN', 'ACTIVE', '平台管理员')",
                PasswordHasher.hash(password));
        System.err.println("[SECURITY] Platform admin account initialized (password never logged)");
    }

    private static String randomPassword() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder(24);
        for (int i = 0; i < 24; i++) sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return sb.toString();
    }
}
