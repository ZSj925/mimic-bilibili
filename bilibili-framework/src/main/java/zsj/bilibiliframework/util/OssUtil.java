package zsj.bilibiliframework.util;

import com.aliyun.oss.OSS;
import com.aliyun.oss.model.ObjectMetadata;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliframework.config.AliyunOssProperties;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 阿里云 OSS 上传工具。
 *
 * <p>只封装技术细节：生成 object key、调用 putObject、拼接公开访问 URL。
 * “什么文件能传”（大小、扩展名、Content-Type 白名单）属于业务规则，
 * 由调用方在校验通过后再调用本类。</p>
 *
 * <p>客户端通过 {@link ObjectProvider} 延迟获取：本地未配置 AccessKey 时应用仍可启动，
 * 只有真正上传时才创建 OSS 客户端。</p>
 */
@Slf4j
@Component
public class OssUtil {

    /**
     * object key 中的日期目录
     */
    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /**
     * dirPrefix 未配置时的默认前缀
     */
    private static final String DEFAULT_DIR_PREFIX = "bilibili";

    private final ObjectProvider<OSS> ossClientProvider;
    private final AliyunOssProperties properties;

    public OssUtil(ObjectProvider<OSS> ossClientProvider, AliyunOssProperties properties) {
        this.ossClientProvider = ossClientProvider;
        this.properties = properties;
    }

    /**
     * 生成 object key，格式：{dir-prefix}/{dir}/{yyyy}/{MM}/{dd}/{uuid}.{ext}。
     *
     * @param dir       业务分类目录，例如 cover、video
     * @param extension 扩展名（小写，不含点）
     * @return object key
     */
    public String buildObjectKey(String dir, String extension) {
        String prefix = StringUtils.hasText(properties.getDirPrefix())
                ? properties.getDirPrefix() : DEFAULT_DIR_PREFIX;
        return "%s/%s/%s/%s.%s".formatted(
                trimSlash(prefix),
                dir,
                LocalDate.now().format(DATE_PATH),
                UUID.randomUUID().toString().replace("-", ""),
                extension);
    }

    /**
     * 上传文件到 OSS。
     *
     * <p>流由调用方负责关闭。配置缺失或上传失败统一转成
     * {@link BusinessException}，不把 SDK 异常抛给上层。</p>
     *
     * @param in          文件流
     * @param objectKey   对象 key
     * @param contentType 文件 Content-Type
     * @param size        文件大小（字节）
     */
    public void upload(InputStream in, String objectKey, String contentType, long size) {
        checkConfigured();

        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(size);
        metadata.setContentType(contentType);

        try {
            ossClientProvider.getObject()
                    .putObject(properties.getBucket(), objectKey, in, metadata);
        } catch (Exception e) {
            log.error("OSS 上传失败，objectKey={}", objectKey, e);
            throw new BusinessException(ResultCode.SERVER_ERROR, "文件上传失败，请稍后再试");
        }
    }

    /**
     * 拼接公开访问 URL：{public-domain}/{objectKey}。
     *
     * @param objectKey 对象 key
     * @return 可直接访问的 URL
     */
    public String publicUrl(String objectKey) {
        return trimSlash(properties.getPublicDomain()) + "/" + objectKey;
    }

    /**
     * 去掉字符串末尾的 /，避免拼出双斜杠。
     */
    private String trimSlash(String value) {
        String v = value.trim();
        while (v.endsWith("/")) {
            v = v.substring(0, v.length() - 1);
        }
        return v;
    }

    /**
     * OSS 配置缺项时给出明确提示，而不是抛 SDK 的底层异常。
     */
    private void checkConfigured() {
        if (!StringUtils.hasText(properties.getEndpoint())
                || !StringUtils.hasText(properties.getAccessKeyId())
                || !StringUtils.hasText(properties.getAccessKeySecret())
                || !StringUtils.hasText(properties.getBucket())
                || !StringUtils.hasText(properties.getPublicDomain())) {
            throw new BusinessException(ResultCode.SERVER_ERROR,
                    "OSS 配置缺失，请检查 aliyun.oss.endpoint / access-key-id / "
                            + "access-key-secret / bucket / public-domain");
        }
    }
}
