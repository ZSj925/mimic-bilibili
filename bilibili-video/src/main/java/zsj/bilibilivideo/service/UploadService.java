package zsj.bilibilivideo.service;

import org.springframework.web.multipart.MultipartFile;
import zsj.bilibilivideo.pojo.vo.UploadVO;

/**
 * 文件上传服务。
 */
public interface UploadService {

    /**
     * 上传文件到阿里云 OSS。
     *
     * @param type cover 或 video
     * @param file 文件本体
     * @return 上传结果
     */
    UploadVO upload(String type, MultipartFile file);
}
