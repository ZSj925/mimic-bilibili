package zsj.bilibiliframework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 阿里云 OSS 配置。
 *
 * <p>对应 yaml 中的 {@code aliyun.oss.*}：</p>
 *
 * <pre>
 * aliyun:
 *   oss:
 *     endpoint: https://oss-cn-hangzhou.aliyuncs.com
 *     access-key-id: ${OSS_ACCESS_KEY_ID:}
 *     access-key-secret: ${OSS_ACCESS_KEY_SECRET:}
 *     bucket: bilibili-demo
 *     public-domain: https://bilibili-demo.oss-cn-hangzhou.aliyuncs.com
 *     dir-prefix: bilibili
 * </pre>
 *
 * <p>AccessKey 只从环境变量读取，不要提交到仓库。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "aliyun.oss")
public class AliyunOssProperties {

    /**
     * 地域节点，例如 https://oss-cn-hangzhou.aliyuncs.com
     */
    private String endpoint;

    /**
     * AccessKey ID
     */
    private String accessKeyId;

    /**
     * AccessKey Secret
     */
    private String accessKeySecret;

    /**
     * Bucket 名称
     */
    private String bucket;

    /**
     * 公共读访问域名，末尾不要带 /
     */
    private String publicDomain;

    /**
     * 对象 key 前缀，例如 bilibili
     */
    private String dirPrefix = "bilibili";
}
