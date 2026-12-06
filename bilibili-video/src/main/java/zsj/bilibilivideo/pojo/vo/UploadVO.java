package zsj.bilibilivideo.pojo.vo;

import lombok.Data;

/**
 * 上传结果。
 */
@Data
public class UploadVO {

    /**
     * 可直接访问的文件 URL
     */
    private String url;

    /**
     * OSS 对象 key
     */
    private String objectKey;

    /**
     * 原始文件名
     */
    private String originalName;

    /**
     * 文件大小（字节）
     */
    private Long size;

    /**
     * 文件 Content-Type
     */
    private String contentType;
}
