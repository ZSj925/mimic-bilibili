package zsj.bilibiliframework.config;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * 阿里云 OSS 客户端配置。
 *
 * <p>Spring Boot 没有 OSS 官方 starter，SDK 也不会自己去读 yaml，
 * 所以这里手动把 {@link OSS} 注册成 Bean。</p>
 *
 * <p>Bean 加了 {@link Lazy}：本地没配 AccessKey 时应用照样能启动，
 * 只有真正上传文件时才创建客户端，由业务层给出“配置缺失”的提示。</p>
 */
@Slf4j
@Configuration
public class OssConfig {

    @Lazy
    @Bean(destroyMethod = "shutdown")
    public OSS ossClient(AliyunOssProperties properties) {
        log.info("初始化 OSS 客户端，endpoint={}, bucket={}",
                properties.getEndpoint(), properties.getBucket());
        return new OSSClientBuilder().build(
                properties.getEndpoint(),
                properties.getAccessKeyId(),
                properties.getAccessKeySecret());
    }
}
