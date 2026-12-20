package zsj.bilibilivideo.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliframework.util.OssUtil;
import zsj.bilibilivideo.pojo.vo.UploadVO;
import zsj.bilibilivideo.service.UploadService;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件上传实现：校验通过后交由 {@link OssUtil} 直传阿里云 OSS，不落本地磁盘。
 *
 * <p>本类只保留业务规则（type 取值、大小上限、扩展名与 Content-Type 白名单），
 * OSS 相关技术细节全部在 {@link OssUtil} 中。</p>
 */
@Slf4j
@Service
public class UploadServiceImpl implements UploadService {

    private static final long MB = 1024L * 1024L;

    /**
     * type → 校验规则
     */
    private static final Map<String, Rule> RULES = Map.of(
            "cover", new Rule(
                    Set.of("jpg", "jpeg", "png", "webp"),
                    Set.of("image/jpeg", "image/png", "image/webp"),
                    5 * MB,
                    "封面"),
            "video", new Rule(
                    Set.of("mp4", "webm"),
                    Set.of("video/mp4", "video/webm"),
                    500 * MB,
                    "视频")
    );

    private final OssUtil ossUtil;

    public UploadServiceImpl(OssUtil ossUtil) {
        this.ossUtil = ossUtil;
    }

    @Override
    public UploadVO upload(String type, MultipartFile file) {
        // 1. type 校验
        Rule rule = RULES.get(type);
        if (rule == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "type 只能是 cover 或 video");
        }

        // 2. 文件存在性校验
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "没有文件");
        }

        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件名为空");
        }

        // 3. 大小校验（先校验，避免把非法文件传到 OSS）
        if (file.getSize() > rule.maxSize()) {
            throw new BusinessException(ResultCode.PAYLOAD_TOO_LARGE,
                    rule.label() + "不能超过 " + (rule.maxSize() / MB) + " MB");
        }

        // 4. 扩展名校验
        String extension = extensionOf(originalName);
        if (!rule.extensions().contains(extension)) {
            throw new BusinessException(ResultCode.MEDIA_TYPE_NOT_SUPPORTED,
                    "不支持的扩展名：" + extension + "，允许 " + rule.extensions());
        }

        // 5. Content-Type 校验（客户端没传时按扩展名兜底，不做拒绝）
        String contentType = resolveContentType(file.getContentType(), extension);
        if (!rule.contentTypes().contains(contentType)) {
            throw new BusinessException(ResultCode.MEDIA_TYPE_NOT_SUPPORTED,
                    "不支持的 Content-Type：" + contentType);
        }

        // 6. 生成 object key：{dir-prefix}/{type}/{yyyy}/{MM}/{dd}/{uuid}.{ext}
        String objectKey = ossUtil.buildObjectKey(type, extension);

        // 7. 上传
        try (InputStream in = file.getInputStream()) {
            ossUtil.upload(in, objectKey, contentType, file.getSize());
        } catch (IOException e) {
            log.error("读取上传文件失败，originalName={}", originalName, e);
            throw new BusinessException(ResultCode.SERVER_ERROR, "文件读取失败，请重试");
        }

        log.info("上传成功，objectKey={}, size={}", objectKey, file.getSize());

        // 8. 组装返回
        UploadVO vo = new UploadVO();
        vo.setObjectKey(objectKey);
        vo.setUrl(ossUtil.publicUrl(objectKey));
        vo.setOriginalName(originalName);
        vo.setSize(file.getSize());
        vo.setContentType(contentType);
        return vo;
    }

    /**
     * 取扩展名并转小写；没有扩展名时返回空串。
     */
    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 客户端可能不传 Content-Type，也可能传 application/octet-stream 这类通用值，
     * 这两种情况都按扩展名兜底；其余按客户端声明校验。
     */
    private String resolveContentType(String raw, String extension) {
        if (StringUtils.hasText(raw) && !"application/octet-stream".equalsIgnoreCase(raw)) {
            return raw.toLowerCase(Locale.ROOT);
        }
        return switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            default -> "";
        };
    }

    /**
     * 单个 type 的校验规则。
     *
     * @param extensions   允许的扩展名（小写）
     * @param contentTypes 允许的 Content-Type
     * @param maxSize      大小上限（字节）
     * @param label        中文名，用于错误提示
     */
    private record Rule(Set<String> extensions, Set<String> contentTypes, long maxSize, String label) {
    }
}
