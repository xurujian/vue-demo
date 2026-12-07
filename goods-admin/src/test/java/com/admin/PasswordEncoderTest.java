package com.admin;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密码明文与密文转换测试
 * 加密方式与 SecurityConfig#passwordEncoder 保持一致：BCrypt
 */
class PasswordEncoderTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    @DisplayName("明文加密为 BCrypt 密文，且能通过 matches 校验")
    void encodeAndMatch() {
        String rawPassword = "123456";
        String encoded = encoder.encode(rawPassword);

        System.out.println("明文: " + rawPassword);
        System.out.println("密文: " + encoded);
        System.out.println("长度: " + encoded.length());

        // 密文不能与明文相同
        assertNotEquals(rawPassword, encoded);
        // 明文与密文比对通过
        assertTrue(encoder.matches(rawPassword, encoded));
        // 错误密码校验失败
        assertFalse(encoder.matches("wrong-password", encoded));
    }

    @Test
    @DisplayName("同一明文多次加密结果不同（随机加盐），但均可校验通过")
    void encodeWithRandomSalt() {
        String rawPassword = "admin123";
        String encoded1 = encoder.encode(rawPassword);
        String encoded2 = encoder.encode(rawPassword);

        System.out.println("第一次加密: " + encoded1);
        System.out.println("第二次加密: " + encoded2);

        // BCrypt 每次加密使用随机盐，结果不同
        assertNotEquals(encoded1, encoded2);
        // 但两个密文都能与同一个明文匹配
        assertTrue(encoder.matches(rawPassword, encoded1));
        assertTrue(encoder.matches(rawPassword, encoded2));
    }

    @Test
    @DisplayName("识别数据库中存储的是明文还是 BCrypt 密文")
    void detectPlainOrCipher() {
        String encoded = encoder.encode("123456");

        // BCrypt 密文以 $2a$ / $2b$ / $2y$ 开头，长度固定 60
        assertTrue(isBcryptCipher(encoded));
        assertEquals(60, encoded.length());
        assertFalse(isBcryptCipher("123456"));
    }

    @Test
    @DisplayName("批量生成密文，便于直接写入数据库")
    void generateCipherForDatabase() {
        String[] rawPasswords = {"123456", "admin123", "test@2026"};
        for (String raw : rawPasswords) {
            String encoded = encoder.encode(raw);
            System.out.println(raw + " -> " + encoded);
            assertTrue(encoder.matches(raw, encoded));
        }
    }

    private boolean isBcryptCipher(String password) {
        return password != null && password.matches("^\\$2[aby]\\$\\d{2}\\$.{53}$");
    }
}
