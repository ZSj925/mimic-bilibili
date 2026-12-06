package zsj.bilibilivideo.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilivideo.pojo.vo.UploadVO;
import zsj.bilibilivideo.service.UploadService;

/**
 * 文件上传接口。
 */
@RestController
public class UploadController {

    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    /**
     * 上传封面或视频到 OSS。
     *
     * @param type cover 或 video
     * @param file 文件本体
     */
    @PostMapping("/upload")
    public Result<UploadVO> upload(@RequestParam("type") String type,
                                   @RequestParam("file") MultipartFile file) {
        return Result.ok(uploadService.upload(type, file));
    }
}
