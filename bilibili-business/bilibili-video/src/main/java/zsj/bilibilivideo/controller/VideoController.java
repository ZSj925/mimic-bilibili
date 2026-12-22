package zsj.bilibilivideo.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilivideo.pojo.dto.VideoCreateDTO;
import zsj.bilibilivideo.pojo.dto.VideoListDTO;
import zsj.bilibilivideo.pojo.dto.VideoUpdateDTO;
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

    /**
     * 获取自己的视频编辑信息（不增加播放量）
     *
     * @param id 视频 ID
     * @return 视频详情
     */
    @GetMapping("/videos/{id}/edit")
    public Result<VideoDetailVO> forEdit(@PathVariable Long id) {
        return videoService.getForEdit(id);
    }

    /**
     * 编辑自己的视频
     *
     * @param id  视频 ID
     * @param dto 编辑参数
     * @return 更新后的视频详情
     */
    @PutMapping("/videos/{id}")
    public Result<VideoDetailVO> update(@PathVariable Long id,
                                        @Valid @RequestBody VideoUpdateDTO dto) {
        return videoService.update(id, dto);
    }

    /**
     * 删除自己的视频（逻辑删除）
     *
     * @param id 视频 ID
     * @return 无数据
     */
    @DeleteMapping("/videos/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        return videoService.delete(id);
    }
}
