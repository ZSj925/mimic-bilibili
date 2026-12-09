package zsj.bilibilivideo.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilivideo.pojo.dto.VideoCreateDTO;
import zsj.bilibilivideo.pojo.dto.VideoListDTO;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;
import zsj.bilibilivideo.pojo.vo.VideoDetailVO;
import zsj.bilibilivideo.pojo.vo.VideoIdVO;
import zsj.bilibilivideo.pojo.vo.categoryVO;
import zsj.bilibilivideo.service.VideoService;

import java.util.List;

/**
 * 视频相关接口
 */

@RestController
public class VideoController {

    private VideoService videoService;

    public VideoController(VideoService videoService) {
        this.videoService = videoService;
    }


    /**
     * 分区列表
     *
     * @return 两级分区树
     */
    @GetMapping("/categories")
    public Result<List<categoryVO>> categoryList() {
        List<categoryVO> categoryVOList = videoService.categoryList();
        return Result.ok(categoryVOList);
    }

    /**
     * 投稿
     *
     * @param dto 投稿参数
     * @return 新视频 ID
     */
    @PostMapping("/videos")
    public Result<VideoIdVO> create(@Valid @RequestBody VideoCreateDTO dto) {
        return videoService.create(dto);
    }

    /**
     * 视频列表
     *
     * @return
     */
    @GetMapping("/videos")
    public Result<PageVO<VideoCardVO>> list(@Valid VideoListDTO query) {
        return videoService.list(query);
    }


    /**
     * 视频详情
     *
     * @param id 视频 ID
     * @return 视频详情
     */
    @GetMapping("/videos/{id}")
    public Result<VideoDetailVO> detail(@PathVariable Long id) {
        return videoService.detail(id);
    }
}
