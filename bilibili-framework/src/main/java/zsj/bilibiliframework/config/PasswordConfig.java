package zsj.bilibiliframework.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码加密器配置。
 *
 * <p>统一注册成 Bean，业务层注入 {@link PasswordEncoder} 接口即可，
 * 以后换算法（Argon2、PBKDF2）只改这里。</p>
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        // 默认 strength = 10，与库中 $2a$10$... 的种子数据一致
        return new BCryptPasswordEncoder();
    }
}
