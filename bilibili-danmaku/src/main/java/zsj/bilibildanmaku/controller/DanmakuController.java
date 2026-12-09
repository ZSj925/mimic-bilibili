package zsj.bilibildanmaku.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.Result;
import zsj.bilibildanmaku.pojo.dto.DanmakuCreateDTO;
import zsj.bilibildanmaku.pojo.dto.DanmakuQueryDTO;
import zsj.bilibildanmaku.pojo.vo.DanmakuCreateVO;
import zsj.bilibildanmaku.pojo.vo.DanmakuVO;
import zsj.bilibildanmaku.service.DanmakuService;

import java.util.List;

/**
 * 弹幕相关接口：拉取、发送、删除。
 */
@RestController
public class DanmakuController {

    private final DanmakuService danmakuService;

    public DanmakuController(DanmakuService danmakuService) {
        this.danmakuService = danmakuService;
    }

    /**
     * 拉取某视频的弹幕，可按时间片过滤
     *
     * @param id    视频 ID
     * @param query 时间片参数，可不传
     * @return 弹幕列表
     */
    @GetMapping("/videos/{id}/danmaku")
    public Result<List<DanmakuVO>> list(@PathVariable("id") Long id,
                                        @Valid DanmakuQueryDTO query) {
        return danmakuService.list(id, query);
    }

    /**
     * 发送弹幕
     *
     * @param id  视频 ID
     * @param dto 弹幕内容
     * @return 新弹幕 ID 与视频最新弹幕数
     */
    @PostMapping("/videos/{id}/danmaku")
    public Result<DanmakuCreateVO> create(@PathVariable("id") Long id,
                                          @Valid @RequestBody DanmakuCreateDTO dto) {
        return danmakuService.create(id, dto);
    }

    /**
     * 删除自己的弹幕
     *
     * @param id        视频 ID
     * @param danmakuId 弹幕 ID
     * @return 无数据
     */
    @DeleteMapping("/videos/{id}/danmaku/{danmakuId}")
    public Result<Void> delete(@PathVariable("id") Long id,
                               @PathVariable("danmakuId") Long danmakuId) {
        return danmakuService.delete(id, danmakuId);
    }
}
